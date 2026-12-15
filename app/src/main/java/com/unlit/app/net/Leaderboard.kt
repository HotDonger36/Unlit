package com.unlit.app.net

import com.unlit.app.BuildConfig
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

data class Friend(
    val deviceId: String,
    val nickname: String,
    val avgMinutes: Int,
    val topApp: String?,
    val isMe: Boolean,
)

/**
 * The secret friends leaderboard. Talks to a small Supabase table (see backend/).
 * Only nickname, daily phone minutes and most used app are ever sent.
 */
object Leaderboard {
    val configured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    private val base get() = BuildConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/daily_usage"

    fun newGroupCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }

    /** Sends the last 30 days of totals. */
    suspend fun upload(app: TrackerApp) = withContext(Dispatchers.IO) {
        if (!configured || !app.prefs.leaderboardJoined) return@withContext
        val today = Days.today()
        val rows = JSONArray()
        for (i in 0..29) {
            val d = today.minusDays(i.toLong())
            val day = app.repo.day(d)
            if (day.sessions.isEmpty()) continue
            rows.put(JSONObject().apply {
                put("device_id", app.prefs.deviceId)
                put("group_code", app.prefs.groupCode)
                put("nickname", app.prefs.nickname)
                put("day", d.toString())
                put("phone_minutes", (day.phoneMs / 60_000).toInt())
                put("top_app", app.repo.topApp(day) ?: JSONObject.NULL)
            })
        }
        if (rows.length() == 0) return@withContext
        request("POST", "$base?on_conflict=device_id,day", rows.toString(), "resolution=merge-duplicates")
        app.prefs.lastUpload = System.currentTimeMillis()
    }

    /** Average daily minutes since [from], least first. */
    suspend fun load(app: TrackerApp, from: LocalDate): List<Friend> = withContext(Dispatchers.IO) {
        val group = URLEncoder.encode(app.prefs.groupCode, "UTF-8")
        val json = request(
            "GET",
            "$base?select=device_id,nickname,day,phone_minutes,top_app&group_code=eq.$group&day=gte.$from",
            null, null
        )
        val arr = JSONArray(json)
        class Acc(var nick: String, var total: Int = 0, var days: Int = 0, val apps: HashMap<String, Int> = HashMap())
        val by = LinkedHashMap<String, Acc>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.getString("device_id")
            val acc = by.getOrPut(id) { Acc(o.optString("nickname")) }
            acc.nick = o.optString("nickname", acc.nick)
            acc.total += o.optInt("phone_minutes")
            acc.days += 1
            if (!o.isNull("top_app")) {
                val a = o.getString("top_app")
                acc.apps[a] = (acc.apps[a] ?: 0) + 1
            }
        }
        by.map { (id, a) ->
            Friend(id, a.nick, if (a.days == 0) 0 else a.total / a.days, a.apps.maxByOrNull { it.value }?.key, id == app.prefs.deviceId)
        }.sortedBy { it.avgMinutes }
    }

    /** Removes everything this phone ever sent. */
    suspend fun leave(app: TrackerApp) = withContext(Dispatchers.IO) {
        if (configured) runCatching {
            request("DELETE", "$base?device_id=eq.${app.prefs.deviceId}", null, null)
        }
        app.prefs.leaveLeaderboard()
    }

    private fun request(method: String, url: String, body: String?, prefer: String?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (prefer != null) c.setRequestProperty("Prefer", prefer)
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IllegalStateException("Leaderboard server said $code: $text")
            return text
        } finally {
            c.disconnect()
        }
    }
}
