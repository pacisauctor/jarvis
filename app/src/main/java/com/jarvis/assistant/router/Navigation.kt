package com.jarvis.assistant.router

import java.net.URLEncoder

/**
 * Which navigation app gives the directions, and the link that starts them. Pure logic, unit-tested.
 *
 * Waze is started with its documented deep links (https://developers.google.com/waze/deeplinks):
 * `https://waze.com/ul?q=<place>&navigate=yes`, `?favorite=home|work&navigate=yes` and `avoid_tolls=true`.
 * Google Maps with `google.navigation:q=<place>`, and `avoid=t` for tolls.
 */
object Navigation {
    const val WAZE = "com.waze"
    const val MAPS = "com.google.android.apps.maps"

    /** The values of the "navigation app" setting. */
    val SETTINGS = listOf("auto", "waze", "maps")

    /**
     * "waze" or "maps": the app the person [spoken] of, else the one chosen in Settings ([setting]); "auto" prefers Waze
     * when it is installed. Returns null only when the person named an app that isn't installed.
     */
    fun choose(spoken: String?, setting: String, wazeInstalled: Boolean, mapsInstalled: Boolean): String? = when (spoken) {
        "waze" -> if (wazeInstalled) "waze" else null
        "maps" -> if (mapsInstalled) "maps" else null
        else -> when {
            setting == "maps" && mapsInstalled -> "maps"
            setting == "waze" && wazeInstalled -> "waze"
            wazeInstalled && (setting == "auto" || !mapsInstalled) -> "waze"
            else -> "maps"
        }
    }

    fun wazeUrl(destination: String, avoidTolls: Boolean): String {
        val where = when (destination) {
            "home", "work" -> "favorite=$destination"
            else -> "q=${encode(destination)}"
        }
        return "https://waze.com/ul?$where&navigate=yes" + if (avoidTolls) "&avoid_tolls=true" else ""
    }

    fun mapsUrl(destination: String, avoidTolls: Boolean): String =
        "google.navigation:q=${encode(destination)}" + if (avoidTolls) "&avoid=t" else ""

    /** Percent-encoding with %20 for spaces: Waze does not read "+" as a space. */
    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---- the spoken words for the app and for tolls, in English (Spanish is rewritten to these) ----

    private val APP_SUFFIX = Regex("""^(.+?) (?:on|in|with|using|via) (waze|google maps|maps)$""")
    private val TOLLS_SUFFIX = Regex("""^(.+?),? (?:avoiding tolls|avoid tolls|without tolls|no tolls)$""")

    /** [text] without a trailing "on waze" / "avoiding tolls", with what they said. */
    fun splitOptions(text: String): Triple<String, String?, Boolean> {
        var t = text.trim()
        var app: String? = null
        var tolls = false
        repeat(2) {
            TOLLS_SUFFIX.matchEntire(t)?.let { tolls = true; t = it.groupValues[1].trim() }
            APP_SUFFIX.matchEntire(t)?.let { app = if (it.groupValues[2] == "waze") "waze" else "maps"; t = it.groupValues[1].trim() }
        }
        return Triple(t, app, tolls)
    }
}
