package com.jarvis.assistant.voice

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * A model archive and what it must be: its exact size and SHA-256. The archives are native-code input (ONNX models,
 * tokens, espeak data), so a file that differs from the one the app was built against is never unpacked.
 */
data class ModelArchive(val url: String, val sha256: String, val size: Long)

/** Downloads and unpacks the on-device voice models. */
object ModelDownloader {
    /** Unpacking stops past these: the largest model unpacks to about 151 MB in about 400 files. */
    const val MAX_UNPACKED_BYTES = 512L * 1024 * 1024
    const val MAX_ENTRIES = 2000
    private const val MAX_REDIRECTS = 5

    /** The "Hey Jarvis" keyword model: a 17 MB download, of which only ~5 MB of int8 files are kept. */
    fun downloadWakeWord(context: Context, progress: (Int) -> Unit) {
        download(context, WakeModel.ARCHIVE, WakeModel.dir(context), progress, ::openTarBz2)
        prune(WakeModel.dir(context), WakeModel.KEEP_FILES)
    }

    /** Offline speech recognition for commands: 57 MB for English, 118 MB for Spanish ([lang] "es"). */
    fun downloadSpeech(context: Context, progress: (Int) -> Unit, lang: String = "en") {
        download(context, SpeechModel.archive(lang), SpeechModel.dir(context, lang), progress, ::openTarBz2)
        prune(SpeechModel.dir(context, lang), SpeechModel.KEEP_FILES)
    }

    /** A Spanish Piper voice (about 21 MB), with the espeak-ng data it needs to pronounce text. */
    fun downloadSpanishVoice(context: Context, voice: com.jarvis.assistant.SpanishVoice, progress: (Int) -> Unit) {
        download(context, PiperSpanish.archive(voice), PiperSpanish.dir(context, voice), progress, ::openTarBz2)
    }

    /** Deletes everything in [dir] except [keep] (sample audio, unused model variants). */
    internal fun prune(dir: File, keep: Set<String>) =
        dir.walkBottomUp().filter { it != dir && it.name !in keep }.forEach { it.delete() }

    /** The ~100 MB Kokoro voice. */
    fun downloadKokoro(context: Context, progress: (Int) -> Unit) =
        download(context, KokoroModel.ARCHIVE, Kokoro.modelDir(context), progress, ::openTarBz2)

    /**
     * No automatic redirects: GitHub sends release downloads to its own storage host, so each hop is checked here and
     * only HTTPS to GitHub's hosts is followed.
     */
    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /** True for the hosts model downloads may come from (the release page and GitHub's file storage). */
    internal fun allowedHost(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        if (u.scheme != "https") return false
        val host = u.host.lowercase()
        return host == "github.com" || host.endsWith(".githubusercontent.com")
    }

    private fun download(
        context: Context,
        archive: ModelArchive,
        target: File,
        progress: (Int) -> Unit,
        open: (InputStream) -> ArchiveInputStream<*>,
    ) {
        val tmp = File(context.cacheDir, target.name + ".download")
        try {
            fetch(archive, tmp, progress)
            unpack(tmp, target, open)
        } finally {
            tmp.delete()
        }
        progress(100)
    }

    /** Downloads [archive] into [dest], checking every redirect, the size as it arrives, and the SHA-256 at the end. */
    private fun fetch(archive: ModelArchive, dest: File, progress: (Int) -> Unit) {
        var url = archive.url
        var hops = 0
        while (true) {
            if (!allowedHost(url)) throw IOException("Refusing to download from ${url.toHttpUrlOrNull()?.host ?: "an invalid address"}")
            val resp = client.newCall(Request.Builder().url(url).build()).execute()
            resp.use {
                if (resp.isRedirect) {
                    val next = resp.header("Location")?.let { loc -> resp.request.url.resolve(loc)?.toString() }
                        ?: throw IOException("Download failed: redirect without a location")
                    if (++hops > MAX_REDIRECTS) throw IOException("Download failed: too many redirects")
                    url = next
                    return@use
                }
                if (!resp.isSuccessful) throw IOException("Download failed: HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("Empty download")
                val announced = body.contentLength()
                if (announced >= 0 && announced != archive.size) throw IOException("The download has the wrong size; it was not installed.")
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                body.byteStream().use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > archive.size) throw IOException("The download is larger than expected; it was not installed.")
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            // The last 10% of the bar covers unpacking.
                            val pct = (done * 90 / archive.size).toInt()
                            if (pct != last) { last = pct; progress(pct) }
                        }
                    }
                }
                val sha = digest.digest().joinToString("") { b -> "%02x".format(b) }
                if (done != archive.size || !sha.equals(archive.sha256, ignoreCase = true)) {
                    dest.delete()
                    throw IOException("The download is damaged or was changed (checksum mismatch); it was not installed.")
                }
                return
            }
        }
    }

    /**
     * Unpacks [file] into [target], dropping the archive's top-level folder. Only plain files and folders are written:
     * links, device files and anything that would land outside [target] fail the whole unpack, as do more than
     * [maxEntries] entries or [maxBytes] unpacked bytes.
     */
    internal fun unpack(
        file: File,
        target: File,
        open: (InputStream) -> ArchiveInputStream<*>,
        maxBytes: Long = MAX_UNPACKED_BYTES,
        maxEntries: Int = MAX_ENTRIES,
    ) {
        // Unpack next to the target, then swap in, so a failed unpack never leaves a half-installed model.
        val staging = File(target.parentFile, target.name + ".new").apply { deleteRecursively(); mkdirs() }
        val root = staging.canonicalPath + File.separator
        try {
            var entries = 0
            var bytes = 0L
            open(file.inputStream()).use { archive ->
                while (true) {
                    val entry = archive.nextEntry ?: break
                    if (++entries > maxEntries) throw IOException("The model archive has too many files")
                    if (entry is TarArchiveEntry && (entry.isSymbolicLink || entry.isLink || entry.isCharacterDevice ||
                            entry.isBlockDevice || entry.isFIFO || !(entry.isFile || entry.isDirectory))) {
                        throw IOException("Unexpected entry in the model archive: ${entry.name}")
                    }
                    // Strip the archive's top-level folder.
                    val relative = entry.name.substringAfter('/', "")
                    if (relative.isEmpty()) continue
                    val out = File(staging, relative)
                    if (!out.canonicalPath.startsWith(root)) throw IOException("Bad archive entry ${entry.name}")
                    if (entry.isDirectory) out.mkdirs()
                    else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { sink ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = archive.read(buf)
                                if (n < 0) break
                                bytes += n
                                if (bytes > maxBytes) throw IOException("The model archive unpacks to more than expected")
                                sink.write(buf, 0, n)
                            }
                        }
                    }
                }
            }
            target.deleteRecursively()
            if (!staging.renameTo(target)) throw IOException("Could not install model")
        } finally {
            staging.deleteRecursively()
        }
    }

    internal fun openTarBz2(input: InputStream): ArchiveInputStream<*> =
        TarArchiveInputStream(BZip2CompressorInputStream(input.buffered()))
}
