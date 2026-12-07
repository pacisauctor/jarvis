package com.jarvis.assistant.agent

/**
 * A tap on an app icon of the home screen opens that app, like the open_app tool does: models sometimes tap the icon
 * instead of calling the tool, and opening an app sends, pays or deletes nothing. Only an icon whose label is exactly the
 * name of an installed app counts; any other control of the home screen still waits for the person. Pure logic.
 */
object LauncherIcon {
    /** Home-screen apps of common phones, used when the default home app can't be looked up. */
    private val LAUNCHERS = setOf(
        "com.sec.android.app.launcher", "com.google.android.apps.nexuslauncher", "com.android.launcher3",
        "com.miui.home", "com.mi.android.globallauncher", "com.huawei.android.launcher", "com.oppo.launcher",
        "com.motorola.launcher3", "com.oneplus.launcher", "com.teslacoilsw.launcher", "com.microsoft.launcher",
    )

    fun isLauncher(packageName: String?, defaultHome: String?): Boolean =
        packageName != null && (packageName == defaultHome || packageName in LAUNCHERS)

    /**
     * The installed app ([apps] are label to package) whose name is the icon's [label]. Launchers add the unread count
     * after a comma ("WhatsApp, 3 notificaciones"), so only the part before it is compared. Null when none matches exactly.
     */
    fun appFor(label: String, apps: List<Pair<String, String>>): Pair<String, String>? {
        val name = label.substringBefore(',').trim().lowercase()
        if (name.isEmpty()) return null
        return apps.firstOrNull { it.first.trim().lowercase() == name }
    }
}
