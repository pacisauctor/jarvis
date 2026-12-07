package com.jarvis.assistant.agent

import com.jarvis.assistant.i18n.Replies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceConfirmTest {
    private val apps = setOf("com.whatsapp", "com.samsung.android.messaging", "com.samsung.android.dialer")

    @Test fun sendAndCallButtonsInChosenAppsCanBeConfirmedByVoice() {
        for (label in listOf("Send", "Enviar", "Responder", "Mandar")) assertTrue(label, VoiceConfirm.allowed(true, apps, "com.whatsapp", label))
        for (label in listOf("Llamar", "Videollamada", "Call")) assertTrue(label, VoiceConfirm.allowed(true, apps, "com.samsung.android.dialer", label))
    }

    @Test fun onlyWhenTurnedOnAndOnlyInChosenApps() {
        assertFalse(VoiceConfirm.allowed(false, apps, "com.whatsapp", "Enviar"))
        assertFalse(VoiceConfirm.allowed(true, apps, "org.telegram.messenger", "Enviar")) // known, but not chosen
        assertFalse(VoiceConfirm.allowed(true, apps + "com.android.chrome", "com.android.chrome", "Send")) // not a messaging app
        assertFalse(VoiceConfirm.allowed(true, apps, null, "Enviar"))
    }

    @Test fun neverForMoneyDeletingOrPosting() {
        for (label in listOf("Pagar", "Enviar pago", "Send money", "Comprar", "Eliminar", "Borrar chat", "Publicar", "Compartir",
            "Transferir", "Siguiente", "Continuar", "")) {
            assertFalse(label, VoiceConfirm.allowed(true, apps, "com.whatsapp", label))
        }
        assertNull(VoiceConfirm.kindOf("Enviar ubicación y pagar ahora"))
    }

    @Test fun theQuestionIsWrittenByJarvisAndReadsBackTheDraft() {
        assertEquals("Shall I send this in WhatsApp: llego en 10 minutos?", VoiceConfirm.question("com.whatsapp", "Enviar", "llego en  10\nminutos"))
        assertEquals("Shall I send it in WhatsApp?", VoiceConfirm.question("com.whatsapp", "Enviar", null))
        assertEquals("Shall I call now in Samsung Teléfono?", VoiceConfirm.question("com.samsung.android.dialer", "Llamar", null))
        val long = "a".repeat(300)
        assertTrue(VoiceConfirm.question("com.whatsapp", "Send", long).length < 160)
    }

    @Test fun theQuestionIsSpokenInSpanish() {
        assertEquals("¿Envío esto en WhatsApp: llego en 10 minutos?",
            Replies.translate("Shall I send this in WhatsApp: llego en 10 minutos?", "es"))
        assertEquals("¿Llamo ahora en Samsung Teléfono?", Replies.translate("Shall I call now in Samsung Teléfono?", "es"))
        assertEquals("De acuerdo, no lo hice.", Replies.translate("Okay, I didn't do it.", "es"))
    }

    @Test fun onlyAClearYesConfirms() {
        assertTrue(SensitiveActions.isYes("sí"))
        assertTrue(SensitiveActions.isYes("sí, hazlo"))
        assertFalse(SensitiveActions.isYes("no"))
        assertFalse(SensitiveActions.isYes("espera"))
        assertFalse(SensitiveActions.isYes(null))
    }
}
