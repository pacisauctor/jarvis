package com.jarvis.assistant.i18n

import com.jarvis.assistant.persona.Persona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepliesTest {
    private fun es(s: String) = Replies.translate(s, "es")

    @Test fun otherLanguagesAreUnchanged() {
        assertEquals("Opened YouTube.", Replies.translate("Opened YouTube.", "en"))
        assertEquals("Opened YouTube.", Replies.translate("Opened YouTube.", "hi"))
    }

    @Test fun fixedSentences() {
        assertEquals("Listo.", es("Done."))
        assertEquals("Volumen subido.", es("Volume increased.".trim()))
        assertEquals("Linterna encendida.", es("Flashlight on."))
        assertEquals("¿Sí?", es("Yes?"))
    }

    @Test fun sentencesWithNames() {
        assertEquals("Abrí YouTube.", es("Opened YouTube."))
        assertEquals("Abrí WhatsApp.", es("Opened WhatsApp (com.whatsapp)."))
        assertEquals("No pude abrir Spotify.", es("I couldn't open Spotify."))
        assertEquals("Llamando a Juan Pérez.", es("Calling Juan Pérez."))
        assertEquals("Buscando tacos en Google.", es("Searching Google for tacos."))
        assertEquals("¿Querías decir Instagram?", es("Did you mean Instagram?"))
        assertEquals("¿Cuál: Ana López o Ana Ruiz? Di el nombre completo.", es("Which one: Ana López or Ana Ruiz? Please say the full name."))
    }

    @Test fun numbersAndUnits() {
        assertEquals("La batería está al 80 por ciento y cargando.", es("Battery is at 80 percent and charging."))
        assertEquals("La batería está al 80 por ciento.", es("Battery is at 80 percent."))
        assertEquals("El volumen está al 40 por ciento.", es("Volume is 40 percent."))
        assertEquals("Le pedí a tu app de reloj que inicie un temporizador de 5 minutos.", es("I've asked your clock app to start a 5 minutes timer."))
        assertEquals("Okay, olvidé 1 cosa.".replace("Okay", "De acuerdo"), es("Okay, I forgot 1 thing."))
        assertEquals("De acuerdo, olvidé 3 cosas.", es("Okay, I forgot 3 things."))
    }

    @Test fun timeAndDate() {
        assertEquals("Son las 15:45.", es("It's 15:45."))
        assertEquals("Es la 1:05.", es("It's 1:05."))
        assertEquals("Hoy es lunes 5 de diciembre.", es("Today is lunes 5 de diciembre."))
    }

    @Test fun scrolling() {
        assertEquals("Desplazado abajo.", es("Scrolled down."))
        assertEquals("Desplazado a la izquierda.", es("Scrolled left."))
    }

    @Test fun statusLines() {
        assertEquals("Di \"Hey Jarvis\"", es("Say \"Hey Jarvis\""))
        assertEquals("Trabajando en: abre YouTube", es("Working on: abre YouTube"))
    }

    @Test fun severalSentencesAreTranslatedOneByOne() {
        // The first reply of the day carries the greeting in front of the answer.
        assertEquals("Buenas noches, señor. Son las 17:50.", es("Good evening, sir. It's 17:50."))
        assertEquals("Buenos días, señor. Abrí YouTube.", es("Good morning, sir. Opened YouTube."))
        // A sentence that is not known stays as it is; the known one next to it is still translated.
        assertEquals("Hola, ¿qué tal? Listo.", es("Hola, ¿qué tal? Done."))
    }

    @Test fun anythingElseIsReturnedAsItIs() {
        assertEquals("Hola, ¿en qué te ayudo?", es("Hola, ¿en qué te ayudo?"))
        assertEquals("A sentence nobody wrote a translation for.", es("A sentence nobody wrote a translation for."))
        assertFalse(Replies.canTranslate("A sentence nobody wrote a translation for."))
    }

    @Test fun everyPersonaSentenceIsTranslated() {
        Persona.ALL_GREETINGS.forEach { assertTrue(it, Replies.canTranslate(it)) }
        Persona.ACKNOWLEDGEMENTS.forEach { assertTrue(it, Replies.canTranslate(it)) }
        listOf(0, 8, 14, 20).forEach { assertTrue(Replies.canTranslate(Persona.greetingPrefix(it))) }
    }
}
