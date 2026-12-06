package com.jarvis.assistant.router

import com.jarvis.assistant.agent.SensitiveActions
import com.jarvis.assistant.ai.RoutePolicy
import com.jarvis.assistant.voice.VoiceInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Spanish parts that are not command parsing: memory sentences, the confirmation gate, stop words, chat routing. */
class SpanishSupportTest {
    private fun memory(s: String) = MemoryIntentParser.parse(s)

    @Test fun teachesAppNames() {
        assertEquals(MemoryIntent.TeachApp("yutub", "youtube"), memory("cuando diga yutub abre YouTube"))
        assertEquals(MemoryIntent.TeachApp("el face", "facebook"), memory("Oye Jarvis, cuando yo diga el face abre Facebook"))
        assertEquals(MemoryIntent.TeachApp("wasa", "whatsapp"), memory("wasa significa la app de WhatsApp"))
    }

    @Test fun teachesHowTheUserSounds() {
        assertEquals(MemoryIntent.TeachPhrase("yutub", "youtube"), memory("cuando digo yutub quiero decir youtube"))
    }

    @Test fun remembersAndForgets() {
        assertEquals(MemoryIntent.Remember("mi esposa se llama Ana", false), memory("recuerda que mi esposa se llama Ana"))
        assertEquals(MemoryIntent.Remember("prefiero respuestas cortas", true), memory("recuerda que prefiero respuestas cortas"))
        assertEquals(MemoryIntent.Forget("mi esposa"), memory("olvida mi esposa"))
        assertEquals(MemoryIntent.ListAll, memory("¿qué recuerdas de mí?"))
        assertEquals(MemoryIntent.ListAll, memory("muéstrame mis recuerdos"))
    }

    @Test fun ordinarySpanishIsNotAMemory() {
        assertNull(memory("recuerda"))
        assertNull(memory("abre YouTube"))
        assertNull(memory("cuéntame un chiste"))
    }

    @Test fun englishMemoryIsUnchanged() {
        assertEquals(MemoryIntent.TeachApp("yt", "youtube"), memory("when I say yt open YouTube"))
        assertEquals(MemoryIntent.ListAll, memory("what do you remember"))
    }

    @Test fun spanishButtonsNeedConfirmation() {
        for (label in listOf("Enviar", "enviar mensaje", "Llamar", "Eliminar", "Borrar", "Pagar ahora", "Comprar", "Publicar", "Responder", "Compartir", "  Enviar  ")) {
            assertTrue(label, SensitiveActions.needsConfirmation(label))
        }
        for (label in listOf("Mensajes", "Llamadas", "Enviado", "Comprobar", "Pagina", "Buscar", "Configuración", "Marcador")) {
            assertFalse(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun spanishYesConfirms() {
        for (a in listOf("sí", "Sí.", "claro", "de acuerdo", "adelante", "envíalo", "hazlo", "¡sí!", "Por supuesto", "sí, llama")) assertTrue(a, SensitiveActions.isYes(a))
        for (a in listOf("no", "no lo envíes", "sí no espera", "tal vez", "mejor no", "")) assertFalse(a, SensitiveActions.isYes(a))
        // Short words that are common in other sentences, or in background audio, never confirm.
        for (a in listOf("si", "va", "sale", "vale", "dale", "sip", "órale")) assertFalse(a, SensitiveActions.isYes(a))
    }

    @Test fun onlyNonFinishingSpanishButtonsAreTappedForTheUser() {
        assertTrue(SensitiveActions.canNavigate("Buscar", false))
        assertTrue(SensitiveActions.canNavigate("Atrás", false))
        assertTrue(SensitiveActions.canNavigate("Página siguiente", false))
        // "Siguiente" and "Continuar" are the step buttons of payment and sign-up forms: the person taps them.
        for (label in listOf("Siguiente", "Anterior", "Continuar", "Inicio")) assertFalse(label, SensitiveActions.canNavigate(label, false))
    }

    @Test fun spanishStopWords() {
        for (a in listOf("para", "detente", "cancela eso", "olvídalo", "silencio", "Espera.")) assertTrue(a, VoiceInput.isStopCommand(a))
        assertFalse(VoiceInput.isStopCommand("abre youtube"))
        assertTrue(VoiceInput.isBargeIn("detente", setOf("hola", "listo")))
    }

    @Test fun jarvisOwnSiPromptIsStripped() {
        assertEquals("Abre youtube", VoiceInput.clean("Jarvis ¿sí? abre youtube"))
    }

    @Test fun spanishChatGoesToTheCloud() {
        assertFalse(RoutePolicy.preferLocalForChat("¿cómo está el clima en Monterrey?"))
        assertFalse(RoutePolicy.preferLocalForChat("dime una receta para hacer pozole"))
        assertTrue(RoutePolicy.preferLocalForChat("tell me a joke"))
    }

    @Test fun lexiconKeepsAccentsInOnePiece() {
        // "José" must reach the contact lookup as one name, not as "Jose" plus a loose accent.
        assertEquals("llama a josé", Lexicon.clean("Oye Jarvis, ¡llama a José, por favor!"))
        assertEquals("josé", Lexicon.normalize("José"))
        assertEquals("josé".length, Lexicon.normalize("José").length)
    }

    @Test fun callsContactsWithAccents() {
        assertEquals(FastCommand.CallContact("josé"), FastCommandRouter.parse("llama a José"))
        assertEquals(FastCommand.CallContact("maría josé"), FastCommandRouter.parse("llámale a María José por favor"))
    }
}
