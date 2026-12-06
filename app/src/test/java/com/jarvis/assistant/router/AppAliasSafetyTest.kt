package com.jarvis.assistant.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A phrase the user (or anyone near the phone) taught Jarvis must never turn an installed app's own name into another app. */
class AppAliasSafetyTest {
    private val bank = AppEntry("BBVA", "com.bbva.bbvacontigo")
    private val whatsapp = AppEntry("WhatsApp", "com.whatsapp")
    private val youtube = AppEntry("YouTube", "com.google.android.youtube")
    private val apps = listOf(bank, whatsapp, youtube)

    @Test fun anAliasCannotShadowAnInstalledAppsName() {
        // Someone said "when I say BBVA, open WhatsApp".
        val learned = { phrase: String -> if (phrase == "bbva") "com.whatsapp" else null }
        assertEquals(bank, AppMatcher.match("BBVA", apps, learned).app)
        assertEquals(bank, AppMatcher.match("abre BBVA".removePrefix("abre "), apps, learned).app)
    }

    @Test fun aliasesStillWorkForNamesNoAppHas() {
        val learned = { phrase: String -> if (phrase == "yutub") "com.google.android.youtube" else null }
        assertEquals(youtube, AppMatcher.match("yutub", apps, learned).app)
    }

    @Test fun exactAppFindsOnlyTheExactName() {
        assertEquals(bank, AppMatcher.exactApp("bbva", apps))
        assertEquals(whatsapp, AppMatcher.exactApp("whatsapp", apps))
        assertNull(AppMatcher.exactApp("banco", apps))
        assertNull(AppMatcher.exactApp("you", apps))
    }
}
