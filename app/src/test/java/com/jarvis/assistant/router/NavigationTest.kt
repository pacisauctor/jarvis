package com.jarvis.assistant.router

import com.jarvis.assistant.agent.VoiceConfirm
import com.jarvis.assistant.i18n.Replies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Directions in Waze or Google Maps, by voice, and what Jarvis may tap in Waze hands-free. */
class NavigationTest {
    private fun p(s: String) = FastCommandRouter.parse(s)

    @Test fun spanishDirectionsNameTheApp() {
        assertEquals(FastCommand.Navigate("home", "waze"), p("llévame a casa en Waze"))
        assertEquals(FastCommand.Navigate("home", "waze"), p("abre Waze y llévame a casa"))
        assertEquals(FastCommand.Navigate("work", "waze"), p("con Waze llévame al trabajo"))
        assertEquals(FastCommand.Navigate("aeropuerto", "waze"), p("cómo llego al aeropuerto con weis"))
        assertEquals(FastCommand.Navigate("plaza garibaldi", "maps"), p("navega a Plaza Garibaldi en Google Maps"))
        // no app named: the one chosen in Settings
        assertEquals(FastCommand.Navigate("home"), p("llévame a casa"))
    }

    @Test fun spanishTolls() {
        assertEquals(FastCommand.Navigate("aeropuerto", null, avoidTolls = true), p("llévame al aeropuerto sin peajes"))
        assertEquals(FastCommand.Navigate("home", "waze", avoidTolls = true), p("llévame a casa en Waze sin peajes"))
        assertEquals(FastCommand.Navigate("home", "waze", avoidTolls = true), p("llévame a casa sin peajes en waze"))
        assertEquals(FastCommand.Navigate("cuernavaca", null, avoidTolls = true), p("ruta a Cuernavaca evitando casetas"))
    }

    @Test fun englishToo() {
        assertEquals(FastCommand.Navigate("airport", "waze"), p("directions to the airport on waze"))
        assertEquals(FastCommand.Navigate("home", "maps", avoidTolls = true), p("directions home in google maps avoiding tolls"))
    }

    @Test fun choosesTheApp() {
        assertEquals("waze", Navigation.choose(null, "auto", wazeInstalled = true, mapsInstalled = true))
        assertEquals("maps", Navigation.choose(null, "auto", wazeInstalled = false, mapsInstalled = true))
        assertEquals("maps", Navigation.choose(null, "maps", wazeInstalled = true, mapsInstalled = true))
        assertEquals("waze", Navigation.choose(null, "maps", wazeInstalled = true, mapsInstalled = false))
        assertEquals("maps", Navigation.choose("maps", "waze", wazeInstalled = true, mapsInstalled = true))
        // a named app that isn't installed is reported, not swapped silently
        assertNull(Navigation.choose("waze", "auto", wazeInstalled = false, mapsInstalled = true))
    }

    @Test fun wazeLinksFollowItsDocumentation() {
        assertEquals("https://waze.com/ul?favorite=home&navigate=yes", Navigation.wazeUrl("home", false))
        assertEquals("https://waze.com/ul?favorite=work&navigate=yes&avoid_tolls=true", Navigation.wazeUrl("work", true))
        assertEquals("https://waze.com/ul?q=plaza%20garibaldi&navigate=yes", Navigation.wazeUrl("plaza garibaldi", false))
        assertEquals("google.navigation:q=aeropuerto&avoid=t", Navigation.mapsUrl("aeropuerto", true))
    }

    @Test fun repliesInSpanish() {
        fun es(s: String) = Replies.translate(s, "es")
        assertEquals("Abriendo la ruta a casa en Waze.", es("Starting directions to home in Waze."))
        assertEquals("Abriendo la ruta al trabajo en Waze, sin peajes.", es("Starting directions to work in Waze, avoiding tolls."))
        assertEquals("Abriendo la ruta a aeropuerto en Google Maps.", es("Starting directions to aeropuerto in Google Maps."))
        assertEquals("Waze no está instalado en este teléfono.", es("Waze isn't installed on this phone."))
    }

    @Test fun wazeHandsFreeTaps() {
        val waze = setOf("com.waze")
        for (label in listOf("Ir ahora", "Reportar", "Policía", "Tráfico", "Accidente", "Peligro", "Detener", "Rutas", "Go now", "Report"))
            assertTrue(label, VoiceConfirm.canOpen(true, waze, "com.waze", label, isListRow = false))
        // a search result in the list
        assertTrue(VoiceConfirm.canOpen(true, waze, "com.waze", "Aeropuerto Internacional, 25 min", isListRow = true))
        // sending the report is asked out loud; sharing the arrival time never happens hands-free
        assertTrue(VoiceConfirm.allowed(true, waze, "com.waze", "Enviar"))
        assertFalse(VoiceConfirm.canOpen(true, waze, "com.waze", "Compartir hora de llegada", isListRow = false))
        assertFalse(VoiceConfirm.allowed(true, waze, "com.waze", "Compartir"))
        // off, or Waze not chosen: nothing
        assertFalse(VoiceConfirm.canOpen(false, waze, "com.waze", "Reportar", isListRow = false))
        assertFalse(VoiceConfirm.canOpen(true, emptySet(), "com.waze", "Reportar", isListRow = false))
        // "reporta policía en Waze" goes to the phone agent, not to the chat
        assertTrue(com.jarvis.assistant.service.JarvisService.SPANISH_PHONE_ACTION.containsMatchIn("reporta policia en waze"))
        // the Waze words don't open anything in other apps
        assertFalse(VoiceConfirm.canOpen(true, setOf("com.whatsapp"), "com.whatsapp", "Reportar", isListRow = false))
    }
}
