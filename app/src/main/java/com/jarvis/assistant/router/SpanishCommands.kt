package com.jarvis.assistant.router

import java.text.Normalizer

/**
 * Understands simple phone commands in Spanish ("abre YouTube", "sube el volumen", "pon un temporizador de 5 minutos").
 *
 * It does not parse commands a second time. A Spanish command is rewritten into the English form the existing
 * [FastCommandRouter] already parses ("open YouTube", "volume up", "set a timer for 5 minutes"), and that is parsed as
 * usual. Names, searches and typed text keep the user's own words, including accents. Keywords are matched without
 * accents ("camara" and "cámara" are the same), because speech recognizers are inconsistent with them.
 * Pure logic, no Android classes.
 */
object SpanishCommands {
    private val MARKS = Regex("\\p{Mn}+")

    /** [s] without accents or diacritics ("cámara" -> "camara", "niño" -> "nino"). Same length as [s] when [s] is NFC. */
    fun fold(s: String): String = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")

    /** The English form of the Spanish command [cleaned] (from [Lexicon.clean]), or null if it isn't one. */
    fun toEnglish(cleaned: String): String? {
        val orig = Normalizer.normalize(cleaned, Normalizer.Form.NFC)
        if (orig.isEmpty()) return null
        val folded = fold(orig)
        for (rule in RULES) rule(Text(folded, orig))?.let { return it }
        return null
    }

    /** "escribe hola, nos vemos" -> type that text. [raw] keeps the user's capitals and punctuation. */
    fun typeText(raw: String): FastCommand.TypeText? {
        val text = TYPE.matchEntire(raw.trim())?.groupValues?.get(1)?.trim().orEmpty()
        return if (text.isNotEmpty() && text.length <= 300) FastCommand.TypeText(text) else null
    }

    private val TYPE = Regex("""^\W*(?:(?:oye|hey|ok)\s+jarvis\W*)?(?:por favor\s+)?(?:escribe|escribir|teclea|teclear)\s+(.+?)[\s.]*$""", RegexOption.IGNORE_CASE)

    // ---- the text being matched ----

    /** [f] is the accent-free text the rules match; [o] the same text with accents, used for the words the user said. */
    private class Text(val f: String, val o: String) {
        val words = f.split(' ').filter { it.isNotEmpty() }
        fun has(vararg w: String) = w.any { it in words }
        fun hasAny(set: Set<String>) = words.any { it in set }
        /** Text of group [i] of [m], with the user's accents. */
        fun g(m: MatchResult, i: Int): String = m.groups[i]?.let { o.substring(it.range.first, it.range.last + 1) }.orEmpty().trim()
    }

    private fun rule(pattern: String, make: (Text, MatchResult) -> String?): (Text) -> String? {
        val regex = Regex(pattern)
        return { t -> regex.matchEntire(t.f)?.let { make(t, it) } }
    }

    // ---- words ----

    private val NUMBERS = mapOf(
        "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7,
        "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "quince" to 15, "veinte" to 20, "treinta" to 30,
        "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60,
    )
    private const val NUM = """(\d{1,3}|un|uno|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|quince|veinte|treinta|cuarenta|cincuenta|sesenta)"""
    private fun number(s: String): Int? = s.toIntOrNull() ?: NUMBERS[s]

    private val UP = setOf("sube", "subir", "subele", "subeme", "subas", "aumenta", "aumentar", "aumentale", "alza", "alzar", "arriba", "mayor", "alto", "fuerte", "fuertes", "mas")
    private val DOWN = setOf("baja", "bajar", "bajale", "bajame", "bajes", "disminuye", "disminuir", "reduce", "reducir", "menos", "bajo", "suave", "menor", "abajo")
    private val ON = setOf("enciende", "encender", "enciendela", "prende", "prender", "prendela", "activa", "activar", "activala", "pon", "poner", "enciendas", "prendas")
    private val OFF = setOf("apaga", "apagar", "apagala", "desactiva", "desactivar", "desactivala", "quita", "quitar", "apagues")
    private val OPEN_VERBS = "abre|abrir|abri|abras|abreme|lanza|lanzar|inicia|iniciar|ejecuta|ejecutar|entra a|entra en|ve a|ir a|cambia a|pasa a|muestrame|muestra|mostrar"
    private val SHOW_VERBS = "abre|abrir|abras|muestra|muestrame|mostrar|baja|bajar|despliega|desplegar|revisa|revisar|ver|ve a|ir a"

    private val PAGES = linkedMapOf(
        "wifi" to "wifi", "wi fi" to "wifi", "bluetooth" to "bluetooth", "bateria" to "battery", "pantalla" to "display",
        "brillo" to "brightness", "sonido" to "sound", "volumen" to "sound", "ubicacion" to "location", "gps" to "location",
        "modo avion" to "airplane", "avion" to "airplane", "punto de acceso" to "hotspot", "zona wifi" to "hotspot", "hotspot" to "hotspot",
        "datos moviles" to "mobile data", "datos" to "mobile data", "aplicaciones" to "apps", "apps" to "apps",
        "almacenamiento" to "storage", "accesibilidad" to "accessibility", "opciones de desarrollador" to "developer",
        "desarrollador" to "developer", "notificaciones" to "notification", "fecha y hora" to "date", "fecha" to "date", "idioma" to "language",
    )
    /** The settings that can be switched on or off by voice; Android only lets the user flip them, so Jarvis opens their page. */
    private val TOGGLES = setOf("wifi", "bluetooth", "airplane", "hotspot", "mobile data", "location")

    private const val DIRECTIONS_VERBS = "llevame|llevarme|navega|navegar|vamos|como llego|como llegar|ruta|quiero ir|indicaciones para ir|dame la ruta"

    /** "Waze" and how the Spanish recognizer may write it, then Google Maps (accent-free). */
    private const val NAV_APPS = "waze|weis|gueis|wase|google maps|maps|mapas|google mapas"
    private fun navApp(word: String) = if (fold(word).lowercase().contains("map")) "maps" else "waze"
    private val NAV_APP = Regex("""^(.+?) (?:en|con|por|usando|desde) (waze|weis|güeis|gueis|wase|google maps|maps|mapas|google mapas)$""", RegexOption.IGNORE_CASE)
    private val NO_TOLLS = Regex("""^(.+?),? (?:sin|evitando|evita|no quiero) (?:pagar )?(?:los |las )?(?:peajes?|casetas?|cuotas?|autopistas de peaje)$""", RegexOption.IGNORE_CASE)

    /**
     * "directions to <place>[ on waze][ avoiding tolls]" from the words after "llévame a". [app] is the app named before
     * the verb ("abre Waze y llévame..."); one named after the place ("... en Waze") also counts.
     */
    private fun directions(words: String, app: String?): String? {
        var rest = words.trim()
        var named = app
        var tolls = false
        repeat(2) {
            NO_TOLLS.matchEntire(rest)?.let { tolls = true; rest = it.groupValues[1].trim() }
            NAV_APP.matchEntire(rest)?.let { m -> named = navApp(m.groupValues[2]); rest = m.groupValues[1].trim() }
        }
        val dest = rest.removePrefix("la ").removePrefix("el ").removePrefix("mi ").trim()
        val place = when (fold(dest).lowercase()) {
            // Not "take me home": in English that already means the home screen.
            "casa", "mi casa" -> "home"
            "trabajo", "oficina", "chamba", "la oficina" -> "work"
            "" -> return null
            else -> dest
        }
        return "directions to $place" + (named?.let { " on $it" } ?: "") + (if (tolls) " avoiding tolls" else "")
    }

    private fun pageIn(f: String): String? = PAGES.entries.firstOrNull { (k, _) -> " $f ".contains(" $k ") }?.value

    private fun scrollDirection(t: Text): String? {
        val ok = setOf("desplazate", "desplaza", "desplazar", "baja", "bajar", "sube", "subir", "scroll", "haz", "hacia", "para", "abajo", "arriba",
            "la", "pantalla", "un", "poco", "mas", "izquierda", "derecha", "a", "el", "pagina", "adelante", "atras")
        if (t.words.size > 6 || !t.words.all { it in ok }) return null
        val verb = t.hasAny(setOf("desplazate", "desplaza", "desplazar", "baja", "bajar", "sube", "subir", "scroll"))
        if (!verb) return null
        return when {
            t.has("arriba", "sube", "subir") -> "up"
            t.has("izquierda") -> "left"
            t.has("derecha") -> "right"
            else -> "down"
        }
    }

    // ---- the rules, most specific first ----

    private val RULES: List<(Text) -> String?> = listOf(
        // language and mode
        rule("""(?:habla|hablame|escucha|escuchame|responde|contesta|cambia|cambiar|pon|usa|entiende|entiendeme)(?: a| en| me en| el)?(?: modo)? (espanol|castellano|ingles|hindi|hinglish)""") { _, m ->
            "speak " + when (m.groupValues[1]) { "ingles" -> "english"; "hindi" -> "hindi"; "hinglish" -> "hinglish"; else -> "spanish" }
        },
        rule("""(?:(?:cambia|cambiar|pon|usa|activa|ve|pasa) (?:a |al )?)?(?:el )?modo (sin conexion|offline|fuera de linea|en linea|online|con conexion|automatico|auto)""") { _, m ->
            "switch to " + when (m.groupValues[1]) {
                "sin conexion", "offline", "fuera de linea" -> "offline"
                "en linea", "online", "con conexion" -> "online"
                else -> "auto"
            } + " mode"
        },
        // navigation
        rule("""(?:(?:ve|vuelve|volver|regresa|regresar|vamos) )?(?:hacia atras|atras)|vuelve|volver|regresa|regresar|ve atras""") { _, _ -> "back" },
        rule("""(?:(?:ve|ir|vuelve|volver|regresa|regresar|llevame|muestrame|vamos) )?(?:(?:a|al) )?(?:la |el )?(?:pantalla de |pantalla )?(?:inicio|principal|home)(?: pantalla)?""") { _, _ -> "home" },
        rule("""(?:(?:abre|abrir|muestra|muestrame|ve a|ir a) )?(?:las |la |mis )?(?:apps |aplicaciones )?(?:recientes|abiertas)|cambiar de app|cambiar de aplicacion""") { _, _ -> "recent apps" },
        rule("""(?:(?:$SHOW_VERBS) )?(?:las |mis |el |la )?(?:panel de |bandeja de |barra de )?notificaciones(?: panel| bandeja)?""") { _, _ -> "notifications" },
        rule("""(?:(?:abre|abrir|muestra|muestrame|baja|bajar|despliega) )?(?:los |el |la )?(?:ajustes rapidos|configuracion rapida|panel rapido|panel de ajustes rapidos)""") { _, _ -> "quick settings" },
        rule("""(?:(?:toma|tomar|haz|hacer|saca|sacar|dame) )?(?:una |la )?(?:captura|captura de pantalla|pantallazo|screenshot)(?: de pantalla)?|(?:toma|haz|saca) (?:una )?foto de (?:la )?pantalla""") { _, _ -> "screenshot" },
        rule("""(?:bloquea|bloquear|bloqueala)(?: el| la)?(?: telefono| celular| movil| pantalla| dispositivo)?""") { _, _ -> "lock phone" },
        { t -> scrollDirection(t)?.let { "scroll $it" } },
        // how-to guides
        rule("""(?:muestrame|ensename|guiame|dime) (?:como|para) (?:activar|poner|usar|cambiar|activo|pongo|uso|cambio)(?: el| la)? (?:modo oscuro|tema oscuro)""") { _, _ -> "show me how to use dark mode" },
        rule("""(?:muestrame|ensename|guiame|dime) (?:como|para) (?:cambiar|cambio|ajustar|ajusto|agrandar|aumentar|hacer mas grande)(?: el| la)? (?:tamano|letra|texto)(?: de(?: la)?)?(?: letra| texto| fuente)?""") { _, _ -> "show me how to change text size" },
        rule("""(?:muestrame|ensename|guiame|dime) (?:como|para) (?:cambiar|cambio|ajustar|ajusto|activar|configurar)(?: las| los)? notificaciones(?: de(?:l)?(?: la)?| para(?: la)?) (.+)""") { t, m ->
            "show me how to change notifications for ${t.g(m, 1).removePrefix("la ").removePrefix("el ").removeSuffix(" app")}"
        },
        // phone settings Android only lets the person change: their page is opened
        rule("""(?:(?:activa|activar|pon|poner|quita|quitar|desactiva|desactivar|usa|usar|cambia a|cambiar a) (?:el |la )?)?(?:modo|tema) (?:oscuro|noche|nocturno)""") { _, _ -> "show me how to use dark mode" },
        { t -> if (t.words.size <= 6 && t.has("brillo")) "brightness settings" else null },
        { t -> if (t.words.size <= 6 && t.f.contains("no molestar")) "dnd settings" else null },
        { t -> if (t.words.size <= 7 && Regex("""ahorro de (?:bateria|energia)|ahorrar bateria|modo ahorro""").containsMatchIn(t.f)) "battery saver settings" else null },
        { t -> if (t.words.size <= 6 && Regex("""\b(rota|rotar|gira|girar|rotacion|giro)\b""").containsMatchIn(t.f) && t.has("pantalla", "rotacion", "automatica", "giro")) "rotation settings" else null },
        // closing an app: Android doesn't let one app close another, so Jarvis goes to the home screen
        rule("""(?:cierra|cerrar|cierrame|sal de|salte de|salir de)(?: la| el| esta| este)? (?:app|aplicacion|todo|[a-z0-9]+(?: [a-z0-9]+)?)""") { t, _ ->
            if (t.has("sesion", "cuenta", "puerta", "ventana")) null else "home"
        },
        // camera, recorder, clock
        rule("""(?:toma|tomar|tomame|saca|sacar|haz|hazme|hacer) (?:una |la |un )?(?:foto|fotografia|selfie|video)(?: .*)?""") { _, _ -> "open camera" },
        rule("""(?:graba|grabar|grabame|haz|crea) (?:un |una )?(?:audio|nota de voz|mensaje de voz|grabacion|voz)(?: .*)?|(?:abre|abrir) (?:la )?grabadora(?: de voz)?""") { _, _ -> "record audio" },
        rule("""(?:(?:que|cuales) alarmas (?:tengo|hay)|(?:muestrame|ver|abre|revisa|ensename) (?:mis |las )?alarmas|(?:cancela|cancelar|borra|borrar|elimina|eliminar|quita|quitar|apaga|apagar|desactiva|desactivar) (?:la |las |mi |mis |esa |esta )?alarmas?)(?: .*)?""") { _, _ -> "show my alarms" },
        rule("""(?:(?:inicia|iniciar|abre|abrir|pon|empieza) (?:el |un )?)?cronometro""") { _, _ -> "open clock" },
        // directions and reminders
        // "abre Waze y llévame a casa", "con Waze llévame al aeropuerto"
        rule("""(?:abre|abrir|abreme|usa|usar|usando|con|en|por) ($NAV_APPS) (?:y |e |para |luego )?($DIRECTIONS_VERBS)(?: hacia| hasta| para| a| al| a la)? (.+)""") { t, m ->
            directions(t.g(m, 3), navApp(m.groupValues[1]))
        },
        rule("""(?:$DIRECTIONS_VERBS)(?: hacia| hasta| para| a| al| a la)? (.+)""") { t, m -> directions(t.g(m, 1), null) },
        { t -> remind(t) },
        // volume
        { t -> volume(t) },
        // flashlight
        { t -> flashlight(t) },
        // time, date, battery
        rule("""(?:que hora es|que horas son|dime la hora|dame la hora|me dices la hora|dime que hora es|cual es la hora|la hora|hora actual|que hora tienes)(?: ahora| actual| ahorita)?""") { _, _ -> "what time is it" },
        rule("""(?:que (?:fecha|dia) es(?: hoy)?|dime la fecha|cual es la fecha(?: de hoy)?|fecha de hoy|en que dia estamos|a cuanto estamos|dime que dia es(?: hoy)?)""") { _, _ -> "what is the date" },
        rule("""(?:cuanta bateria (?:tengo|me queda|queda|hay|tiene)|nivel de (?:la )?bateria|como esta la bateria|estado de (?:la )?bateria|porcentaje de (?:la )?bateria|bateria|que bateria tengo|cuanto le queda de bateria)""") { _, _ -> "battery level" },
        // timers and alarms
        { t -> timer(t) },
        { t -> alarm(t) },
        // YouTube and searches (before music, so "pon X en youtube" is a video)
        rule("""(?:(?:abre|abrir|ve a|ir a) )?youtube(?: app)? (?:y |luego |despues )?(?:reproduce|reproducir|pon|poner|ver|mira|busca)(?:me)? (.+)""") { t, m -> "play ${t.g(m, 1)} on youtube" },
        rule("""(?:en )?youtube (?:reproduce|pon|poner|busca|ver|mira) (.+)""") { t, m -> "play ${t.g(m, 1)} on youtube" },
        rule("""(reproduce|reproducir|pon|poner|pone|toca|ver|mira|busca|buscar) (.+?) (?:en|por|desde|de) youtube""") { t, m ->
            val q = t.g(m, 2)
            if (m.groupValues[1].startsWith("busc")) "search for $q on youtube" else "play $q on youtube"
        },
        rule("""(?:pon|ponme|poner|reproduce|reproducir|reproduceme|toca|tocar|quiero escuchar|escuchar)(?: la cancion| las canciones de| canciones de| musica de| la musica de| el album| algo de)? (.+?) (?:en|por|desde) spotify""") { t, m ->
            "play ${t.g(m, 1)} on spotify"
        },
        // any other "play <song>": handed to the music app; recordings and messages are left to the model, and a bare
        // "reproduce música" stays a play button
        rule("""(?:reproduce|reproducir|reproduceme|quiero escuchar|(?:pon|ponme|poner|toca) (?:la cancion|las canciones de|canciones de|musica de|la musica de|el album|algo de))(?: la cancion| las canciones de| canciones de| musica de| la musica de| el album| algo de)? (.+)""") { t, m ->
            val q = t.g(m, 1)
            val fq = fold(q).lowercase()
            if (q.isEmpty() || fq in MUSIC || fq.split(' ').all { it in MUSIC || it in setOf("la", "el", "una", "un", "algo", "de") } ||
                Regex("""\b(audio|audios|nota|notas|mensaje|mensajes|video|videos|grabacion)\b""").containsMatchIn(fq)) null
            else "play song $q"
        },
        { t -> media(t) },
        // calls
        rule("""(?:llama(?:le|me)?|llamar|marca(?:le)?|marcar|telefonea|telefonear|hazle una llamada|haz una llamada|llamada)(?: a| al| a la| con| le a)? (.+)""") { t, m -> "call ${t.g(m, 1)}" },
        // settings pages and toggles
        rule("""(?:(?:$OPEN_VERBS|ve a) )?(?:los |las |el |la )?(?:ajustes|configuracion|opciones|preferencias)(?: de(?:l)?)?(?: la| el| los| las)? (.+)""") { t, _ ->
            pageIn(t.f)?.let { "$it settings" }
        },
        { t -> toggle(t) },
        // camera
        rule("""(?:(?:abre|abrir|lanza|inicia|iniciar|enciende) )?(?:la )?camara(?: app| aplicacion)?""") { _, _ -> "open camera" },
        // search
        rule("""(?:busca|buscar|googlea|googlear|investiga|averigua)(?: en google| en internet| en la web| en linea)?(?: sobre| acerca de| por)? (.+?)(?: en google| en internet)?""") { t, m ->
            t.g(m, 1).takeIf { it.isNotEmpty() }?.let { "search for $it" }
        },
        // tapping what is on the screen
        rule("""(?:toca|tocar|pulsa|pulsar|presiona|presionar|oprime|oprimir|selecciona|seleccionar|haz clic en|haz click en|da clic en|clic en|click en)(?: en)?(?: el| la| los| las)?(?: boton| icono| opcion| pestana)?(?: de| del)? (.+)""") { t, m ->
            t.g(m, 1).takeIf { it.isNotEmpty() }?.let { "tap $it" }
        },
        // opening an app, last, because it takes anything after "abre"
        rule("""(?:$OPEN_VERBS)(?: me)?(?: la| el| las| los)?(?: aplicacion| app)?(?: de)? (.+)""") { t, m ->
            t.g(m, 1).takeIf { it.isNotEmpty() }?.let { "open $it" }
        },
    )

    // ---- rules that look at several words ----

    private fun volume(t: Text): String? {
        if (t.words.size > 7) return null
        val f = t.f
        if (Regex("""(?:quita|quitar|quitale|desactiva|desactivar|activa|activar|pon|poner)(?: el| la)? (?:silencio|sonido|mute)""").matches(f)) {
            return if (f.contains("quita") || f.contains("activa") || (f.contains("sonido") && !f.contains("desactiva"))) "unmute" else "mute"
        }
        if (Regex("""desmutea|desmutear|desilencia|desilenciar""").containsMatchIn(f)) return "unmute"
        if (Regex("""(?:silencia|silenciar|silenciala|silencialo|mutea|mutear|silencio|modo silencio|pon en silencio|ponlo en silencio|ponme en silencio)(?: (?:el|la|mi|este) (?:telefono|celular|movil|cel|dispositivo|sonido))?""").matches(f)) return "mute"
        val mentions = t.has("volumen", "sonido", "audio")
        if (!mentions) {
            // "mas fuerte" / "mas bajo" on their own
            return when (f) {
                "mas fuerte", "mas alto", "mas volumen", "subelo", "subele" -> "louder"
                "mas bajo", "mas suave", "menos volumen", "bajalo", "bajale" -> "quieter"
                else -> null
            }
        }
        if (t.has("maximo", "maxima", "tope", "completo", "full")) return "volume 100"
        if (t.has("minimo", "minima")) return "volume 0"
        Regex("""\b(\d{1,3})\b""").find(f)?.groupValues?.get(1)?.let { n -> return "volume $n" }
        return when {
            t.hasAny(UP) && !t.hasAny(setOf("baja", "bajar", "bajo")) -> "volume up"
            t.hasAny(DOWN) -> "volume down"
            else -> null
        }
    }

    private fun flashlight(t: Text): String? {
        if (t.words.size > 6 || !t.has("linterna", "lampara", "flash", "antorcha")) return null
        val on = t.hasAny(ON)
        val off = t.hasAny(OFF)
        return when {
            on && !off -> "flashlight on"
            off && !on -> "flashlight off"
            !on && !off -> "flashlight"
            else -> null
        }
    }

    // Not "audio": "reproduce el audio de mamá" is a voice note, not the play button.
    private val MUSIC = setOf("musica", "cancion", "canciones", "tema", "temas", "pista", "rola", "rolas")
    private fun media(t: Text): String? {
        if (t.words.size > 6) return null
        val music = t.hasAny(MUSIC)
        val next = t.has("siguiente", "proxima", "proximo", "salta", "saltar", "adelanta", "adelantar", "otra")
        val prev = t.has("anterior", "previa", "previo")
        return when {
            next && (music || t.words.size <= 2) -> "next song"
            prev && (music || t.words.size <= 2) -> "previous song"
            t.has("pausa", "pausar", "deten", "detener", "detenga", "para", "parar") && (music || t.words.size == 1) -> "pause music"
            t.has("reproduce", "reproducir", "pon", "poner", "pone", "toca", "tocar", "reanuda", "reanudar", "continua", "continuar", "play") && music -> "play music"
            t.f == "reanuda" || t.f == "continua" -> "play music"
            else -> null
        }
    }

    private fun toggle(t: Text): String? {
        if (t.words.size > 6) return null
        val on = t.hasAny(ON) && !t.hasAny(OFF)
        val off = t.hasAny(OFF) && !t.hasAny(ON)
        if (!on && !off) return null
        val page = pageIn(t.f) ?: return null
        if (page !in TOGGLES) return null
        val name = if (page == "mobile data") "mobile data" else page
        return "turn ${if (on) "on" else "off"} $name"
    }

    private fun seconds(unit: String) = when {
        unit.startsWith("seg") -> "seconds"
        unit.startsWith("min") -> "minutes"
        else -> "hours"
    }

    private val REMIND = Regex(
        """(?:recuerdame|recordarme|recuerdeme|(?:pon|ponme|crea|creame|haz|hazme|agrega) un recordatorio(?: de| para| que)?)(?: que| de)? (.+?)""" +
            """(?: (en|dentro de|a las|a la|para las|para la) (.+))?""",
    )

    /** "recuérdame comprar leche [en 10 minutos | a las 5 de la tarde]" -> "remind me to … [in 10 minutes | at 5:00 pm]". */
    private fun remind(t: Text): String? {
        val m = REMIND.matchEntire(t.f) ?: return null
        val what = t.g(m, 1)
        if (what.isEmpty()) return null
        val prep = m.groupValues[2]
        val whenText = t.g(m, 3)
        if (prep.isEmpty()) return "remind me to $what"
        if (prep == "en" || prep == "dentro de") {
            val parts = Regex("""$NUM (segundos?|minutos?|horas?)""").findAll(fold(whenText).lowercase()).mapNotNull { p ->
                number(p.groupValues[1])?.let { "$it ${seconds(p.groupValues[2])}" }
            }.toList()
            val half = fold(whenText).contains("media hora")
            return when {
                parts.isNotEmpty() -> "remind me to $what in ${parts.joinToString(" ")}"
                half -> "remind me to $what in 30 minutes"
                else -> "remind me to $what $prep $whenText"
            }
        }
        val clock = alarm(Text("alarma $prep ${fold(whenText).lowercase()}", "alarma $prep $whenText"))?.removePrefix("set an alarm for ")
        return if (clock != null) "remind me to $what at $clock" else "remind me to $what $prep $whenText"
    }

    private fun timer(t: Text): String? {
        if (!t.has("temporizador", "cronometro", "timer") && !t.f.contains("cuenta regresiva") && !t.f.contains("cuenta atras")) return null
        val parts = Regex("""$NUM (segundos?|minutos?|horas?)""").findAll(t.f).mapNotNull { m ->
            number(m.groupValues[1])?.let { "$it ${seconds(m.groupValues[2])}" }
        }.toMutableList()
        if (parts.isEmpty()) {
            when {
                t.f.contains("media hora") -> parts += "30 minutes"
                t.f.contains("cuarto de hora") -> parts += "15 minutes"
            }
        }
        if (parts.isEmpty()) return null
        return "set a timer for ${parts.joinToString(" ")}"
    }

    private fun alarm(t: Text): String? {
        val wake = t.words.any { it.startsWith("despiert") } || t.f.contains("despiertame")
        if (!t.has("alarma", "alarmas") && !wake) return null
        // "alarma a las 7:30 de la tarde", "despiertame a las 6 y media", "alarma para las 8 menos cuarto"
        val m = Regex("""(?:a las|a la|para las|para la|las|la) (\d{1,2})(?::(\d{2}))?(?: (y media|y cuarto|en punto|menos cuarto))?(?: (?:de la |de |por la |en la )?(manana|tarde|noche|madrugada|mediodia))?""").find(t.f)
            ?: return null
        var hour = m.groupValues[1].toIntOrNull() ?: return null
        var minute = m.groupValues[2].toIntOrNull() ?: 0
        when (m.groupValues[3]) {
            "y media" -> minute = 30
            "y cuarto" -> minute = 15
            "menos cuarto" -> { minute = 45; hour = if (hour == 1) 12 else hour - 1 }
        }
        if (hour > 23 || minute > 59) return null
        val period = when (m.groupValues[4]) {
            "manana", "madrugada" -> "am"
            "tarde" -> "pm"
            "noche" -> if (hour == 12) "am" else "pm"
            "mediodia" -> "pm"
            else -> ""
        }
        val clock = "$hour:${minute.toString().padStart(2, '0')}"
        return "set an alarm for $clock${if (period.isEmpty()) "" else " $period"}"
    }
}
