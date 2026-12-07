package com.jarvis.assistant.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsLogTest {
    private var clock = 1_000_000L
    private val log = DiagnosticsLog { clock }

    @Test fun reportShowsWhatWasHeardRoutedAndDone() {
        log.start(7, "Abre WhatsApp", heard = "Harvis abre WhatsApp", recognizer = "offline (es)")
        log.route(7, "instant command: OpenApp(query=whatsapp)")
        clock += 400
        log.event(7, "Received the command.")
        clock += 500
        log.event(7, "Opened WhatsApp.")
        log.finish(7, true, "Opened WhatsApp.", "instant")
        val r = log.report(listOf("App: 0.1.5"), 10)
        assertTrue(r, r.contains("App: 0.1.5"))
        assertTrue(r, r.contains("Heard (raw): \"Harvis abre WhatsApp\""))
        assertTrue(r, r.contains("Route:       instant command: OpenApp(query=whatsapp)"))
        assertTrue(r, r.contains("+0.4s Received the command."))
        assertTrue(r, r.contains("+0.9s Opened WhatsApp."))
        assertTrue(r, r.contains("Result:      ok via instant: Opened WhatsApp. (0.9s)"))
    }

    @Test fun phoneNumbersAndCodesAreMasked() {
        log.start(1, "llama al 55 1234 5678", heard = null, recognizer = null)
        log.event(1, "Your verification code is 482913")
        log.finish(1, false, "Card 4242 4242 4242 4242 declined", "model")
        val r = log.report(emptyList(), 10)
        assertFalse(r, r.contains("1234 5678"))
        assertTrue(r, r.contains("•••78"))
        assertFalse(r, r.contains("482913"))
        assertFalse(r, r.contains("4242 4242 4242"))
    }

    @Test fun keepsOnlyTheNewestTasksAndRepeatsOnce() {
        for (i in 1..25) log.start(i, "task $i", null, null)
        log.event(25, "status: Thinking")
        log.event(25, "status: Thinking")
        val r = log.report(emptyList(), 30)
        assertFalse(r, r.contains("--- Task 5 "))
        assertTrue(r, r.contains("--- Task 6 "))
        assertEquals(1, Regex("status: Thinking").findAll(r).count())
        // Newest first.
        assertTrue(r.indexOf("--- Task 25 ") < r.indexOf("--- Task 24 "))
    }

    @Test fun emptyReportSaysHowToGetOne() {
        assertTrue(log.report(emptyList(), 10).contains("no tasks recorded yet"))
        log.start(1, "x", null, null)
        log.clear()
        assertTrue(log.isEmpty())
    }
}
