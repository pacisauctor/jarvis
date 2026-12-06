package com.jarvis.assistant.router

import com.jarvis.assistant.ai.AiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpanishCommandsTest {
    private fun p(s: String) = FastCommandRouter.parse(s)

    @Test fun opensApps() {
        assertEquals(FastCommand.OpenApp("youtube"), p("abre YouTube"))
        assertEquals(FastCommand.OpenApp("whatsapp"), p("Oye Jarvis, abre WhatsApp."))
        assertEquals(FastCommand.OpenApp("whatsapp"), p("por favor abre la aplicación de WhatsApp"))
        assertEquals(FastCommand.OpenApp("google maps"), p("puedes abrir Google Maps por favor"))
        assertEquals(FastCommand.OpenApp("calculadora"), p("abre la calculadora"))
        assertEquals(FastCommand.OpenCamera, p("abre la cámara"))
        assertEquals(FastCommand.OpenCamera, p("abre la camara"))
    }

    @Test fun navigation() {
        assertEquals(FastCommand.Press("back"), p("atrás"))
        assertEquals(FastCommand.Press("back"), p("vuelve"))
        assertEquals(FastCommand.Press("home"), p("ve al inicio"))
        assertEquals(FastCommand.Press("home"), p("pantalla de inicio"))
        assertEquals(FastCommand.Press("recents"), p("abre las apps recientes"))
        assertEquals(FastCommand.Press("notifications"), p("muéstrame las notificaciones"))
        assertEquals(FastCommand.Press("quick_settings"), p("abre los ajustes rápidos"))
        assertEquals(FastCommand.Screenshot, p("toma una captura de pantalla"))
        assertEquals(FastCommand.LockScreen, p("bloquea el teléfono"))
    }

    @Test fun scrolling() {
        assertEquals(FastCommand.Scroll("down"), p("desplázate hacia abajo"))
        assertEquals(FastCommand.Scroll("up"), p("sube"))
        assertEquals(FastCommand.Scroll("left"), p("desplázate a la izquierda"))
        assertNull(p("baja por mi feed de instagram y dale me gusta a las primeras cinco publicaciones"))
    }

    @Test fun volume() {
        assertEquals(FastCommand.Volume(VolumeChange.UP), p("sube el volumen"))
        assertEquals(FastCommand.Volume(VolumeChange.DOWN), p("baja el volumen"))
        assertEquals(FastCommand.Volume(VolumeChange.UP), p("más fuerte"))
        assertEquals(FastCommand.Volume(VolumeChange.DOWN), p("más bajo"))
        assertEquals(FastCommand.Volume(VolumeChange.SET, 40), p("pon el volumen al 40"))
        assertEquals(FastCommand.Volume(VolumeChange.SET, 100), p("volumen al máximo"))
        assertEquals(FastCommand.Volume(VolumeChange.MUTE), p("silenciar"))
        assertEquals(FastCommand.Volume(VolumeChange.UNMUTE), p("quita el silencio"))
    }

    @Test fun flashlight() {
        assertEquals(FastCommand.Flashlight(true), p("enciende la linterna"))
        assertEquals(FastCommand.Flashlight(true), p("prende la linterna"))
        assertEquals(FastCommand.Flashlight(false), p("apaga la linterna"))
        assertEquals(FastCommand.Flashlight(null), p("linterna"))
    }

    @Test fun music() {
        assertEquals(FastCommand.Media(MediaAction.PLAY), p("reproduce música"))
        assertEquals(FastCommand.Media(MediaAction.PLAY), p("pon música"))
        assertEquals(FastCommand.Media(MediaAction.PAUSE), p("pausa la música"))
        assertEquals(FastCommand.Media(MediaAction.PAUSE), p("pausa"))
        assertEquals(FastCommand.Media(MediaAction.NEXT), p("siguiente canción"))
        assertEquals(FastCommand.Media(MediaAction.PREVIOUS), p("canción anterior"))
    }

    @Test fun youtubeAndSearch() {
        assertEquals(FastCommand.PlayYouTube("bad bunny"), p("reproduce Bad Bunny en YouTube"))
        assertEquals(FastCommand.PlayYouTube("bad bunny"), p("abre youtube y reproduce Bad Bunny"))
        assertEquals(FastCommand.WebSearch("recetas de pozole", "youtube"), p("busca recetas de pozole en YouTube"))
        assertEquals(FastCommand.WebSearch("clima en monterrey", "google"), p("busca clima en Monterrey"))
        assertEquals(FastCommand.WebSearch("tacos cerca de mí", "google"), p("busca en Google tacos cerca de mí"))
    }

    @Test fun timeDateBattery() {
        assertEquals(FastCommand.Ask(QueryKind.TIME), p("¿qué hora es?"))
        assertEquals(FastCommand.Ask(QueryKind.TIME), p("dime la hora"))
        assertEquals(FastCommand.Ask(QueryKind.DATE), p("qué día es hoy"))
        assertEquals(FastCommand.Ask(QueryKind.BATTERY), p("cuánta batería tengo"))
    }

    @Test fun timersAndAlarms() {
        assertEquals(FastCommand.SetTimer(300), p("pon un temporizador de 5 minutos"))
        assertEquals(FastCommand.SetTimer(90), p("temporizador de 1 minuto 30 segundos"))
        assertEquals(FastCommand.SetTimer(1800), p("inicia un temporizador de media hora"))
        assertEquals(FastCommand.SetTimer(600), p("temporizador de diez minutos"))
        assertEquals(FastCommand.SetAlarm(7, 0), p("pon una alarma a las 7 de la mañana"))
        assertEquals(FastCommand.SetAlarm(19, 30), p("despiértame a las 7:30 de la tarde"))
        assertEquals(FastCommand.SetAlarm(6, 30), p("alarma a las 6 y media de la mañana"))
        assertEquals(FastCommand.SetAlarm(8, 15), p("alarma para las 8 y cuarto de la mañana"))
        assertEquals(FastCommand.SetAlarm(0, 0), p("alarma a las 12 de la noche"))
    }

    @Test fun calls() {
        assertEquals(FastCommand.CallContact("juan pérez"), p("llama a Juan Pérez"))
        assertEquals(FastCommand.CallContact("mamá"), p("llámale a mamá"))
        assertEquals(FastCommand.Dial("5551234567"), p("llama al 555 123 4567"))
    }

    @Test fun settingsPages() {
        assertEquals(FastCommand.OpenSettings("wifi"), p("abre los ajustes de wifi"))
        assertEquals(FastCommand.OpenSettings("bluetooth"), p("configuración de bluetooth"))
        assertEquals(FastCommand.OpenSettings("display"), p("ajustes de pantalla"))
        assertEquals(FastCommand.OpenSettings("battery"), p("ajustes de batería"))
        assertEquals(FastCommand.OpenSettings("wifi", toggleRequested = true), p("activa el wifi"))
        assertEquals(FastCommand.OpenSettings("bluetooth", toggleRequested = true), p("apaga el bluetooth"))
        assertEquals(FastCommand.OpenSettings("airplane", toggleRequested = true), p("activa el modo avión"))
    }

    @Test fun modesAndLanguage() {
        assertEquals(FastCommand.SetMode(AiMode.OFFLINE), p("cambia a modo sin conexión"))
        assertEquals(FastCommand.SetMode(AiMode.ONLINE), p("modo en línea"))
        assertEquals(FastCommand.SetMode(AiMode.AUTO), p("modo automático"))
        assertEquals(FastCommand.SetLanguage("es"), p("habla en español"))
        assertEquals(FastCommand.SetLanguage("en"), p("cambia a inglés"))
    }

    @Test fun tapAndType() {
        assertEquals(FastCommand.TapText("enviar"), p("toca enviar"))
        assertEquals(FastCommand.TapText("buscar"), p("pulsa el botón buscar"))
        assertEquals(FastCommand.TypeText("Hola, ¿cómo estás?"), p("escribe Hola, ¿cómo estás?"))
    }

    @Test fun guides() {
        assertEquals(FastCommand.Guide(GuideTopic.DARK_THEME), p("muéstrame cómo activar el modo oscuro"))
        assertEquals(FastCommand.Guide(GuideTopic.FONT_SIZE), p("muéstrame cómo cambiar el tamaño de la letra"))
    }

    @Test fun accentsDoNotMatter() {
        assertEquals(p("abre la cámara"), p("abre la camara"))
        assertEquals(p("qué hora es"), p("que hora es"))
        assertEquals(p("enciende la linterna"), p("ENCIENDE LA LINTERNA"))
    }

    @Test fun leavesOtherRequestsToTheModel() {
        assertNull(p("cuéntame un chiste"))
        assertNull(p("escríbele a mamá que ya voy en camino y pregúntale si necesita algo"))
        assertNull(p("qué opinas del clima"))
    }

    @Test fun englishIsUnchanged() {
        assertEquals(FastCommand.OpenApp("youtube"), p("open YouTube"))
        assertEquals(FastCommand.Volume(VolumeChange.UP), p("volume up"))
        assertEquals(FastCommand.Press("back"), p("go back"))
    }

    @Test fun foldKeepsLength() {
        val s = "cámara niño ñandú José"
        assertEquals(s.length, SpanishCommands.fold(s).length)
        assertEquals("camara nino nandu Jose", SpanishCommands.fold(s))
    }
}
