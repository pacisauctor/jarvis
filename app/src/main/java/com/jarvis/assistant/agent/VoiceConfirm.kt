package com.jarvis.assistant.agent

import com.jarvis.assistant.accessibility.PrivateScreens

/**
 * Hands-free confirmation: instead of waiting for the person to tap a "Send" or "Call" button, Jarvis asks out loud
 * and taps it after a clear spoken yes. For driving.
 *
 * It is narrow on purpose:
 * - only when the person turned it on, and only in the apps they chose;
 * - only for sending a message, replying or calling. Paying, buying, transferring, deleting, posting and sharing still
 *   wait for a tap, as do apps for money, passwords and sign-in codes;
 * - the question is written here, from the button's label, the app's name and the draft, never by the AI model, so text
 *   on the screen cannot reword what the person agrees to;
 * - only [SensitiveActions.isYes] counts as yes.
 * Pure logic, unit-tested.
 */
object VoiceConfirm {
    /** Messaging and calling apps that may be chosen, with their names for the question. */
    val APPS: Map<String, String> = linkedMapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.google.android.apps.messaging" to "Google Mensajes",
        "com.samsung.android.messaging" to "Samsung Mensajes",
        "org.telegram.messenger" to "Telegram",
        "org.thoughtcrime.securesms" to "Signal",
        "com.facebook.orca" to "Messenger",
        "com.Slack" to "Slack",
        // Waze: not a messaging app, but driving is what hands-free is for (see [WAZE_TAPS]).
        "com.waze" to "Waze",
        "com.google.android.dialer" to "Google Teléfono",
        "com.samsung.android.dialer" to "Samsung Teléfono",
        "com.android.dialer" to "Teléfono",
    )

    enum class Kind { SEND, CALL }

    private val SEND = Regex("""^\s*(send|reply|enviar|envía|envia|mandar|manda|responder|responde|enviar mensaje|send message)\b""", RegexOption.IGNORE_CASE)
    private val CALL = Regex("""^\s*(call|dial|voice call|video call|llamar|llama|marcar|llamada|llamada de voz|videollamada)\b""", RegexOption.IGNORE_CASE)
    private val NEVER = Regex(
        """\b(pay|payment|money|cash|buy|purchase|order|transfer|delete|remove|post|publish|share|submit|confirm payment|""" +
            """pagar|paga|pago|dinero|comprar|compra|pedido|transferir|transferencia|eliminar|elimina|borrar|borra|publicar|""" +
            """publica|compartir|comparte)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** What tapping a control labelled [label] does, if it is one that may be confirmed by voice; otherwise null. */
    fun kindOf(label: String): Kind? {
        val l = label.trim()
        if (l.isEmpty() || l.length > 40 || NEVER.containsMatchIn(l)) return null
        return when {
            SEND.containsMatchIn(l) -> Kind.SEND
            CALL.containsMatchIn(l) -> Kind.CALL
            else -> null
        }
    }

    /** True if a tap on [label] inside [packageName] may be confirmed by voice, given the person's [enabled] choice and [apps]. */
    fun allowed(enabled: Boolean, apps: Set<String>, packageName: String?, label: String): Boolean {
        val pkg = packageName ?: return false
        return enabled && pkg in apps && pkg in APPS && !PrivateScreens.isPrivateApp(pkg) && kindOf(label) != null
    }

    /** Calling apps: a tap on a row of recent calls can dial straight away, so rows are never opened there. */
    private val DIALERS = setOf("com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer")

    private val PLAY = Regex(
        """^\s*(play|pause|play voice message|reproducir|reproduce|pausar|pausa|reproducir mensaje de voz|reproducir audio|""" +
            """escuchar|escuchar mensaje de voz)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Hands-free taps that only move around a messaging app, done without asking: opening a chat from the list, and
     * playing or pausing a voice message. Nothing is sent, so there is nothing to confirm, but the same switch and app
     * choice apply. [label] is every label of the tapped control (its text and its row), [isListRow] says the control is
     * an item of a list. Anything that reads like send, call, pay, delete or share still goes through [allowed].
     */
    fun canOpen(enabled: Boolean, apps: Set<String>, packageName: String?, label: String, isListRow: Boolean): Boolean =
        whyNotOpen(enabled, apps, packageName, label, isListRow) == null

    /**
     * Why [canOpen] refuses, or null when it allows the tap. For the diagnostics: it names the rule and at most the one
     * word that matched, never the rest of the screen's text.
     */
    fun whyNotOpen(enabled: Boolean, apps: Set<String>, packageName: String?, label: String, isListRow: Boolean): String? {
        val pkg = packageName ?: return "no app"
        if (!enabled) return "hands-free is off"
        if (pkg !in APPS) return "app $pkg is not a hands-free app"
        if (pkg !in apps) return "app $pkg is not chosen in Settings"
        if (pkg in DIALERS) return "calling app"
        if (PrivateScreens.isPrivateApp(pkg)) return "private app"
        val l = label.replace(Regex("\\s+"), " ").trim()
        NEVER.find(l)?.let { return "blocked word \"${it.value}\"" }
        if (SensitiveActions.needsConfirmation(l) || kindOf(l) != null) return "send or call button"
        CALL_WORD.find(l)?.let { return "call word \"${it.value}\"" }
        if (pkg == WAZE && WAZE_TAPS.containsMatchIn(l)) return null
        if (PLAY.containsMatchIn(l)) return null
        if (l.isEmpty()) return "control has no label"
        return if (isListRow) null else "not a list row and not a play button"
    }

    private const val WAZE = "com.waze"

    /**
     * Waze buttons tapped without asking while driving: starting or stopping the route, choosing a route, and picking a
     * report and its kind (police, traffic, crash, hazard, closure). They only change the drive. The report's final
     * "Enviar" is a send, so it is still asked out loud; "share" (sharing the arrival time) is never done hands-free.
     */
    private val WAZE_TAPS = Regex(
        """^\s*(go|go now|start|leave now|routes|stop|report|police|traffic|jam|crash|accident|hazard|closure|later|""" +
            """ir|ir ahora|vamos|iniciar|comenzar|salir ahora|rutas|detener|parar|reportar|informar|policia|policía|""" +
            """trafico|tráfico|embotellamiento|congestion|congestión|choque|accidente|peligro|cierre|mas tarde|más tarde)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    /** Call words anywhere in a label ("Juan, llamada perdida", "voice call"), which mark rows of the calls tab. */
    // "huddle" is Slack's voice call.
    private val CALL_WORD = Regex("""\b(call|calls|calling|dial|llamada|llamadas|llamar|videollamada|huddle|huddles)\b""", RegexOption.IGNORE_CASE)

    /**
     * The spoken question, in English (it is translated with the rest of Jarvis's sentences). The draft is read back
     * so the person hears what will be sent; it is cut to keep the question short.
     */
    fun question(packageName: String, label: String, draft: String?): String {
        val app = APPS[packageName] ?: "this app"
        return when (kindOf(label)) {
            Kind.CALL -> "Shall I call now in $app?"
            else -> {
                val text = draft?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
                if (text == null) "Shall I send it in $app?"
                else "Shall I send this in $app: ${if (text.length > 120) text.take(117) + "…" else text}?"
            }
        }
    }

    /** What the tool reports after the person said something other than a clear yes. */
    const val DECLINED = "You didn't confirm, so I didn't tap it."
}
