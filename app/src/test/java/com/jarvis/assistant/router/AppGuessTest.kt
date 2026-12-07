package com.jarvis.assistant.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Did you mean …?" for a mis-heard app name, and apps of other profiles. */
class AppGuessTest {
    private val apps = listOf(
        AppEntry("WhatsApp", "com.whatsapp"),
        AppEntry("Spotify", "com.spotify.music"),
        AppEntry("Waze", "com.waze"),
        AppEntry("Slack", "com.Slack"),
        AppEntry("Calculadora", "com.sec.android.app.popupcalculator"),
    )

    @Test fun guessesTheNearestName() {
        assertEquals("com.spotify.music", AppMatcher.closest("espotifai", apps)?.packageName)
        assertEquals("com.whatsapp", AppMatcher.closest("whatsa", apps)?.packageName)
        assertEquals("com.Slack", AppMatcher.closest("eslac", apps)?.packageName)
        assertEquals("com.sec.android.app.popupcalculator", AppMatcher.closest("calculadoro", apps)?.packageName)
    }

    @Test fun doesNotAskAboutNonsense() {
        assertNull(AppMatcher.closest("chat de el", apps))
        assertNull(AppMatcher.closest("el chat de juliana por favor", apps))
        assertNull(AppMatcher.closest("lmlml", apps))
        assertNull(AppMatcher.closest("ab", apps))
    }

    @Test fun aTieIsNotAGuess() {
        val two = listOf(AppEntry("Lumo", "a.lumo"), AppEntry("Limo", "a.limo"))
        assertNull(AppMatcher.closest("lemo", two))
    }

    @Test fun otherProfilesKeepTheMainCopyFirst() {
        val withWork = apps + AppEntry("WhatsApp de trabajo", "com.whatsapp", "com.whatsapp.Main", userSerial = 10)
        // "WhatsApp" is the main copy, by the well-known name and by the exact label
        val m = AppMatcher.match("whatsapp", withWork)
        assertEquals(null, m.app?.userSerial)
        assertEquals("com.whatsapp", m.app?.packageName)
        // the badged name reaches the other profile's copy
        assertEquals(10L, AppMatcher.match("whatsapp de trabajo", withWork).app?.userSerial)
    }
}
