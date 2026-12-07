package com.jarvis.assistant.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconTest {
    private val apps = listOf("WhatsApp" to "com.whatsapp", "Slack" to "com.Slack", "Waze" to "com.waze")

    @Test fun samsungHomeScreenIsALauncher() {
        assertTrue(LauncherIcon.isLauncher("com.sec.android.app.launcher", null))
        assertTrue(LauncherIcon.isLauncher("com.example.home", "com.example.home"))
        assertFalse(LauncherIcon.isLauncher("com.whatsapp", "com.sec.android.app.launcher"))
        assertFalse(LauncherIcon.isLauncher(null, null))
    }

    @Test fun anIconOpensTheAppItNames() {
        assertEquals("com.whatsapp", LauncherIcon.appFor("WhatsApp", apps)?.second)
        // the unread badge Samsung adds to the label
        assertEquals("com.whatsapp", LauncherIcon.appFor("WhatsApp, 3 notificaciones", apps)?.second)
        assertEquals("com.waze", LauncherIcon.appFor(" waze ", apps)?.second)
    }

    @Test fun otherHomeScreenControlsWaitForThePerson() {
        // folders, widgets and "Remove"/"Uninstall" menu items are not app names
        assertNull(LauncherIcon.appFor("Carpeta Social", apps))
        assertNull(LauncherIcon.appFor("Desinstalar", apps))
        assertNull(LauncherIcon.appFor("", apps))
        // only an exact name, never a part of one
        assertNull(LauncherIcon.appFor("Whats", apps))
    }
}
