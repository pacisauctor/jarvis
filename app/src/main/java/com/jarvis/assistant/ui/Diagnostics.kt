package com.jarvis.assistant.ui

import android.content.Context
import android.os.Build
import com.jarvis.assistant.Settings
import com.jarvis.assistant.service.JarvisService
import com.jarvis.assistant.voice.PiperSpanish
import com.jarvis.assistant.voice.SpeechModel
import com.jarvis.assistant.voice.WakeModel

/** The first lines of a diagnostics report: app, phone and the settings that change how a request is handled. No keys. */
object Diagnostics {
    fun header(context: Context, settings: Settings): List<String> {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()})"
        }.getOrDefault("?")
        val primary = settings.primary()
        val spanishVoice = com.jarvis.assistant.SPANISH_VOICES.firstOrNull { it.id == settings.spanishVoice }
        return listOf(
            "App: $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}",
            "Language: ${settings.speechLanguage} · AI mode: ${settings.aiMode} · Model: ${primary?.let { "${it.name} (${it.providerId}, ${it.model})" } ?: "none"}",
            "Offline: wake word ${yes(WakeModel.isInstalled(context))} · speech en ${yes(SpeechModel.isInstalled(context, "en"))}" +
                " · speech es ${yes(SpeechModel.isInstalled(context, "es"))}" +
                " · voice es ${yes(spanishVoice != null && PiperSpanish.isInstalled(context, spanishVoice))}",
            "Voice: ${settings.voiceEngine} · Phone control: ${yes(Setup.isDone(context, Setup.Item.PHONE_CONTROL))}" +
                " · Hands-free: ${yes(settings.voiceConfirm)} · Ask before calls: ${yes(settings.confirmSensitive)}",
            "Jarvis: ${if (JarvisService.running) "on (${JarvisService.phase})" else "off"} · Wake phrase: ${settings.wakePromptPhrase}",
        )
    }

    private fun yes(b: Boolean) = if (b) "yes" else "no"
}
