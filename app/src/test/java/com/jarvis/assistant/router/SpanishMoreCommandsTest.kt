package com.jarvis.assistant.router

import com.jarvis.assistant.i18n.Replies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The everyday requests that used to go to the AI model and now run on the phone. */
class SpanishMoreCommandsTest {
    private fun p(s: String) = FastCommandRouter.parse(s)

    @Test fun mutesThePhone() {
        assertEquals(FastCommand.Volume(VolumeChange.MUTE), p("silencia el teléfono"))
        assertEquals(FastCommand.Volume(VolumeChange.MUTE), p("ponlo en silencio"))
    }

    @Test fun opensTheSettingsPageAndroidKeepsForThePerson() {
        assertEquals(FastCommand.OpenSettings("display"), p("sube el brillo"))
        assertEquals(FastCommand.OpenSettings("display"), p("baja el brillo"))
        assertEquals(FastCommand.OpenSettings("display"), p("brillo al máximo"))
        assertEquals(FastCommand.OpenSettings("dnd"), p("activa no molestar"))
        assertEquals(FastCommand.OpenSettings("battery"), p("activa el ahorro de batería"))
        assertEquals(FastCommand.OpenSettings("display"), p("rota la pantalla"))
        assertEquals(FastCommand.Guide(GuideTopic.DARK_THEME), p("modo oscuro"))
        assertEquals(FastCommand.Guide(GuideTopic.DARK_THEME), p("activa el modo oscuro"))
    }

    @Test fun closingAnAppGoesHome() {
        assertEquals(FastCommand.Press("home"), p("cierra WhatsApp"))
        assertEquals(FastCommand.Press("home"), p("cierra la app"))
        assertEquals(FastCommand.Press("home"), p("sal de YouTube"))
        assertNull(p("cierra sesión en Facebook"))
    }

    @Test fun cameraRecorderAndClock() {
        assertEquals(FastCommand.OpenCamera, p("toma una foto"))
        assertEquals(FastCommand.OpenCamera, p("tómame una selfie"))
        assertEquals(FastCommand.RecordAudio, p("graba un audio"))
        assertEquals(FastCommand.RecordAudio, p("graba una nota de voz"))
        assertEquals(FastCommand.ShowAlarms, p("qué alarmas tengo"))
        assertEquals(FastCommand.ShowAlarms, p("cancela la alarma"))
        assertEquals(FastCommand.ShowAlarms, p("borra la alarma de las 7"))
        assertEquals(FastCommand.OpenApp("clock"), p("inicia el cronómetro"))
    }

    @Test fun music() {
        assertEquals(FastCommand.PlayMusic("bad bunny", "spotify"), p("pon Bad Bunny en Spotify"))
        assertEquals(FastCommand.PlayMusic("bad bunny", "spotify"), p("pon música de Bad Bunny en Spotify"))
        assertEquals(FastCommand.PlayMusic("despacito"), p("reproduce Despacito"))
        assertEquals(FastCommand.PlayMusic("shakira"), p("pon canciones de Shakira"))
        // Still music controls, not a search.
        assertEquals(FastCommand.Media(MediaAction.PLAY), p("reproduce música"))
        // A voice note or a message is not a song: left to the model.
        assertNull(p("reproduce el audio de mamá"))
    }

    @Test fun directions() {
        assertEquals(FastCommand.Navigate("home"), p("llévame a casa"))
        assertEquals(FastCommand.Navigate("work"), p("llévame al trabajo"))
        assertEquals(FastCommand.Navigate("aeropuerto"), p("cómo llego al aeropuerto"))
        assertEquals(FastCommand.Navigate("plaza garibaldi"), p("navega a Plaza Garibaldi"))
    }

    @Test fun reminders() {
        assertEquals(FastCommand.Remind("comprar leche"), p("recuérdame comprar leche"))
        assertEquals(FastCommand.Remind("sacar la basura", seconds = 600), p("recuérdame sacar la basura en 10 minutos"))
        assertEquals(FastCommand.Remind("llamar a mamá", 17, 0), p("recuérdame llamar a mamá a las 5 de la tarde"))
        assertEquals(FastCommand.Remind("tomar la pastilla", seconds = 1800), p("recuérdame tomar la pastilla en media hora"))
    }

    @Test fun englishWorksToo() {
        assertEquals(FastCommand.Navigate("home"), p("directions home"))
        assertEquals(FastCommand.Navigate("airport"), p("directions to the airport"))
        // Unchanged meaning from before: these are the home screen.
        assertEquals(FastCommand.Press("home"), p("take me home"))
        assertEquals(FastCommand.Press("home"), p("navigate home"))
        assertEquals(FastCommand.PlayMusic("daft punk", "spotify"), p("play daft punk on spotify"))
        assertEquals(FastCommand.Remind("buy milk", 17, 0), p("remind me to buy milk at 5 pm"))
        assertEquals(FastCommand.Remind("look at the stars"), p("remind me to look at the stars"))
        assertEquals(FastCommand.ShowAlarms, p("show my alarms"))
    }

    @Test fun repliesAreSpanish() {
        fun es(s: String) = Replies.translate(s, "es")
        assertEquals("Abriendo los ajustes de pantalla.", es("Opening Display settings."))
        assertEquals("Abriendo los ajustes de No molestar.", es("Opening Do not disturb settings."))
        assertEquals("Reproduciendo bad bunny en Spotify.", es("Playing bad bunny on Spotify."))
        assertEquals("Abriendo la ruta a casa.", es("Starting directions to home."))
        assertEquals("Te lo recordaré a las 17:00: comprar leche.", es("I'll remind you to comprar leche at 17:00."))
        assertEquals("Abriendo tus alarmas.", es("Opening your alarms."))
    }

    @Test fun notMistakenForMemory() {
        // "borra la alarma" is a phone command, not "forget the memory called alarma".
        assertNull(MemoryIntentParser.parse("borra la alarma"))
        assertEquals(MemoryIntent.Forget("mi esposa"), MemoryIntentParser.parse("olvida mi esposa"))
        assertEquals(MemoryIntent.Forget("el wifi"), MemoryIntentParser.parse("borra el recuerdo sobre el wifi"))
    }
}
