package com.jarvis.assistant.voice

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun tarBz2(vararg entries: Pair<String, String?>): File {
        val f = tmp.newFile() // a new name each call, so a test can build several archives
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { tar ->
            for ((name, content) in entries) {
                val bytes = content?.toByteArray() ?: ByteArray(0)
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
        return f
    }

    @Test
    fun unpacksKokoroLayoutWithoutTopFolder() {
        val archive = tarBz2(
            "kokoro-int8-en-v0_19/" to null,
            "kokoro-int8-en-v0_19/voices.bin" to "v",
            "kokoro-int8-en-v0_19/model.int8.onnx" to "m",
            "kokoro-int8-en-v0_19/espeak-ng-data/" to null,
            "kokoro-int8-en-v0_19/espeak-ng-data/en_dict" to "d",
        )
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("old.txt").writeText("stale") }
        ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2)
        assertEquals("v", target.resolve("voices.bin").readText())
        assertEquals("d", target.resolve("espeak-ng-data/en_dict").readText())
        assertFalse("old install replaced", target.resolve("old.txt").exists())
        assertFalse("staging cleaned up", File(tmp.root, "kokoro.new").exists())
    }

    @Test
    fun rejectsLinks() {
        val f = tmp.newFile("links.tar.bz2")
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("top/link", TarArchiveEntry.LF_SYMLINK).apply { linkName = "/data/data/other/secret" })
            tar.closeArchiveEntry()
        }
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("keep.txt").writeText("keep") }
        assertTrue(runCatching { ModelDownloader.unpack(f, target, ModelDownloader::openTarBz2) }.isFailure)
        assertTrue("existing install untouched", target.resolve("keep.txt").exists())
        assertFalse(File(target, "link").exists())
    }

    @Test
    fun stopsAtTheSizeAndEntryLimits() {
        val big = tarBz2("top/a.bin" to "x".repeat(5000), "top/b.bin" to "y".repeat(5000))
        val target = File(tmp.root, "kokoro")
        assertTrue(runCatching { ModelDownloader.unpack(big, target, ModelDownloader::openTarBz2, maxBytes = 6000) }.isFailure)
        assertFalse(File(tmp.root, "kokoro.new").exists())
        val many = tarBz2(*Array(5) { i -> "top/$i.txt" to "$i" })
        assertTrue(runCatching { ModelDownloader.unpack(many, target, ModelDownloader::openTarBz2, maxEntries = 3) }.isFailure)
    }

    @Test
    fun onlyFollowsHttpsToGitHub() {
        assertTrue(ModelDownloader.allowedHost("https://github.com/k2-fsa/sherpa-onnx/releases/download/x/y.tar.bz2"))
        assertTrue(ModelDownloader.allowedHost("https://release-assets.githubusercontent.com/abc"))
        assertTrue(ModelDownloader.allowedHost("https://objects.githubusercontent.com/abc"))
        assertFalse(ModelDownloader.allowedHost("http://github.com/x"))
        assertFalse(ModelDownloader.allowedHost("https://github.com.evil.example/x"))
        assertFalse(ModelDownloader.allowedHost("https://evilgithubusercontent.com/x"))
        assertFalse(ModelDownloader.allowedHost("https://example.com/model.tar.bz2"))
    }

    @Test
    fun everyModelHasAPinnedChecksum() {
        val archives = listOf(WakeModel.ARCHIVE, SpeechModel.archive("en"), SpeechModel.archive("es"), KokoroModel.ARCHIVE) +
            com.jarvis.assistant.SPANISH_VOICES.map { PiperSpanish.archive(it) }
        for (a in archives) {
            assertTrue(a.url, Regex("^[0-9a-f]{64}$").matches(a.sha256))
            assertTrue(a.url, a.size > 1_000_000)
            assertTrue(a.url, ModelDownloader.allowedHost(a.url))
        }
    }

    @Test
    fun rejectsPathTraversal() {
        val archive = tarBz2("top/../../evil.txt" to "x")
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("keep.txt").writeText("keep") }
        val failed = runCatching { ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2) }.isFailure
        assertTrue(failed)
        assertFalse(File(tmp.root.parentFile, "evil.txt").exists())
        assertTrue("existing install untouched", target.resolve("keep.txt").exists())
    }
}
