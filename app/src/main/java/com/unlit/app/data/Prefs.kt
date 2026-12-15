package com.unlit.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

data class AccentOption(val name: String, val argb: Long)
data class BackgroundOption(val name: String, val bg: Long, val card: Long, val cardHigh: Long)

val ACCENTS = listOf(
    AccentOption("Orange", 0xFFF29B5B),
    AccentOption("Pink", 0xFFEF7AA5),
    AccentOption("Yellow", 0xFFF2C94C),
    AccentOption("Purple", 0xFFB49CFF),
    AccentOption("Blue", 0xFF7AB8FF),
)

val BACKGROUNDS = listOf(
    BackgroundOption("Midnight", 0xFF0D1117, 0xFF161B22, 0xFF1C232C),
    BackgroundOption("True black", 0xFF000000, 0xFF111214, 0xFF1A1B1E),
    BackgroundOption("Navy", 0xFF0B1324, 0xFF131D33, 0xFF1A2640),
    BackgroundOption("Graphite", 0xFF18191C, 0xFF222327, 0xFF2B2D32),
)

/**
 * Settings, kept in SharedPreferences and mirrored in Compose state so the
 * whole app recolours the moment one changes.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var accent by mutableStateOf(sp.getString("accent", "Orange") ?: "Orange")
        private set
    var background by mutableStateOf(sp.getString("background", "Midnight") ?: "Midnight")
        private set
    var nightReport by mutableStateOf(sp.getBoolean("nightReport", true))
        private set
    var nightReportMinutes by mutableStateOf(sp.getInt("nightReportMinutes", 8 * 60))
        private set
    var preciseBattery by mutableStateOf(sp.getBoolean("preciseBattery", false))
        private set
    var onboarded by mutableStateOf(sp.getBoolean("onboarded", false))
        private set

    // Secret friends leaderboard (opt-in)
    var leaderboardJoined by mutableStateOf(sp.getBoolean("lbJoined", false))
        private set
    var nickname by mutableStateOf(sp.getString("lbNick", "") ?: "")
        private set
    var groupCode by mutableStateOf(sp.getString("lbGroup", "") ?: "")
        private set

    val deviceId: String
        get() = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().also {
            sp.edit().putString("deviceId", it).apply()
        }

    var lastUpload: Long
        get() = sp.getLong("lbLastUpload", 0)
        set(v) = sp.edit().putLong("lbLastUpload", v).apply()

    val accentOption: AccentOption get() = ACCENTS.firstOrNull { it.name == accent } ?: ACCENTS[0]
    val backgroundOption: BackgroundOption
        get() = BACKGROUNDS.firstOrNull { it.name == background } ?: BACKGROUNDS[0]

    fun updateAccent(name: String) { accent = name; sp.edit().putString("accent", name).apply() }
    fun updateBackground(name: String) { background = name; sp.edit().putString("background", name).apply() }
    fun updateNightReport(on: Boolean) { nightReport = on; sp.edit().putBoolean("nightReport", on).apply() }
    fun updateNightReportMinutes(m: Int) { nightReportMinutes = m; sp.edit().putInt("nightReportMinutes", m).apply() }
    fun updatePreciseBattery(on: Boolean) { preciseBattery = on; sp.edit().putBoolean("preciseBattery", on).apply() }
    fun setOnboarded() { onboarded = true; sp.edit().putBoolean("onboarded", true).apply() }

    fun joinLeaderboard(nick: String, group: String) {
        nickname = nick; groupCode = group; leaderboardJoined = true
        sp.edit().putString("lbNick", nick).putString("lbGroup", group).putBoolean("lbJoined", true).apply()
    }

    fun leaveLeaderboard() {
        leaderboardJoined = false; groupCode = ""
        sp.edit().putBoolean("lbJoined", false).putString("lbGroup", "").putLong("lbLastUpload", 0).apply()
    }
}
