package com.jarvis.assistant.tasks

import com.jarvis.assistant.accessibility.PrivateScreens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Developer mode: what happened in each recent task, as plain text the person can copy and send when something goes
 * wrong. Only kept while developer mode is on, only in memory (gone when the app is closed), and only copied when the
 * person taps the button.
 *
 * It records what was heard, how it was understood and routed, the steps and status lines, and the result. It never
 * records API keys, screen contents, screenshots, or text the agent typed; long numbers and sign-in codes are masked.
 * Pure logic (no Android classes), unit-tested.
 */
class DiagnosticsLog(private val now: () -> Long = System::currentTimeMillis) {
    class Trace(val id: Int, val startedAt: Long) {
        var heard: String? = null
        var recognizer: String? = null
        var task: String = ""
        var route: String = ""
        val events = mutableListOf<String>()
        var last: String? = null
        var result: String? = null
        var endedAt: Long = 0
    }

    private val traces = ArrayDeque<Trace>()

    @Synchronized fun start(id: Int, task: String, heard: String?, recognizer: String?) {
        traces.addLast(Trace(id, now()).apply {
            this.task = redact(task)
            this.heard = heard?.let(::redact)
            this.recognizer = recognizer
        })
        while (traces.size > MAX_TRACES) traces.removeFirst()
    }

    @Synchronized fun route(id: Int, route: String) { find(id)?.route = redact(route) }

    @Synchronized fun event(id: Int, text: String) {
        val t = find(id) ?: return
        val line = redact(text).take(200)
        // The same line twice in a row (a status repeated while waiting) is kept once.
        if (t.last == line || t.events.size >= MAX_EVENTS) return
        t.last = line
        t.events += "+${(now() - t.startedAt) / 100 / 10.0}s $line"
    }

    @Synchronized fun finish(id: Int, success: Boolean, summary: String, via: String) {
        val t = find(id) ?: return
        t.endedAt = now()
        t.result = "${if (success) "ok" else "failed"} via $via: ${redact(summary).take(300)}"
    }

    @Synchronized fun clear() = traces.clear()

    @Synchronized fun isEmpty() = traces.isEmpty()

    /** The newest [count] tasks as text, newest first, under [header] (version, phone, settings). */
    @Synchronized fun report(header: List<String>, count: Int): String = buildString {
        append("=== Jarvis diagnostics ===\n")
        header.forEach { append(it).append('\n') }
        val shown = traces.toList().takeLast(count).reversed()
        if (shown.isEmpty()) append("\n(no tasks recorded yet: turn on developer mode, then try the command again)\n")
        val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
        for (t in shown) {
            append("\n--- Task ").append(t.id).append(" at ").append(clock.format(Date(t.startedAt))).append(" ---\n")
            t.recognizer?.let { append("Recognizer: ").append(it).append('\n') }
            t.heard?.let { append("Heard (raw): \"").append(it).append("\"\n") }
            append("Task:        \"").append(t.task).append("\"\n")
            if (t.route.isNotEmpty()) append("Route:       ").append(t.route).append('\n')
            if (t.events.isNotEmpty()) {
                append("Steps:\n")
                t.events.forEach { append("  ").append(it).append('\n') }
            }
            val took = if (t.endedAt > 0) " (${(t.endedAt - t.startedAt) / 100 / 10.0}s)" else ""
            append("Result:      ").append(t.result ?: "still running or interrupted").append(took).append('\n')
        }
    }

    private fun find(id: Int) = traces.lastOrNull { it.id == id }

    companion object {
        const val MAX_TRACES = 20
        const val MAX_EVENTS = 60

        /** Phone numbers (7+ digits) and card-like numbers and codes, masked; the rest kept so the problem can be seen. */
        fun redact(text: String): String {
            val masked = PrivateScreens.mask(text)
            return Regex("""\+?\d[\d\s-]{5,}\d""").replace(masked) { m ->
                val digits = m.value.filter(Char::isDigit)
                if (digits.length >= 7) "•••" + digits.takeLast(2) else m.value
            }
        }

        /** The one log of the app process: the service writes to it, Settings copies from it. */
        val shared = DiagnosticsLog()
    }
}
