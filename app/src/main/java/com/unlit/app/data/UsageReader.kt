package com.unlit.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process

/**
 * Turns Android's usage events into pick-up sessions.
 *
 * A session starts when the screen turns on and ends when it turns off.
 * It only counts as a pick-up if the phone was unlocked or an app was opened,
 * so a screen that lit up for a notification is still "away".
 */
class UsageReader(private val context: Context) {

    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val pm = context.packageManager
    private val labelCache = HashMap<String, String>()

    val launchers: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(home, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.toSet()
    }

    fun hasPermission(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun label(pkg: String): String {
        if (pkg in launchers) return "Home screen"
        return labelCache.getOrPut(pkg) {
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }

    /** Sessions overlapping [from, to], clipped to it. */
    fun sessions(from: Long, to: Long): List<Session> {
        if (!hasPermission()) return emptyList()
        val now = System.currentTimeMillis()
        val lookBack = from - 12 * 3_600_000L
        val events = usm.queryEvents(lookBack, to)
        val e = UsageEvents.Event()

        val out = ArrayList<Session>()
        var on = false
        var start = 0L
        var unlocked = false
        val apps = ArrayList<AppSpan>()
        var curPkg: String? = null
        var curStart = 0L

        fun closeApp(t: Long) {
            val p = curPkg ?: return
            if (t > curStart) apps.add(AppSpan(p, curStart, t))
            curPkg = null
        }

        fun finish(t: Long, ongoing: Boolean) {
            closeApp(t)
            val real = unlocked || apps.any { it.pkg !in IGNORED }
            if (real && t > start) {
                val a = maxOf(start, from)
                val b = minOf(t, to)
                if (b > a) {
                    val clipped = apps.mapNotNull { s ->
                        val sa = maxOf(s.start, a); val sb = minOf(s.end, b)
                        if (sb > sa && s.pkg !in IGNORED) AppSpan(s.pkg, sa, sb) else null
                    }
                    out.add(Session(a, b, clipped, ongoing))
                }
            }
            apps.clear()
            on = false
            unlocked = false
        }

        fun begin(t: Long) {
            on = true; start = t; unlocked = false; apps.clear(); curPkg = null
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val t = e.timeStamp
            when (e.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> if (!on) begin(t)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> if (on) finish(t, false)
                UsageEvents.Event.KEYGUARD_HIDDEN -> if (on) unlocked = true
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!on) begin(t)
                    closeApp(t)
                    curPkg = e.packageName
                    curStart = t
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> if (e.packageName == curPkg) closeApp(t)
            }
        }
        if (on) {
            val end = minOf(to, now)
            finish(end, ongoing = to >= now - 60_000)
        }
        return mergeTouching(out)
    }

    /** Joins sessions that are split by a blink of the screen (under 5 s). */
    private fun mergeTouching(list: List<Session>): List<Session> {
        if (list.size < 2) return list
        val out = ArrayList<Session>()
        var cur = list[0]
        for (i in 1 until list.size) {
            val n = list[i]
            cur = if (n.start - cur.end < 5_000) {
                Session(cur.start, n.end, cur.apps + n.apps, n.ongoing)
            } else {
                out.add(cur); n
            }
        }
        out.add(cur)
        return out
    }

    companion object {
        val IGNORED = setOf("com.android.systemui", "android")
    }
}
