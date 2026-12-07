package com.jarvis.assistant.router

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.accessibility.JarvisAccessibilityService
import com.jarvis.assistant.agent.SensitiveActions
import com.jarvis.assistant.ai.AiMode
import com.jarvis.assistant.apps.AppAction
import com.jarvis.assistant.apps.ScreenItem
import com.jarvis.assistant.apps.YouTubeAction
import com.jarvis.assistant.contacts.ContactEntry
import com.jarvis.assistant.contacts.ContactMatcher
import com.jarvis.assistant.contacts.ContactResolver
import com.jarvis.assistant.contacts.PermissionActivity
import com.jarvis.assistant.contacts.PhoneNumber
import com.jarvis.assistant.memory.MemoryStore
import com.jarvis.assistant.memory.SensitiveFilter
import com.jarvis.assistant.runtime.EmbeddedRuntime
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import android.provider.Settings as AndroidSettings

/**
 * Runs [FastCommand]s with direct Android APIs: intents, AudioManager, the camera flash, media keys and the
 * accessibility service. No language model is involved. Each action reports what actually happened, and checks the
 * result where Android lets it (app in front, volume level, torch state, music playing) before saying it worked.
 *
 * Call [execute] from a worker thread: some actions wait briefly to verify the outcome.
 */
class FastActionExecutor(
    context: Context,
    private val settings: Settings,
    private val memory: () -> MemoryStore?,
) {
    /**
     * [handled] false means "not something I can do directly": the caller should hand the request to the model.
     * [app] and [how] tell which app was opened and how it was matched.
     */
    data class Result(
        val handled: Boolean,
        val success: Boolean,
        val message: String,
        val app: AppEntry? = null,
        val how: String = "",
        /** True when the action cannot be taken back (a call was placed). */
        val irreversible: Boolean = false,
    )

    private val app = context.applicationContext
    private val a11y get() = JarvisAccessibilityService.instance

    @Volatile private var appCache: Pair<Long, List<AppEntry>>? = null

    @Volatile private var torchOn = false
    @Volatile private var torchWatching = false
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
        }
    }

    private val resolver by lazy { ContactResolver(app) }

    /**
     * [asker] speaks a question and returns what the user answers (null if nothing). It is used for "which one?" and
     * "call her?" questions. Without it, actions that need an answer do nothing risky.
     */
    fun execute(cmd: FastCommand, asker: ((String) -> String?)? = null): Result = execute(cmd, {}, { true }, asker)

    fun execute(cmd: FastCommand, recordStep: (String) -> Unit, canAct: () -> Boolean = { true }, asker: ((String) -> String?)?): Result = try {
        if (!canAct()) Result(true, false, "Task stopped.") else run(cmd, recordStep, canAct, asker)
    } catch (e: SecurityException) {
        Log.w(TAG, "${cmd.javaClass.simpleName} not permitted", e)
        Result(true, false, "Android didn't allow that.")
    } catch (e: Exception) {
        Log.w(TAG, "${cmd.javaClass.simpleName} failed", e)
        Result(true, false, "Sorry, that didn't work.")
    }

    private fun run(cmd: FastCommand, recordStep: (String) -> Unit, canAct: () -> Boolean, asker: ((String) -> String?)?): Result = when (cmd) {
        is FastCommand.OpenApp -> openApp(cmd.query, canAct, asker)
        is FastCommand.OpenInstalledApp -> {
            val entry = installedApps().firstOrNull { it.packageName == cmd.packageName }
            if (entry == null) Result(true, false, app.getString(R.string.routine_app_missing))
            else launchApp(entry, "package", canAct, requireForeground = true)
        }
        is FastCommand.Press -> press(cmd.key)
        is FastCommand.Scroll -> withPhoneControl { svc ->
            val msg = svc.scroll(null, cmd.direction)
            Result(true, !msg.contains("failed"), if (msg.contains("failed")) "I couldn't scroll." else "Scrolled ${cmd.direction}.")
        }
        is FastCommand.Volume -> volume(cmd)
        is FastCommand.Flashlight -> flashlight(cmd)
        is FastCommand.Media -> media(cmd.action)
        is FastCommand.WebSearch -> webSearch(cmd)
        is FastCommand.Guide -> {
            if (cmd.topic == null) Result(true, true, app.getString(R.string.guide_topics))
            else withPhoneControl { svc ->
                val target = if (cmd.topic != GuideTopic.NOTIFICATIONS) null else {
                    val apps = installedApps()
                    if (cmd.appName == "this app") {
                        val foreground = svc.rootInActiveWindow?.packageName?.toString()
                        val home = app.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                            PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                        apps.singleOrNull { it.packageName == foreground && it.packageName != home }
                    }
                    else apps.singleOrNull { Lexicon.normalize(it.label) == cmd.appName }
                }
                if (cmd.topic == GuideTopic.NOTIFICATIONS && target == null) Result(true, false, app.getString(R.string.guide_name_app))
                else {
                    val outcome = com.jarvis.assistant.accessibility.SettingsGuide(svc).run(cmd.topic, target?.packageName, canAct)
                    Result(true, outcome == R.string.guide_changed, app.getString(outcome))
                }
            }
        }
        is FastCommand.OpenSettings -> openSettings(cmd)
        FastCommand.OpenCamera -> {
            val ok = startIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            Result(true, ok, if (ok) "Opening the camera." else "I couldn't open the camera.")
        }
        is FastCommand.SetAlarm -> setAlarm(cmd)
        is FastCommand.SetTimer -> setTimer(cmd)
        is FastCommand.Dial -> {
            val ok = startIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(cmd.number))))
            Result(true, ok, if (ok) "The dialer is open with that number. Tap call to place it." else "I couldn't open the dialer.")
        }
        is FastCommand.CallContact -> callContact(cmd.name, canAct, asker)
        is FastCommand.PlayYouTube -> if (settings.aiMode == AiMode.OFFLINE) Result(true, false, "YouTube search requires an online mode.") else playYouTube(cmd.query, recordStep, canAct)
        is FastCommand.TapText -> withPhoneControl { svc ->
            val confirm = asker?.let { ask -> { question: String -> SensitiveActions.isYes(ask(question)) } }
            val msg = svc.tapByText(cmd.text, canAct, confirm)
            Result(true, msg.startsWith("Tapped"), msg, irreversible = msg == "Tapped by you." || msg == "Tapped after your spoken yes.")
        }
        is FastCommand.TypeText -> withPhoneControl { svc ->
            val msg = try { svc.typeText(null, cmd.text, false) } catch (e: IllegalStateException) { e.message ?: "No text field is focused." }
            Result(true, msg.startsWith("Typed"), if (msg.startsWith("Typed")) "Typed it." else msg)
        }
        FastCommand.Screenshot -> withPhoneControl { svc ->
            val msg = svc.pressKey("screenshot")
            Result(true, msg.startsWith("Pressed"), if (msg.startsWith("Pressed")) "Taking a screenshot." else "I couldn't take a screenshot.")
        }
        FastCommand.LockScreen -> withPhoneControl { svc ->
            val msg = svc.pressKey("lock")
            Result(true, msg.startsWith("Pressed"), if (msg.startsWith("Pressed")) "Locking the screen." else "I couldn't lock the screen.")
        }
        is FastCommand.Ask -> ask(cmd.kind)
        is FastCommand.SetMode -> setMode(cmd.mode)
        is FastCommand.SetLanguage -> setLanguage(cmd.lang)
        is FastCommand.RuntimeControl -> runtimeControl(cmd.action)
        is FastCommand.PlayMusic -> playMusic(cmd)
        is FastCommand.Navigate -> navigate(cmd)
        is FastCommand.Remind -> remind(cmd)
        FastCommand.ShowAlarms -> {
            val ok = startIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            Result(true, ok, if (ok) "Opening your alarms." else "I couldn't find a clock app.")
        }
        FastCommand.RecordAudio -> recordAudio(canAct)
    }

    // ---- Music, maps, reminders, recorder ----

    private fun playMusic(cmd: FastCommand.PlayMusic): Result {
        val spotify = "com.spotify.music"
        val hasSpotify = installedApps().any { it.packageName == spotify }
        if (cmd.app == "spotify" && !hasSpotify) return Result(true, false, "Spotify isn't installed on this phone.")
        // Music apps that support voice search (Spotify, YouTube Music…) start playing what matches.
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(SearchManager.QUERY, cmd.query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        if (cmd.app == "spotify" || (cmd.app == null && hasSpotify)) intent.setPackage(spotify)
        val ok = startIntent(intent)
        val where = if (intent.`package` == spotify) " on Spotify" else ""
        return Result(true, ok, if (ok) "Playing ${cmd.query}$where." else "I couldn't find a music app to play that.")
    }

    private fun navigate(cmd: FastCommand.Navigate): Result {
        val installed = installedApps().map { it.packageName }.toSet()
        val app = Navigation.choose(cmd.app, settings.navigationApp, Navigation.WAZE in installed, Navigation.MAPS in installed)
            ?: return Result(true, false, "${if (cmd.app == "waze") "Waze" else "Google Maps"} isn't installed on this phone.")
        val tolls = if (cmd.avoidTolls) ", avoiding tolls" else ""
        if (app == "waze") {
            val ok = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(Navigation.wazeUrl(cmd.destination, cmd.avoidTolls))).setPackage(Navigation.WAZE))
            return Result(true, ok, if (ok) "Starting directions to ${cmd.destination} in Waze$tolls." else "I couldn't open Waze.")
        }
        val ok = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(Navigation.mapsUrl(cmd.destination, cmd.avoidTolls))).setPackage(Navigation.MAPS))
        if (ok) return Result(true, true, "Starting directions to ${cmd.destination} in Google Maps$tolls.")
        // No Google Maps: any maps app, without the toll choice.
        val any = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(cmd.destination)}")))
        return Result(true, any, if (any) "Starting directions to ${cmd.destination}." else "I couldn't open a maps app.")
    }

    private fun remind(cmd: FastCommand.Remind): Result {
        val label = cmd.text.take(60)
        return when {
            cmd.seconds != null -> {
                val ok = startIntent(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                Result(true, ok, if (ok) "I'll remind you to $label in ${cmd.seconds / 60} minutes." else "I couldn't find a clock app to start the timer.")
            }
            cmd.hour != null -> {
                val minute = cmd.minute ?: 0
                val ok = startIntent(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute).putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                val clock = "%d:%02d".format(Locale.ROOT, cmd.hour, minute)
                Result(true, ok, if (ok) "I'll remind you to $label at $clock." else "I couldn't find a clock app to set the alarm.")
            }
            else -> {
                // No time given: a calendar draft with the text, for the person to pick the time and save.
                val ok = startIntent(Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
                    .putExtra(android.provider.CalendarContract.Events.TITLE, label))
                Result(true, ok, if (ok) "I opened a calendar reminder for $label. Choose the time and save it." else "I couldn't open a calendar app.")
            }
        }
    }

    private fun recordAudio(canAct: () -> Boolean): Result {
        val recorders = listOf("com.sec.android.app.voicenote", "com.google.android.apps.recorder", "com.android.soundrecorder")
        installedApps().firstOrNull { it.packageName in recorders }?.let { return launchApp(it, "builtin", canAct) }
        val ok = startIntent(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))
        return Result(true, ok, if (ok) "Opening the recorder." else "I couldn't find a voice recorder app.")
    }

    // ---- Apps ----

    /** Launchable apps, cached for a short time so repeated commands are instant. */
    fun installedApps(): List<AppEntry> {
        val now = SystemClock.elapsedRealtime()
        appCache?.let { if (now - it.first < APP_CACHE_MS) return it.second }
        val pm = app.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val main = pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.packageName }
        val list = main + otherProfileApps(main)
        appCache = now to list
        return list
    }

    /**
     * Apps of the phone's other profiles (work profile, Samsung Secure Folder or Dual Messenger), which the home screen
     * shows but [PackageManager] does not list for this profile. Each is named the way Android badges it ("WhatsApp de
     * trabajo"); one whose badged name is the same as a main app's is left out, so "abre WhatsApp" stays the main copy.
     * Empty when Android doesn't share a profile with Jarvis.
     */
    private fun otherProfileApps(main: List<AppEntry>): List<AppEntry> = runCatching {
        val launcherApps = app.getSystemService(LauncherApps::class.java) ?: return emptyList()
        val users = app.getSystemService(UserManager::class.java) ?: return emptyList()
        val me = Process.myUserHandle()
        val mainLabels = main.map { it.label.lowercase() }.toSet()
        launcherApps.profiles.filter { it != me }.flatMap { user ->
            val serial = users.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).mapNotNull { info ->
                val plain = info.label.toString()
                val badged = app.packageManager.getUserBadgedLabel(plain, user).toString()
                if (badged.lowercase() in mainLabels) null
                else AppEntry(badged, info.componentName.packageName, info.componentName.className, serial)
            }
        }.distinctBy { it.packageName to it.userSerial }
    }.getOrElse { e -> Log.w(TAG, "other profiles unavailable", e); emptyList() }

    private fun openApp(query: String, canAct: () -> Boolean, asker: ((String) -> String?)?): Result {
        val m = AppMatcher.match(query, installedApps()) { phrase -> runCatching { memory()?.appAlias(phrase) }.getOrNull() }
        val entry = m.app
        if (entry == null) {
            if (m.ambiguous.isNotEmpty()) {
                return Result(true, false, "Which one: ${m.ambiguous.joinToString(" or ") { it.label }}? Please say the full name.")
            }
            m.notInstalled?.let { return Result(true, false, "${it.replaceFirstChar { c -> c.uppercase() }} isn't installed on this phone.") }
            // Probably a mis-heard name: ask about the nearest app. A yes opens it and teaches the name; anything else
            // leaves the request to the phone agent, as before (it may not be an app at all).
            val guess = if (asker != null) AppMatcher.closest(query, installedApps()) else null
            if (guess != null && SensitiveActions.isYes(asker!!("Did you mean ${guess.label}?"))) {
                if (!canAct()) return Result(true, false, "Task stopped.")
                // Taught names map to a package of the main profile, so another profile's copy isn't taught.
                if (guess.userSerial == null) learnAlias(query, guess)
                return launchApp(guess, "guess", canAct)
            }
            return Result(false, false, "")
        }
        // A match that only "sounds like" the name is confirmed first. A yes teaches Jarvis the name for next time.
        if (m.how == "sound" && asker != null) {
            val answer = asker("Did you mean ${entry.label}?")
            if (!SensitiveActions.isYes(answer)) return Result(true, true, "Okay, I won't open it.")
            if (!canAct()) return Result(true, false, "Task stopped.")
            learnAlias(query, entry)
        }
        return launchApp(entry, m.how, canAct)
    }

    private fun launchApp(entry: AppEntry, how: String, canAct: () -> Boolean, requireForeground: Boolean = false): Result {
        val svc = a11y
        if (!canAct()) return Result(true, false, "Task stopped.")
        val started = when {
            // Another profile's app is started through LauncherApps, the way the home screen starts it.
            entry.userSerial != null -> startInProfile(entry)
            svc != null -> svc.openPackage(entry.packageName, entry.activity)
            else -> startLaunchIntent(entry.packageName)
        }
        if (!started) return Result(true, false, "I couldn't open ${entry.label}.", entry, how)
        if (svc == null) {
            return Result(true, false, "I tried to open ${entry.label}. Turn on phone control in Jarvis so I can open apps reliably.", entry, how)
        }
        val shown = svc.waitForForeground(entry.packageName, FOREGROUND_WAIT_MS)
        val msg = if (shown) "Opened ${entry.label}." else "I asked Android to open ${entry.label}, but I couldn't confirm it came to the front."
        return Result(true, shown || !requireForeground, msg, entry, how)
    }

    private fun startInProfile(entry: AppEntry): Boolean = runCatching {
        val user = app.getSystemService(UserManager::class.java).getUserForSerialNumber(entry.userSerial!!) ?: return false
        val component = android.content.ComponentName(entry.packageName, entry.activity ?: return false)
        app.getSystemService(LauncherApps::class.java).startMainActivity(component, user, null, null)
        true
    }.getOrElse { e -> Log.w(TAG, "could not start ${entry.packageName} in its profile", e); false }

    private fun startLaunchIntent(pkg: String): Boolean {
        val intent = app.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return startIntent(intent)
    }

    // ---- Navigation and screen ----

    private fun press(key: String): Result = withPhoneControl { svc ->
        val msg = svc.pressKey(key)
        val ok = msg.startsWith("Pressed")
        val say = when (key) {
            "back" -> "Going back."
            "home" -> "Home."
            "recents" -> "Recent apps."
            "notifications" -> "Notifications."
            "quick_settings" -> "Quick settings."
            else -> "Done."
        }
        Result(true, ok, if (ok) say else "I couldn't do that.")
    }

    private inline fun withPhoneControl(block: (JarvisAccessibilityService) -> Result): Result {
        val svc = a11y ?: return Result(true, false, "Please turn on phone control in the Jarvis app first.")
        return block(svc)
    }

    // ---- Sound, flashlight, media ----

    private fun volume(cmd: FastCommand.Volume): Result {
        val am = app.getSystemService(AudioManager::class.java)
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        when (cmd.change) {
            VolumeChange.UP -> am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            VolumeChange.DOWN -> am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            VolumeChange.MUTE -> am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            VolumeChange.UNMUTE -> am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            VolumeChange.SET -> {
                val level = ((cmd.percent ?: 50) * max / 100f).roundToInt().coerceIn(0, max)
                am.setStreamVolume(stream, level, AudioManager.FLAG_SHOW_UI)
                if (am.getStreamVolume(stream) != level) return Result(true, false, app.getString(R.string.routine_volume_failed))
            }
        }
        val percent = (am.getStreamVolume(stream) * 100f / max).roundToInt()
        return Result(true, true, if (am.isStreamMute(stream)) "Muted." else "Volume is $percent percent.")
    }

    private fun flashlight(cmd: FastCommand.Flashlight): Result {
        val cm = app.getSystemService(CameraManager::class.java)
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            val c = cm.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return Result(true, false, "This phone has no flashlight I can use.")
        if (!torchWatching) {
            cm.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            torchWatching = true
            Thread.sleep(200) // the callback reports the current state shortly after registering
        }
        val want = cmd.on ?: !torchOn
        cm.setTorchMode(cameraId, want)
        waitUntil(800) { torchOn == want }
        return if (torchOn == want) Result(true, true, if (want) "Flashlight on." else "Flashlight off.")
        else Result(true, false, "I couldn't turn the flashlight ${if (want) "on" else "off"}.")
    }

    private fun media(action: MediaAction): Result {
        val am = app.getSystemService(AudioManager::class.java)
        val playing = am.isMusicActive
        if (!playing && action != MediaAction.PLAY) {
            return Result(true, action == MediaAction.PAUSE, "Nothing is playing right now.")
        }
        val code = when (action) {
            MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return when (action) {
            MediaAction.PAUSE ->
                if (waitUntil(900) { !am.isMusicActive }) Result(true, true, "Paused.")
                else Result(true, false, "I sent pause, but music is still playing.")
            MediaAction.PLAY ->
                if (playing || waitUntil(1500) { am.isMusicActive }) Result(true, true, "Playing.")
                else Result(true, false, "I sent play, but nothing started. Open your music app first.")
            MediaAction.NEXT -> Result(true, true, "Next track.")
            MediaAction.PREVIOUS -> Result(true, true, "Previous track.")
        }
    }

    private fun waitUntil(ms: Long, condition: () -> Boolean): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (true) {
            if (condition()) return true
            if (SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(60)
        }
    }

    // ---- Search, settings, clock ----

    private fun webSearch(cmd: FastCommand.WebSearch): Result {
        if (settings.aiMode == AiMode.OFFLINE) return Result(true, false, "Web search requires an online mode.")
        val q = URLEncoder.encode(cmd.query, "UTF-8")
        val youtube = cmd.site == "youtube"
        val url = if (youtube) "https://www.youtube.com/results?search_query=$q" else "https://www.google.com/search?q=$q"
        val ok = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        val where = if (youtube) "YouTube" else "Google"
        return Result(true, ok, if (ok) "Searching $where for ${cmd.query}." else "I couldn't start the search.")
    }

    private fun openSettings(cmd: FastCommand.OpenSettings): Result {
        val action = when (cmd.page) {
            "wifi" -> AndroidSettings.ACTION_WIFI_SETTINGS
            "bluetooth" -> AndroidSettings.ACTION_BLUETOOTH_SETTINGS
            "battery" -> AndroidSettings.ACTION_BATTERY_SAVER_SETTINGS
            "display" -> AndroidSettings.ACTION_DISPLAY_SETTINGS
            "sound" -> AndroidSettings.ACTION_SOUND_SETTINGS
            "location" -> AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS
            "airplane" -> AndroidSettings.ACTION_AIRPLANE_MODE_SETTINGS
            "hotspot", "data" -> AndroidSettings.ACTION_WIRELESS_SETTINGS
            "apps" -> AndroidSettings.ACTION_APPLICATION_SETTINGS
            "storage" -> AndroidSettings.ACTION_INTERNAL_STORAGE_SETTINGS
            "accessibility" -> AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS
            "developer" -> AndroidSettings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "date" -> AndroidSettings.ACTION_DATE_SETTINGS
            "language" -> AndroidSettings.ACTION_LOCALE_SETTINGS
            "notification" -> "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
            "dnd" -> AndroidSettings.ACTION_ZEN_MODE_PRIORITY_SETTINGS
            else -> AndroidSettings.ACTION_SETTINGS
        }
        val ok = startIntent(Intent(action)) || startIntent(Intent(AndroidSettings.ACTION_SETTINGS))
        val name = when (cmd.page) { "dnd" -> "Do not disturb"; else -> cmd.page.replaceFirstChar { it.uppercase() } }
        return when {
            !ok -> Result(true, false, "I couldn't open settings.")
            cmd.toggleRequested -> Result(true, true, "Android doesn't let apps switch $name directly, so I opened its settings.")
            else -> Result(true, true, "Opening $name settings.")
        }
    }

    private fun setAlarm(cmd: FastCommand.SetAlarm): Result {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val ok = startIntent(intent)
        val h12 = if (cmd.hour % 12 == 0) 12 else cmd.hour % 12
        val label = "%d:%02d %s".format(Locale.US, h12, cmd.minute, if (cmd.hour < 12) "AM" else "PM")
        return Result(true, ok, if (ok) "I've asked your clock app to set an alarm for $label." else "I couldn't find a clock app to set the alarm.")
    }

    private fun setTimer(cmd: FastCommand.SetTimer): Result {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val ok = startIntent(intent)
        val minutes = cmd.seconds / 60
        val label = when {
            cmd.seconds % 3600 == 0 -> "${cmd.seconds / 3600} hour"
            minutes > 0 && cmd.seconds % 60 == 0 -> "$minutes minute"
            else -> "${cmd.seconds} second"
        }
        return Result(true, ok, if (ok) "I've asked your clock app to start a $label timer." else "I couldn't find a clock app to start the timer.")
    }

    // ---- Actions inside other apps ----

    /**
     * Searches YouTube in the YouTube app, taps the first real video result and checks whether sound starts. It reports
     * what it could confirm: a result picked, and audio playing. YouTube may show an ad first, ask to sign in, or change
     * its screens; in those cases the answer says so instead of claiming playback.
     */
    private fun playYouTube(rawQuery: String, recordStep: (String) -> Unit, canAct: () -> Boolean): Result {
        val query = YouTubeAction.cleanQuery(rawQuery)
        val svc = a11y ?: return Result(true, false, "Please turn on phone control in the Jarvis app first.")
        val installed = installedApps().any { it.packageName == YouTubeAction.packageName }
        if (!installed) {
            val url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8")
            val ok = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return Result(true, ok, if (ok) "YouTube isn't installed, so I searched for $query in the browser. I can't start playback there." else "I couldn't open YouTube.")
        }
        val search = Intent(Intent.ACTION_SEARCH).setPackage(YouTubeAction.packageName).putExtra(android.app.SearchManager.QUERY, query)
        if (!svc.launch(search)) return Result(true, false, "I couldn't open YouTube's search.")
        recordStep("Requested a search in YouTube.")
        if (!svc.waitForForeground(YouTubeAction.packageName, 6_000)) {
            return Result(true, false, "I asked YouTube to search for $query, but I couldn't confirm that it opened.")
        }
        recordStep("Opened YouTube.")
        val pick = waitForResult(svc, YouTubeAction, 8_000)
            ?: return Result(true, false, "YouTube is showing results for $query, but I couldn't pick a video myself. It's on the screen.")
        recordStep("Found a video in the search results.")
        if (!canAct()) return Result(true, false, "Task stopped.")
        val tapped = svc.tapVideoResult(pick.first, pick.second)
        if (!tapped.startsWith("Tapped")) return Result(true, false, "I found a video but couldn't tap it.")
        val am = app.getSystemService(AudioManager::class.java)
        recordStep("Tapped the video.")
        val title = pick.second
        return if (waitUntil(9_000) { am.isMusicActive }) Result(true, true, "Playing $title.")
        else Result(true, false, "I opened $title, but I can't confirm that it's playing. It may be loading or showing an ad.")
    }

    /** Reads the screen every half second until [action] finds a result to tap. Returns the element id and a title. */
    private fun waitForResult(svc: JarvisAccessibilityService, action: AppAction, timeoutMs: Long): Pair<Int, String>? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val shot = svc.readScreen(150)
            if (shot.foregroundPackage == action.packageName) {
                val items = shot.elements.map { (id, node) ->
                    ScreenItem(id, (node.contentDescription ?: node.text)?.toString().orEmpty(), node.isClickable)
                }
                action.pickResult(items)?.let { return it.id to action.titleOf(it) }
            }
            Thread.sleep(500)
        }
        return null
    }

    // ---- Calling ----

    private fun askForPermissions() {
        startIntent(PermissionActivity.intent(app))
    }

    private fun callContact(name: String, canAct: () -> Boolean, asker: ((String) -> String?)?): Result {
        if (!resolver.hasContactsPermission()) {
            askForPermissions()
            return Result(true, false, "I need permission to read your contacts before I can call $name. I've opened the permission screen.")
        }
        val match = ContactMatcher.find(name, resolver.contacts())
        val contact: ContactEntry = when {
            match.matches.isEmpty() -> return Result(true, false, "I couldn't find anyone called $name in your contacts.")
            match.ambiguous -> {
                val options = match.matches.joinToString(" or ") { it.name }
                if (asker == null) return Result(true, false, "$name matches $options. Please say the full name.")
                val answer = asker("Which one: $options?")
                ContactMatcher.pick(answer.orEmpty(), match.matches)
                    ?: return Result(true, false, "I'm not sure which one you meant, so I haven't called anyone.")
            }
            else -> match.matches.single()
        }
        val number = ContactMatcher.bestNumber(contact) ?: return Result(true, false, "${contact.name} has no phone number saved.")

        // A call is never placed on a guess: sound-alike matches are always confirmed, and so is everything else unless
        // the user turned confirmations off. Without a way to ask, the dialer is opened instead of calling.
        val weak = match.how in setOf("fuzzy", "sound", "prefix")
        if (settings.confirmSensitive || weak) {
            if (asker == null) return dialInstead(contact, number)
            val answer = asker("Call ${ContactMatcher.describe(contact, number)} at ${number.number}?")
            if (!SensitiveActions.isYes(answer)) return Result(true, true, "Okay, I won't call.")
        }
        if (!canAct()) return Result(true, false, "Task stopped.")
        return placeCall(contact, number)
    }

    private fun uriFor(n: PhoneNumber) = Uri.parse("tel:" + Uri.encode(n.number.filter { it.isDigit() || it == '+' }))

    private fun dialInstead(contact: ContactEntry, number: PhoneNumber): Result {
        val ok = startIntent(Intent(Intent.ACTION_DIAL, uriFor(number)))
        return Result(true, ok, if (ok) "I opened the dialer with ${contact.name}'s number. Tap call to place it." else "I couldn't open the dialer.")
    }

    // CALL_PHONE is checked through ContactResolver.hasCallPermission() just below; lint cannot see through that.
    @SuppressLint("MissingPermission")
    private fun placeCall(contact: ContactEntry, number: PhoneNumber): Result {
        if (!resolver.hasCallPermission()) {
            askForPermissions()
            val r = dialInstead(contact, number)
            return r.copy(message = if (r.success) "I'm not allowed to place calls yet, so I opened the dialer with ${contact.name}'s number. Tap call." else r.message)
        }
        if (!startIntent(Intent(Intent.ACTION_CALL, uriFor(number)))) return Result(true, false, "I couldn't start the call to ${contact.name}.")
        if (!resolver.hasPhoneStatePermission()) {
            return Result(true, true, "I've asked Android to call ${contact.name}. I can't confirm that it connected.", irreversible = true)
        }
        return if (waitUntil(7_000) { resolver.inCall() }) Result(true, true, "Calling ${contact.name}.", irreversible = true)
        else Result(true, false, "I asked Android to call ${contact.name}, but the call didn't start.", irreversible = true)
    }

    // ---- Things Jarvis can answer itself ----

    private fun ask(kind: QueryKind): Result = when (kind) {
        // In Spanish: 24-hour time ("Son las 15:45") and the date with Spanish day and month names ("lunes 5 de diciembre").
        QueryKind.TIME ->
            if (spanish) Result(true, true, "It's ${SimpleDateFormat("H:mm", Locale.ROOT).format(Date())}.")
            else Result(true, true, "It's ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())}.")
        QueryKind.DATE ->
            if (spanish) Result(true, true, "Today is ${SimpleDateFormat("EEEE d 'de' MMMM", spanishLocale()).format(Date())}.")
            else Result(true, true, "Today is ${SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())}.")
        QueryKind.BATTERY -> {
            val bm = app.getSystemService(BatteryManager::class.java)
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            Result(true, true, "Battery is at $level percent${if (bm.isCharging) " and charging" else ""}.")
        }
    }

    private fun setMode(mode: AiMode): Result {
        settings.aiMode = mode
        val msg = when (mode) {
            AiMode.AUTO -> "Automatic mode. I'll pick the local or cloud model for each request."
            AiMode.ONLINE -> "Online mode. I'll prefer your cloud models."
            AiMode.OFFLINE -> "Offline mode. Only the local model will answer."
        }
        return Result(true, true, msg)
    }

    private fun runtimeControl(action: RuntimeAction): Result {
        val rt = EmbeddedRuntime.get(app)
        if (!rt.isSupported()) return Result(true, false, "This build doesn't include the on-device model runtime.")
        val s = rt.status
        return when (action) {
            RuntimeAction.DOWNLOAD -> when {
                rt.hasModel() -> Result(true, true, "The on-device model is already installed.")
                s.phase == EmbeddedRuntime.Phase.DOWNLOADING -> Result(true, true, "It's already downloading${if (s.percent >= 0) ", ${s.percent} percent done" else ""}.")
                else -> {
                    rt.startDownloadIfNeeded(allowMobileData = true) // the user asked for it explicitly
                    Result(true, true, "Starting the download of the on-device model, about 1 gigabyte. I'll tell you when it's ready.")
                }
            }
            RuntimeAction.STATUS -> Result(true, true, when (s.phase) {
                EmbeddedRuntime.Phase.RUNNING -> "The on-device model is running."
                EmbeddedRuntime.Phase.STARTING -> "The on-device model is starting."
                EmbeddedRuntime.Phase.DOWNLOADING -> "The on-device model is downloading${if (s.percent >= 0) ", ${s.percent} percent" else ""}."
                EmbeddedRuntime.Phase.NO_MODEL -> "The on-device model isn't downloaded yet. Say download the offline model."
                EmbeddedRuntime.Phase.FAILED -> "The on-device model has a problem. ${s.detail}"
                EmbeddedRuntime.Phase.STOPPED -> "The on-device model is installed and will start when needed."
                EmbeddedRuntime.Phase.NO_BINARY -> "This build doesn't include the on-device model runtime."
            })
        }
    }

    private fun setLanguage(lang: String): Result {
        settings.speechLanguage = lang
        return when (settings.speechLanguage) {
            "hi" -> Result(true, true, "Okay. I'll listen for Hindi and Hinglish with Google speech recognition, and answer in English.")
            "es" -> Result(true, true, "Okay. I'll listen for Spanish and answer in Spanish.")
            else -> Result(true, true, "Okay. English with offline recognition.")
        }
    }

    private val spanish get() = settings.speechLanguage == "es"

    /** The phone's own Spanish if it has one, otherwise Latin American Spanish (for day and month names). */
    private fun spanishLocale(): Locale = Locale.getDefault().takeIf { it.language == "es" } ?: Locale("es", "MX")

    // ---- Memory ----

    /** Carries out a memory request. Only called for sentences the user spoke. */
    fun handleMemory(intent: MemoryIntent, asker: ((String) -> String?)? = null): Result {
        val store = memory() ?: return Result(true, false, "My memory isn't available right now.")
        return when (intent) {
            is MemoryIntent.TeachApp -> teach(store, intent, asker)
            is MemoryIntent.TeachPhrase -> {
                if (SensitiveFilter.isSensitive(intent.phrase) || SensitiveFilter.isSensitive(intent.meaning)) Result(true, false, SensitiveFilter.REFUSAL)
                else {
                    store.addPhraseCorrection(intent.phrase, intent.meaning)
                    Result(true, true, "Got it. When I hear \"${intent.phrase}\", I'll understand \"${intent.meaning}\".")
                }
            }
            is MemoryIntent.Remember -> {
                if (SensitiveFilter.isSensitive(intent.text)) return Result(true, false, SensitiveFilter.REFUSAL)
                val id = store.addFact(intent.text, intent.style)
                if (id >= 0) Result(true, true, if (intent.style) "Okay, I'll keep that in mind." else "Okay, I'll remember that.")
                else Result(true, false, "I couldn't save that.")
            }
            is MemoryIntent.Forget -> {
                val n = store.forget(intent.what)
                if (n > 0) Result(true, true, "Okay, I forgot $n ${if (n == 1) "thing" else "things"}.")
                else Result(true, true, "I don't have anything saved about that.")
            }
            MemoryIntent.ListAll -> {
                val items = store.all()
                if (items.isEmpty()) Result(true, true, "I haven't saved anything yet.")
                else Result(true, true, "I remember ${items.size} ${if (items.size == 1) "thing" else "things"}. " +
                    "The latest: ${items.take(3).joinToString("; ") { it.title }}. Open Memories in Jarvis to see or change them.")
            }
        }
    }

    private fun teach(store: MemoryStore, t: MemoryIntent.TeachApp, asker: ((String) -> String?)?): Result {
        val apps = installedApps()
        val target = AppMatcher.match(t.target, apps)
        val entry = target.app
        if (entry == null) {
            return if (target.ambiguous.isNotEmpty()) {
                Result(true, false, "${t.target} matches ${target.ambiguous.joinToString(" and ") { it.label }}. Please say the full app name.")
            } else {
                Result(true, false, "I couldn't find an app called ${t.target}, so I didn't save that.")
            }
        }
        // A phrase that is already another app's name would never be used (the real app wins), so say so instead.
        AppMatcher.exactApp(t.phrase, apps)?.let { named ->
            if (named.packageName != entry.packageName) {
                return Result(true, false, "\"${t.phrase}\" is already the name of ${named.label}, so I didn't change it.")
            }
        }
        val already = AppMatcher.match(t.phrase, apps) { runCatching { store.appAlias(it) }.getOrNull() }.app
        if (already?.packageName == entry.packageName) {
            return Result(true, true, "I already understand \"${t.phrase}\" as ${entry.label}.")
        }
        // Anyone near the phone can say "when I say X open Y", so a new app name is only saved after a clear yes.
        val asked = asker ?: return Result(true, false, "I can only save app names when I can ask you to confirm.")
        if (!SensitiveActions.isYes(asked("Save \"${t.phrase}\" to open ${entry.label}?"))) {
            return Result(true, true, "Okay, I didn't save it.")
        }
        store.addAlias(t.phrase, entry.packageName, entry.label)
        return Result(true, true, "Got it. When you say \"${t.phrase}\", I'll open ${entry.label}.")
    }

    /** Saves "[phrase] -> [entry]" after the user repeated a failed command with the right name. */
    fun learnAlias(phrase: String, entry: AppEntry) {
        runCatching { memory()?.addAlias(phrase, entry.packageName, entry.label) }
    }

    // ---- helpers ----

    private fun startIntent(intent: Intent): Boolean {
        a11y?.let { return it.launch(intent) }
        return try {
            app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    companion object {
        private const val TAG = "FastAction"
        private const val APP_CACHE_MS = 30_000L
        private const val FOREGROUND_WAIT_MS = 3_000L
    }
}
