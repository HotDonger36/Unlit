package com.unlit.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("System") }

enum class TextSize(val label: String, val scale: Float) {
    SMALL("Small", 0.9f), MEDIUM("Medium", 1f), LARGE("Large", 1.15f)
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    try { if (name == null) fallback else enumValueOf<E>(name) } catch (_: Exception) { fallback }

/**
 * Settings, kept in SharedPreferences and mirrored in Compose state so the
 * whole app recolours the moment one changes.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var accent by mutableStateOf(sp.getString("accent_key", "PURPLE") ?: "PURPLE")
        private set
    var themeMode by mutableStateOf(enumOr(sp.getString("theme_mode", null), ThemeMode.DARK))
        private set
    var textSize by mutableStateOf(enumOr(sp.getString("text_size", null), TextSize.MEDIUM))
        private set
    var nightReport by mutableStateOf(sp.getBoolean("nightReport", true))
        private set
    var nightReportMinutes by mutableStateOf(sp.getInt("nightReportMinutes", 8 * 60))
        private set
    /** true: find sleep as the longest phone-down stretch. false: use [sleepFrom]..[sleepTo]. */
    var sleepAuto by mutableStateOf(sp.getBoolean("sleepAuto", true))
        private set
    var sleepFrom by mutableStateOf(sp.getInt("sleepFrom", 23 * 60))
        private set
    var sleepTo by mutableStateOf(sp.getInt("sleepTo", 7 * 60))
        private set
    var haptics by mutableStateOf(sp.getBoolean("haptics", true))
        private set
    var reduceMotion by mutableStateOf(sp.getBoolean("reduceMotion", false))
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

    /** End time of the last sleep a report was sent for. */
    var lastNightReport: Long
        get() = sp.getLong("lastNightReport", 0)
        set(v) = sp.edit().putLong("lastNightReport", v).apply()

    var lastUpload: Long
        get() = sp.getLong("lbLastUpload", 0)
        set(v) = sp.edit().putLong("lbLastUpload", v).apply()

    fun updateAccent(key: String) { accent = key; sp.edit().putString("accent_key", key).apply() }
    fun updateThemeMode(m: ThemeMode) { themeMode = m; sp.edit().putString("theme_mode", m.name).apply() }
    fun updateTextSize(t: TextSize) { textSize = t; sp.edit().putString("text_size", t.name).apply() }
    fun updateNightReport(on: Boolean) { nightReport = on; sp.edit().putBoolean("nightReport", on).apply() }
    fun updateNightReportMinutes(m: Int) { nightReportMinutes = m; sp.edit().putInt("nightReportMinutes", m).apply() }
    fun updateSleepAuto(on: Boolean) { sleepAuto = on; sp.edit().putBoolean("sleepAuto", on).apply() }
    fun updateSleepFrom(m: Int) { sleepFrom = m; sp.edit().putInt("sleepFrom", m).apply() }
    fun updateSleepTo(m: Int) { sleepTo = m; sp.edit().putInt("sleepTo", m).apply() }
    /** Back to defaults, keeping only that the intro was seen. */
    fun resetAll() {
        sp.edit().clear().putBoolean("onboarded", true).apply()
        accent = "PURPLE"; themeMode = ThemeMode.DARK; textSize = TextSize.MEDIUM
        nightReport = true; nightReportMinutes = 8 * 60; preciseBattery = false
        sleepAuto = true; sleepFrom = 23 * 60; sleepTo = 7 * 60
        haptics = true; reduceMotion = false
        leaderboardJoined = false; nickname = ""; groupCode = ""
    }

    fun updateHaptics(on: Boolean) { haptics = on; sp.edit().putBoolean("haptics", on).apply() }
    fun updateReduceMotion(on: Boolean) { reduceMotion = on; sp.edit().putBoolean("reduceMotion", on).apply() }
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
