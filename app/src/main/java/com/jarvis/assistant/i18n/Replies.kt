package com.jarvis.assistant.i18n

/**
 * Turns the fixed English sentences Jarvis says and shows ("Opened YouTube.", "Volume increased.") into Spanish.
 *
 * The app's instant commands build these sentences in English, and some of the code that runs them reads them back
 * ("did the message start with Tapped?"). So the sentences stay in English where they are made and are translated in
 * one place, just before they are spoken or shown. A sentence that is not in the table, such as an answer written by
 * an AI model in the user's own language, is returned as it is. Pure logic, no Android classes.
 */
object Replies {
    /** [text] in [lang] ("es"), or unchanged for any other language or an unknown sentence. */
    fun translate(text: String, lang: String): String {
        if (lang != "es") return text
        val t = text.trim()
        if (t.isEmpty()) return text
        whole(t)?.let { return it }
        // Several sentences said together ("Good evening, sir. It's 17:50."): translate each, if any of them can be.
        val parts = t.split(SENTENCE_BREAK)
        if (parts.size > 1) {
            val translated = parts.map { whole(it) }
            if (translated.any { it != null }) return parts.indices.joinToString(" ") { translated[it] ?: parts[it] }
        }
        return text
    }

    private val SENTENCE_BREAK = Regex("(?<=[.!?])\\s+")

    /** [t] as one known sentence, or null. */
    private fun whole(t: String): String? {
        EXACT[t]?.let { return it }
        for ((regex, make) in RULES) {
            val m = regex.matchEntire(t) ?: continue
            return make(m)
        }
        return null
    }

    /** True if [text] has a Spanish version here. */
    fun canTranslate(text: String) = translate(text, "es") != text

    private val UNITS = mapOf(
        "second" to "segundo", "seconds" to "segundos", "minute" to "minuto", "minutes" to "minutos",
        "hour" to "hora", "hours" to "horas",
    )

    private val DIRECTIONS = mapOf("up" to "arriba", "down" to "abajo", "left" to "a la izquierda", "right" to "a la derecha")

    /** "5 minutes" or "1 hour 30 minutes" with the units in Spanish. */
    private fun duration(text: String) = Regex("""[a-z]+""").replace(text) { UNITS[it.value] ?: it.value }

    private val PAGES = mapOf(
        "wifi" to "Wi-Fi", "bluetooth" to "Bluetooth", "battery" to "batería", "display" to "pantalla", "sound" to "sonido",
        "location" to "ubicación", "airplane" to "modo avión", "hotspot" to "punto de acceso", "data" to "datos móviles",
        "apps" to "aplicaciones", "storage" to "almacenamiento", "accessibility" to "accesibilidad",
        "developer" to "opciones de desarrollador", "date" to "fecha y hora", "language" to "idioma",
        "notification" to "notificaciones", "do not disturb" to "No molestar",
    )

    /** A settings page name ("Display", "Do not disturb") in Spanish. */
    private fun page(name: String) = PAGES[name.lowercase()] ?: name

    /** A list of names joined with " or " in English. */
    private fun orList(text: String) = text.replace(" or ", " o ")

    private fun plural(n: Int, one: String, many: String) = if (n == 1) one else many

    private val EXACT: Map<String, String> = mapOf(
        // greetings and short acknowledgements
        "Yes?" to "¿Sí?",
        "On it." to "En eso.",
        "One moment." to "Un momento.",
        "Let me check." to "Déjame ver.",
        "Working on it." to "Trabajando en ello.",
        "Give me a second." to "Dame un segundo.",
        "Hello sir, good morning. What's the task for today?" to "Hola, señor, buenos días. ¿Cuál es la tarea de hoy?",
        "Hello sir, good afternoon. What's the task for today?" to "Hola, señor, buenas tardes. ¿Cuál es la tarea de hoy?",
        "Hello sir, good evening. What's the task for today?" to "Hola, señor, buenas noches. ¿Cuál es la tarea de hoy?",
        "Good morning, sir." to "Buenos días, señor.",
        "Good afternoon, sir." to "Buenas tardes, señor.",
        "Good evening, sir." to "Buenas noches, señor.",
        "Okay." to "De acuerdo.",
        "Okay" to "De acuerdo",
        "Done." to "Listo.",
        "Sorry, I didn't catch that." to "Perdona, no te entendí.",
        "Didn't catch that" to "No te entendí",
        "Please unlock your phone and I'll get started." to "Desbloquea tu teléfono y empiezo.",
        "Please unlock your phone to continue." to "Desbloquea tu teléfono para continuar.",
        "Unlock to view Jarvis" to "Desbloquea para ver a Jarvis",
        "Please review and complete that action on your phone." to "Revisa y completa esa acción en tu teléfono.",
        // navigation and the screen
        "Going back." to "Volviendo.",
        "Home." to "Inicio.",
        "Recent apps." to "Apps recientes.",
        "Notifications." to "Notificaciones.",
        "Quick settings." to "Ajustes rápidos.",
        "I couldn't do that." to "No pude hacerlo.",
        "Taking a screenshot." to "Tomando una captura de pantalla.",
        "I couldn't take a screenshot." to "No pude tomar la captura de pantalla.",
        "Locking the screen." to "Bloqueando la pantalla.",
        "I couldn't lock the screen." to "No pude bloquear la pantalla.",
        "I couldn't scroll." to "No pude desplazarme.",
        "Opening the camera." to "Abriendo la cámara.",
        "I couldn't open the camera." to "No pude abrir la cámara.",
        "Typed it." to "Escrito.",
        "No text field is focused." to "No hay ningún campo de texto seleccionado.",
        "Task stopped." to "Tarea detenida.",
        "Android didn't allow that." to "Android no lo permitió.",
        "Sorry, that didn't work." to "Perdona, eso no funcionó.",
        "Please turn on phone control in the Jarvis app first." to "Primero activa el control del teléfono en la app de Jarvis.",
        "I can't control the phone yet. Please turn on phone control in the Jarvis app." to
            "Todavía no puedo controlar el teléfono. Activa el control del teléfono en la app de Jarvis.",
        // volume, flashlight and music
        "Muted." to "Silenciado.",
        "Unmuted." to "Sonido activado.",
        "Volume increased." to "Volumen subido.",
        "Volume decreased." to "Volumen bajado.",
        "Volume set to maximum." to "Volumen al máximo.",
        "Flashlight on." to "Linterna encendida.",
        "Flashlight off." to "Linterna apagada.",
        "Flashlight turned on." to "Linterna encendida.",
        "Flashlight turned off." to "Linterna apagada.",
        "This phone has no flashlight I can use." to "Este teléfono no tiene una linterna que pueda usar.",
        "Paused." to "En pausa.",
        "Playing." to "Reproduciendo.",
        "Playing music." to "Reproduciendo música.",
        "Paused music." to "Música en pausa.",
        "Next track." to "Siguiente canción.",
        "Previous track." to "Canción anterior.",
        "Nothing is playing right now." to "No se está reproduciendo nada ahora mismo.",
        "I sent pause, but music is still playing." to "Envié la pausa, pero la música sigue sonando.",
        "I sent play, but nothing started. Open your music app first." to "Envié reproducir, pero no empezó nada. Abre primero tu app de música.",
        // apps, search, settings, clock
        "Okay, I won't open it." to "De acuerdo, no la abro.",
        "I couldn't open settings." to "No pude abrir los ajustes.",
        "I couldn't start the search." to "No pude iniciar la búsqueda.",
        "YouTube search requires an online mode." to "La búsqueda en YouTube necesita un modo con internet.",
        "Web search requires an online mode." to "La búsqueda web necesita un modo con internet.",
        "I couldn't open YouTube." to "No pude abrir YouTube.",
        "I couldn't open YouTube's search." to "No pude abrir la búsqueda de YouTube.",
        "I found a video but couldn't tap it." to "Encontré un video, pero no pude tocarlo.",
        "I couldn't find a clock app to set the alarm." to "No encontré una app de reloj para poner la alarma.",
        "I couldn't find a clock app to start the timer." to "No encontré una app de reloj para iniciar el temporizador.",
        // calls
        "The dialer is open with that number. Tap call to place it." to "El marcador está abierto con ese número. Toca llamar para hacer la llamada.",
        "I couldn't open the dialer." to "No pude abrir el marcador.",
        "Okay, I won't call." to "De acuerdo, no llamo.",
        "I'm not sure which one you meant, so I haven't called anyone." to "No estoy seguro de cuál querías, así que no he llamado a nadie.",
        // modes, language, on-device model
        "Automatic mode. I'll pick the local or cloud model for each request." to "Modo automático. Elegiré el modelo local o el de la nube para cada petición.",
        "Online mode. I'll prefer your cloud models." to "Modo en línea. Preferiré tus modelos en la nube.",
        "Offline mode. Only the local model will answer." to "Modo sin conexión. Solo responderá el modelo local.",
        "Okay. English with offline recognition." to "De acuerdo. Inglés con reconocimiento sin conexión.",
        "Okay. I'll listen for Hindi and Hinglish with Google speech recognition, and answer in English." to
            "De acuerdo. Escucharé hindi e hinglish con el reconocimiento de voz de Google y responderé en inglés.",
        "Okay. I'll listen for Spanish and answer in Spanish." to "De acuerdo. Escucharé en español y responderé en español.",
        "This build doesn't include the on-device model runtime." to "Esta versión no incluye el motor del modelo integrado.",
        "The on-device model is already installed." to "El modelo integrado ya está instalado.",
        "The on-device model is running." to "El modelo integrado está en ejecución.",
        "The on-device model is starting." to "El modelo integrado se está iniciando.",
        "The on-device model isn't downloaded yet. Say download the offline model." to "El modelo integrado aún no está descargado. Di descarga el modelo sin conexión.",
        "The on-device model is installed and will start when needed." to "El modelo integrado está instalado y se iniciará cuando haga falta.",
        "Starting the download of the on-device model, about 1 gigabyte. I'll tell you when it's ready." to
            "Empiezo a descargar el modelo integrado, cerca de 1 gigabyte. Te aviso cuando esté listo.",
        // memory
        "Okay, I'll keep that in mind." to "De acuerdo, lo tendré en cuenta.",
        "Okay, I'll remember that." to "De acuerdo, lo recordaré.",
        "I couldn't save that." to "No pude guardarlo.",
        "I don't have anything saved about that." to "No tengo nada guardado sobre eso.",
        "I haven't saved anything yet." to "Todavía no he guardado nada.",
        "My memory isn't available right now." to "Mi memoria no está disponible ahora mismo.",
        "Got it, I'll remember that." to "Entendido, lo recordaré.",
        // the assistant and the service
        "Ready" to "Listo",
        "Cancelled" to "Cancelado",
        "Cancelled." to "Cancelado.",
        "Listening." to "Escuchando.",
        "Nothing to cancel" to "Nada que cancelar",
        "There's nothing running." to "No hay nada en ejecución.",
        "Okay, I stopped." to "De acuerdo, me detuve.",
        "I'm still finishing the previous task. Please try again in a moment." to "Todavía estoy terminando la tarea anterior. Inténtalo de nuevo en un momento.",
        "Something went wrong." to "Algo salió mal.",
        "Offline mode is active." to "El modo sin conexión está activo.",
        "I ran out of steps before finishing. The task may be partly done." to "Me quedé sin pasos antes de terminar. Puede que la tarea esté a medias.",
        "Android is blocking the microphone. Open Jarvis once, then try again." to "Android está bloqueando el micrófono. Abre Jarvis una vez y vuelve a intentarlo.",
        "Microphone busy. Reconnecting." to "Micrófono ocupado. Reconectando.",
        "Microphone busy. Reconnecting…" to "Micrófono ocupado. Reconectando…",
        "Ready. Tap the mic to talk." to "Listo. Toca el micrófono para hablar.",
        "Unlock Jarvis and type your command, or install offline English recognition." to
            "Desbloquea Jarvis y escribe tu orden, o instala el reconocimiento sin conexión.",
        // what the accessibility service reports
        "Tapped text field." to "Toqué el campo de texto.",
        "Tapped control." to "Toqué el control.",
        "Tapped video." to "Toqué el video.",
        "Tapped by you." to "Lo tocaste tú.",
        "Could not focus field." to "No pude seleccionar el campo.",
        "Tap failed." to "No se pudo tocar.",
        "Typed text." to "Texto escrito.",
        "Scroll unavailable." to "No se puede desplazar.",
        "Choose the control on your phone." to "Elige el control en tu teléfono.",
        // hands-free confirmation
        "Tapped after your spoken yes." to "Lo toqué después de tu sí.",
        "You didn't confirm, so I didn't tap it." to "No lo confirmaste, así que no lo toqué.",
        "Okay, I didn't do it." to "De acuerdo, no lo hice.",
        "Shall I send it in this app?" to "¿Lo envío en esta app?",
        // alarms, recorder, music, maps, reminders
        "Opening your alarms." to "Abriendo tus alarmas.",
        "I couldn't find a clock app." to "No encontré una app de reloj.",
        "Opening the recorder." to "Abriendo la grabadora.",
        "I couldn't find a voice recorder app." to "No encontré una app de grabadora de voz.",
        "Spotify isn't installed on this phone." to "Spotify no está instalado en este teléfono.",
        "I couldn't find a music app to play that." to "No encontré una app de música para reproducir eso.",
        "I couldn't open a maps app." to "No pude abrir una app de mapas.",
        "I couldn't open Waze." to "No pude abrir Waze.",
        "Starting directions to home." to "Abriendo la ruta a casa.",
        "Starting directions to work." to "Abriendo la ruta al trabajo.",
        "I couldn't open a calendar app." to "No pude abrir una app de calendario.",
        // teaching app names
        "Okay, I didn't save it." to "De acuerdo, no lo guardé.",
        "I can only save app names when I can ask you to confirm." to "Solo puedo guardar nombres de apps cuando puedo pedirte que lo confirmes.",
        // downloads
        "The download is damaged or was changed (checksum mismatch); it was not installed." to
            "La descarga está dañada o fue modificada (no coincide la suma de verificación); no se instaló.",
        "The download has the wrong size; it was not installed." to "La descarga no tiene el tamaño esperado; no se instaló.",
        "The download is larger than expected; it was not installed." to "La descarga es más grande de lo esperado; no se instaló.",
        // what the phone agent is doing, shown while it works
        "Typing…" to "Escribiendo…",
        "Asking you a question…" to "Haciéndote una pregunta…",
        "Looking at the screen…" to "Mirando la pantalla…",
        "Tap…" to "Tocando…",
        "Scroll…" to "Desplazando…",
        "Press key…" to "Pulsando una tecla…",
        "Wait…" to "Esperando…",
    )

    private val RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        // the service
        r("""Say "(.+)"""") { "Di \"${it[1]}\"" },
        r("""On-device model ready\. Say "(.+)"""") { "Modelo integrado listo. Di \"${it[1]}\"" },
        r("""Ready\. Download the wake word in Settings to use "(.+)"\.""") { "Listo. Descarga la palabra de activación en Ajustes para usar \"${it[1]}\"." },
        r("""Working on: (.+)""") { "Trabajando en: ${it[1]}" },
        r("""Thinking with (.+)\.""") { "Pensando con ${it[1]}." },
        r("""Asking: (.+)""") { "Preguntando: ${it[1]}" },
        r("""Something went wrong: (.+)""") { "Algo salió mal: ${it[1]}" },
        r("""I couldn't reach any of your AI models\. (.+)""") { "No pude conectar con ninguno de tus modelos de IA. ${it[1]}" },
        r("""Downloading the on-device model\.?…? ?(.*)""") { "Descargando el modelo integrado. ${it[1]}".trim() },
        // apps
        r("""Opening (.+)…""") { "Abriendo ${it[1]}…" },
        r("""Shall I send this in (.+?): (.+)\?""") { "¿Envío esto en ${it[1]}: ${it[2]}?" },
        r("""Shall I send it in (.+)\?""") { "¿Lo envío en ${it[1]}?" },
        r("""Shall I call now in (.+)\?""") { "¿Llamo ahora en ${it[1]}?" },
        r("""Opened (.+?)(?: \(.+\))?\.""") { "Abrí ${it[1]}." },
        r("""I couldn't open (.+)\.""") { "No pude abrir ${it[1]}." },
        r("""I tried to open (.+)\. Turn on phone control in Jarvis so I can open apps reliably\.""") {
            "Intenté abrir ${it[1]}. Activa el control del teléfono en Jarvis para que pueda abrir apps de forma fiable."
        },
        r("""I asked Android to open (.+), but I couldn't confirm it came to the front\.""") {
            "Le pedí a Android que abriera ${it[1]}, pero no pude confirmar que pasara al frente."
        },
        r("""Did you mean (.+)\?""") { "¿Querías decir ${it[1]}?" },
        r("""Which one: (.+)\? Please say the full name\.""") { "¿Cuál: ${orList(it[1])}? Di el nombre completo." },
        r("""Which one: (.+)\?""") { "¿Cuál: ${orList(it[1])}?" },
        r("""No installed app matches '(.+)'\..*""") { "Ninguna app instalada coincide con \"${it[1]}\"." },
        r("""'(.+)' has no launch screen\.""") { "${it[1]} no tiene pantalla de inicio." },
        // screen
        r("""Scrolled (up|down|left|right)\.""") { "Desplazado ${DIRECTIONS.getValue(it[1])}." },
        r("""Pressed (.+)\.""") { "Pulsé ${it[1]}." },
        r("""Could not press (.+)\.""") { "No pude pulsar ${it[1]}." },
        // search and YouTube
        r("""Searching (YouTube|Google) for (.+)\.""") { "Buscando ${it[2]} en ${it[1]}." },
        r("""Playing (.+) on Spotify\.""") { "Reproduciendo ${it[1]} en Spotify." },
        r("""Playing (.+)\.""") { "Reproduciendo ${it[1]}." },
        r("""Starting directions to (.+?) in (Waze|Google Maps)(, avoiding tolls)?\.""") {
            val place = when (it[1]) { "home" -> "a casa"; "work" -> "al trabajo"; else -> "a ${it[1]}" }
            "Abriendo la ruta $place en ${it[2]}${if (it[3].isNotEmpty()) ", sin peajes" else ""}."
        },
        r("""Starting directions to (.+)\.""") { "Abriendo la ruta a ${it[1]}." },
        r("""I'll remind you to (.+) in (\d+) minutes\.""") { "Te lo recordaré en ${it[2]} minutos: ${it[1]}." },
        r("""I'll remind you to (.+) at (\d{1,2}:\d{2})\.""") { "Te lo recordaré a las ${it[2]}: ${it[1]}." },
        r("""I opened a calendar reminder for (.+)\. Choose the time and save it\.""") { "Abrí un recordatorio en el calendario: ${it[1]}. Elige la hora y guárdalo." },
        r("""(.+) isn't installed on this phone\.""") { "${it[1]} no está instalado en este teléfono." },
        r("""I opened (.+), but I can't confirm that it's playing\. It may be loading or showing an ad\.""") {
            "Abrí ${it[1]}, pero no puedo confirmar que se esté reproduciendo. Puede estar cargando o mostrando un anuncio."
        },
        r("""YouTube isn't installed, so I searched for (.+) in the browser\. I can't start playback there\.""") {
            "YouTube no está instalado, así que busqué ${it[1]} en el navegador. No puedo iniciar la reproducción desde ahí."
        },
        r("""I asked YouTube to search for (.+), but I couldn't confirm that it opened\.""") {
            "Le pedí a YouTube que buscara ${it[1]}, pero no pude confirmar que se abriera."
        },
        r("""YouTube is showing results for (.+), but I couldn't pick a video myself\. It's on the screen\.""") {
            "YouTube muestra resultados de ${it[1]}, pero no pude elegir un video yo mismo. Están en la pantalla."
        },
        // settings, alarms, timers
        r("""Opening (.+) settings\.""") { "Abriendo los ajustes de ${page(it[1])}." },
        r("""Android doesn't let apps switch (.+) directly, so I opened its settings\.""") {
            "Android no deja que las apps cambien ${page(it[1])} directamente, así que abrí sus ajustes."
        },
        r("""I've asked your clock app to set an alarm for (.+)\.""") { "Le pedí a tu app de reloj que ponga una alarma para las ${it[1]}." },
        r("""I've asked your clock app to start a (.+) timer\.""") { "Le pedí a tu app de reloj que inicie un temporizador de ${duration(it[1])}." },
        // time, date, battery, volume
        r("""It's already downloading(?:, (\d+) percent done)?\.""") { "Ya se está descargando${if (it[1].isNotEmpty()) ", ${it[1]} por ciento" else ""}." },
        r("""It's (\d{1,2}):(\d{2})\.""") { "${if (it[1].toInt() == 1) "Es la" else "Son las"} ${it[1]}:${it[2]}." },
        r("""It's (.+)\.""") { "Son las ${it[1]}." },
        r("""Today is (.+)\.""") { "Hoy es ${it[1]}." },
        r("""Battery is at (\d+) percent( and charging)?\.""") { "La batería está al ${it[1]} por ciento${if (it[2].isNotEmpty()) " y cargando" else ""}." },
        r("""Volume is (\d+) percent\.""") { "El volumen está al ${it[1]} por ciento." },
        // calls
        r("""Calling (.+)\.""") { "Llamando a ${it[1]}." },
        r("""Call (.+) at (.+)\?""") { "¿Llamar a ${it[1]} al ${it[2]}?" },
        r("""I couldn't find anyone called (.+) in your contacts\.""") { "No encontré a nadie llamado ${it[1]} en tus contactos." },
        r("""I need permission to read your contacts before I can call (.+)\. I've opened the permission screen\.""") {
            "Necesito permiso para leer tus contactos antes de llamar a ${it[1]}. Abrí la pantalla de permisos."
        },
        r("""I opened the dialer with (.+)'s number\. Tap call to place it\.""") { "Abrí el marcador con el número de ${it[1]}. Toca llamar para hacer la llamada." },
        r("""I'm not allowed to place calls yet, so I opened the dialer with (.+)'s number\. Tap call\.""") {
            "Todavía no tengo permiso para llamar, así que abrí el marcador con el número de ${it[1]}. Toca llamar."
        },
        r("""I couldn't start the call to (.+)\.""") { "No pude iniciar la llamada a ${it[1]}." },
        r("""I've asked Android to call (.+)\. I can't confirm that it connected\.""") { "Le pedí a Android que llamara a ${it[1]}. No puedo confirmar que se conectara." },
        r("""I asked Android to call (.+), but the call didn't start\.""") { "Le pedí a Android que llamara a ${it[1]}, pero la llamada no empezó." },
        // memory
        r("""Got it\. When I hear "(.+)", I'll understand "(.+)"\.""") { "Entendido. Cuando oiga \"${it[1]}\", entenderé \"${it[2]}\"." },
        r("""Got it\. When you say '(.+)', I will open '(.+)'\.""") { "Entendido. Cuando digas \"${it[1]}\", abriré \"${it[2]}\"." },
        r("""Got it\. When you say "(.+)", I'll open (.+)\.""") { "Entendido. Cuando digas \"${it[1]}\", abriré ${it[2]}." },
        r("""Save "(.+)" to open (.+)\?""") { "¿Guardo que \"${it[1]}\" abra ${it[2]}?" },
        r(""""(.+)" is already the name of (.+), so I didn't change it\.""") { "\"${it[1]}\" ya es el nombre de ${it[2]}, así que no lo cambié." },
        r("""(.+) matches (.+)\. Please say the full app name\.""") { "${it[1]} coincide con ${it[2].replace(" and ", " y ")}. Di el nombre completo de la app." },
        r("""Okay, I forgot (\d+) (?:thing|things)\.""") {
            val n = it[1].toInt()
            "De acuerdo, olvidé $n ${plural(n, "cosa", "cosas")}."
        },
        r("""I remember (\d+) (?:thing|things)\. The latest: (.+)\. Open Memories in Jarvis to see or change them\.""") {
            val n = it[1].toInt()
            "Recuerdo $n ${plural(n, "cosa", "cosas")}. Lo último: ${it[2]}. Abre Recuerdos en Jarvis para verlos o cambiarlos."
        },
        r("""I couldn't find an app called (.+), so I didn't save that\.""") { "No encontré ninguna app llamada ${it[1]}, así que no lo guardé." },
        r("""I already understand "(.+)" as (.+)\.""") { "Ya entiendo \"${it[1]}\" como ${it[2]}." },
        // on-device model
        r("""The on-device model is downloading(?:, (\d+) percent)?\.""") {
            "El modelo integrado se está descargando${if (it[1].isNotEmpty()) ", ${it[1]} por ciento" else ""}."
        },
        r("""The on-device model has a problem\. (.+)""") { "El modelo integrado tiene un problema. ${it[1]}" },
    )

    private fun r(pattern: String, make: (Groups) -> String): Pair<Regex, (MatchResult) -> String> =
        Regex(pattern, RegexOption.DOT_MATCHES_ALL) to { m -> make(Groups(m)) }

    /** The captured groups of a match; an unmatched optional group reads as "". */
    private class Groups(private val m: MatchResult) {
        operator fun get(i: Int): String = m.groupValues.getOrElse(i) { "" }
    }
}
