package com.jarvis.assistant.voice

import android.content.Context
import com.jarvis.assistant.SpanishVoice
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File

/**
 * Spanish voices: Piper (VITS) models from the sherpa-onnx "tts-models" release, run by the same engine that runs Kokoro.
 * Each archive holds the model, `tokens.txt` and the `espeak-ng-data` folder used to turn Spanish text into sounds.
 */
object PiperSpanish {
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"

    fun url(voice: SpanishVoice) = BASE + voice.archive + ".tar.bz2"
    fun archive(voice: SpanishVoice) = ModelArchive(url(voice), voice.sha256, voice.size)

    fun dir(context: Context, voice: SpanishVoice) = File(context.filesDir, "piper-es/${voice.id}")

    /** The voice's `.onnx` file. Its name differs per voice (for example `es_MX-claude-high.onnx`), so it is found, not assumed. */
    internal fun modelFile(dir: File): File? = dir.listFiles { f -> f.isFile && f.extension == "onnx" }?.minByOrNull { it.name }

    fun isInstalled(context: Context, voice: SpanishVoice): Boolean {
        val dir = dir(context, voice)
        return modelFile(dir) != null && File(dir, "tokens.txt").isFile && File(dir, "espeak-ng-data").isDirectory
    }

    fun modelConfig(dir: File, threads: Int) = OfflineTtsModelConfig(
        vits = OfflineTtsVitsModelConfig(
            model = (modelFile(dir) ?: error("The Spanish voice is not installed")).absolutePath,
            tokens = File(dir, "tokens.txt").absolutePath,
            dataDir = File(dir, "espeak-ng-data").absolutePath,
        ),
        numThreads = threads,
    )
}
