package com.jarvis.assistant.voice

import com.jarvis.assistant.router.AppEntry
import com.jarvis.assistant.router.AppMatcher
import com.jarvis.assistant.router.FastCommand
import com.jarvis.assistant.router.FastCommandRouter
import com.jarvis.assistant.service.JarvisService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The transcripts below are what the offline Spanish recognizer (Kroko) wrote for synthetic speech of
 * "Jarvis, abre WhatsApp" and similar, with Mexican and Spanish voices. The wake word is caught by the keyword spotter
 * and replayed into the recognizer, which has no "Jarvis" and spells it its own way.
 */
class SpanishWakeWordTest {
    private val apps = listOf(AppEntry("WhatsApp", "com.whatsapp"), AppEntry("YouTube", "com.google.android.youtube"))

    private fun heard(transcript: String): FastCommand? = FastCommandRouter.parse(VoiceInput.clean(transcript))

    @Test fun misheardWakeWordIsRemoved() {
        assertEquals("Abre WhatsApp", VoiceInput.clean("Harvis abre WhatsApp"))
        assertEquals("Abre WhatsApp", VoiceInput.clean("Harris abre WhatsApp"))
        assertEquals("Abre WhatsApp", VoiceInput.clean("E. Harvis abre WhatsApp"))
        assertEquals("Abre WhatsApp", VoiceInput.clean("Hey Harris abre WhatsApp"))
        assertEquals("Abre WhatsApp, por favor", VoiceInput.clean("Harvis abre WhatsApp, por favor"))
        assertEquals("Llama a mamá", VoiceInput.clean("Harris llama a mamá"))
    }

    @Test fun theCommandIsThenAnInstantCommand() {
        for (t in listOf("Harvis abre WhatsApp", "E. Harvis abre WhatsApp", "Hey Harris abre WhatsApp", "Harvis abre WhatsApp, por favor")) {
            val cmd = heard(t)
            assertTrue(t, cmd is FastCommand.OpenApp)
            assertEquals(t, "com.whatsapp", AppMatcher.match((cmd as FastCommand.OpenApp).query, apps).app?.packageName)
        }
        assertEquals(FastCommand.CallContact("mamá"), heard("Harris llama a mamá"))
    }

    @Test fun spanishSpellingsOfAppNamesAreFound() {
        for (name in listOf("wasap", "guasap", "uatsap", "wassap", "whats")) {
            assertEquals(name, "com.whatsapp", AppMatcher.match(name, apps).app?.packageName)
        }
        for (name in listOf("yo tuve", "youtuber")) {
            assertEquals(name, "com.google.android.youtube", AppMatcher.match(name, apps).app?.packageName)
        }
    }

    @Test fun aRealWordAloneIsNotTakenForTheWakeWord() {
        // Nothing is removed when the word is the whole command, or when it is not at the start.
        assertEquals("Harris", VoiceInput.clean("Harris"))
        assertEquals("Llama a Harris", VoiceInput.clean("llama a Harris"))
        assertFalse(VoiceInput.isSpanishJarvis("abre"))
        assertFalse(VoiceInput.isSpanishJarvis("mamá"))
    }

    @Test fun spanishPhoneRequestsGoToThePhoneAgentNotToChat() {
        for (t in listOf("abre WhatsApp y escríbele a mamá que ya voy", "mándale un mensaje a Juan", "ábreme Instagram y busca recetas",
            "pon música de Bad Bunny en Spotify", "envíale a Ana la foto")) {
            assertTrue(t, JarvisService.SPANISH_PHONE_ACTION.containsMatchIn(com.jarvis.assistant.router.SpanishCommands.fold(t.lowercase())))
        }
        for (t in listOf("cuéntame un chiste", "qué opinas de la película", "cuál es la capital de Francia")) {
            assertFalse(t, JarvisService.SPANISH_PHONE_ACTION.containsMatchIn(com.jarvis.assistant.router.SpanishCommands.fold(t.lowercase())))
        }
    }

    @Test fun choosingSomethingOnScreenIsAPhoneRequest() {
        for (t in listOf("de la segunda persona en el grupo", "selecciona el chat de Ana", "elige la conversación con mamá", "dale al contacto de Juan")) {
            assertTrue(t, JarvisService.SPANISH_PHONE_ACTION.containsMatchIn(com.jarvis.assistant.router.SpanishCommands.fold(t.lowercase())))
        }
    }

    @Test fun generalQuestionsStayInChatAfterAPhoneTask() {
        for (t in listOf("cuéntame un chiste", "¿Qué opinas de la película?", "Cuál es la capital de Francia", "why is the sky blue")) {
            assertTrue(t, JarvisService.isGeneralQuestion(t))
        }
        for (t in listOf("de la segunda persona en el grupo", "la de arriba", "a Juan", "the second one")) {
            assertFalse(t, JarvisService.isGeneralQuestion(t))
        }
    }
}
