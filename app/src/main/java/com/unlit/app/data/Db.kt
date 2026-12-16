package com.unlit.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.time.LocalDate

/**
 * Small local database. Nothing here leaves the phone.
 *  - battery: battery level samples (time, level, charging)
 *  - day_cache: finished days, so history survives after Android drops old usage events
 */
class Db(context: Context) : SQLiteOpenHelper(context, "tracker.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE battery (t INTEGER PRIMARY KEY, level INTEGER NOT NULL, charging INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE day_cache (day TEXT PRIMARY KEY, json TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    fun addBattery(s: BatterySample) {
        val last = lastBattery()
        // Skip duplicates within 2 minutes unless something changed.
        if (last != null && s.time - last.time < 120_000 && last.level == s.level && last.charging == s.charging) return
        writableDatabase.insertWithOnConflict("battery", null, ContentValues().apply {
            put("t", s.time); put("level", s.level); put("charging", if (s.charging) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun lastBattery(): BatterySample? =
        readableDatabase.rawQuery("SELECT t, level, charging FROM battery ORDER BY t DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) BatterySample(c.getLong(0), c.getInt(1), c.getInt(2) == 1) else null
        }

    /** Samples between from and to, plus one either side so levels can be interpolated at the edges. */
    fun battery(from: Long, to: Long): List<BatterySample> {
        val out = ArrayList<BatterySample>()
        val db = readableDatabase
        db.rawQuery("SELECT t, level, charging FROM battery WHERE t < ? ORDER BY t DESC LIMIT 1", arrayOf(from.toString())).use { c ->
            if (c.moveToFirst()) out.add(BatterySample(c.getLong(0), c.getInt(1), c.getInt(2) == 1))
        }
        db.rawQuery("SELECT t, level, charging FROM battery WHERE t >= ? AND t <= ? ORDER BY t", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out.add(BatterySample(c.getLong(0), c.getInt(1), c.getInt(2) == 1))
        }
        db.rawQuery("SELECT t, level, charging FROM battery WHERE t > ? ORDER BY t LIMIT 1", arrayOf(to.toString())).use { c ->
            if (c.moveToFirst()) out.add(BatterySample(c.getLong(0), c.getInt(1), c.getInt(2) == 1))
        }
        return out
    }

    /** The earliest moment Unlit has its own records for (battery samples or saved days). */
    fun oldest(): Long? {
        val db = readableDatabase
        var t: Long? = null
        db.rawQuery("SELECT MIN(t) FROM battery", null).use { c -> if (c.moveToFirst() && !c.isNull(0)) t = c.getLong(0) }
        db.rawQuery("SELECT MIN(day) FROM day_cache", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) {
                val d = Days.start(LocalDate.parse(c.getString(0)))
                t = if (t == null) d else minOf(t!!, d)
            }
        }
        return t
    }

    /** Deletes everything Unlit has stored. */
    fun wipe() {
        writableDatabase.execSQL("DELETE FROM battery")
        writableDatabase.execSQL("DELETE FROM day_cache")
    }

    fun pruneBattery(olderThan: Long) {
        writableDatabase.delete("battery", "t < ?", arrayOf(olderThan.toString()))
    }

    fun cachedDay(day: LocalDate): List<Session>? =
        readableDatabase.rawQuery("SELECT json FROM day_cache WHERE day = ?", arrayOf(day.toString())).use { c ->
            if (c.moveToFirst()) decode(c.getString(0)) else null
        }

    fun cacheDay(day: LocalDate, sessions: List<Session>) {
        writableDatabase.insertWithOnConflict("day_cache", null, ContentValues().apply {
            put("day", day.toString()); put("json", encode(sessions))
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun encode(sessions: List<Session>): String {
        val arr = JSONArray()
        for (s in sessions) {
            val apps = JSONArray()
            for (a in s.apps) apps.put(JSONArray().put(a.pkg).put(a.start).put(a.end))
            arr.put(JSONArray().put(s.start).put(s.end).put(apps))
        }
        return arr.toString()
    }

    private fun decode(json: String): List<Session> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val s = arr.getJSONArray(i)
            val apps = s.getJSONArray(2)
            Session(
                start = s.getLong(0),
                end = s.getLong(1),
                apps = (0 until apps.length()).map { j ->
                    val a = apps.getJSONArray(j)
                    AppSpan(a.getString(0), a.getLong(1), a.getLong(2))
                },
            )
        }
    }
}
