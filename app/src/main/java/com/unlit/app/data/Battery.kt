package com.unlit.app.data

/**
 * Battery level over time from the stored samples, linearly interpolated.
 * Android does not let normal apps read per-app battery use, so we estimate it:
 * the drop in charge while an app was open is credited to that app.
 */
class BatteryTrack(private val samples: List<BatterySample>) {

    val isEmpty: Boolean get() = samples.size < 2

    fun levelAt(t: Long): Double? {
        if (samples.isEmpty()) return null
        if (t <= samples.first().time) return if (samples.first().time - t < 30 * 60_000) samples.first().level.toDouble() else null
        if (t >= samples.last().time) return if (t - samples.last().time < 30 * 60_000) samples.last().level.toDouble() else null
        val i = samples.indexOfLast { it.time <= t }
        val a = samples[i]; val b = samples[i + 1]
        if (b.time == a.time) return b.level.toDouble()
        val f = (t - a.time).toDouble() / (b.time - a.time)
        return a.level + (b.level - a.level) * f
    }

    /** Percentage points lost in [from, to], ignoring time spent charging. */
    fun drop(from: Long, to: Long): Double {
        if (samples.size < 2 || to <= from) return 0.0
        var total = 0.0
        for (i in 0 until samples.size - 1) {
            val a = samples[i]; val b = samples[i + 1]
            if (a.charging || b.charging) continue
            if (b.time <= from || a.time >= to || b.time <= a.time) continue
            // Long holes in the data (phone off, app killed) are not trusted.
            if (b.time - a.time > 3 * 3_600_000L) continue
            val lo = maxOf(from, a.time); val hi = minOf(to, b.time)
            val frac = (hi - lo).toDouble() / (b.time - a.time)
            total += ((a.level - b.level) * frac).coerceAtLeast(0.0)
        }
        return total
    }

    /** Stretches when the phone was on the charger. */
    fun chargingSpans(from: Long, to: Long): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        var start: Long? = null
        for (s in samples) {
            if (s.charging && start == null) start = maxOf(s.time, from)
            if (!s.charging && start != null) { out.add(start to minOf(s.time, to)); start = null }
        }
        if (start != null) out.add(start to minOf(to, System.currentTimeMillis()))
        return out.filter { it.second > it.first }
    }

    /** When the phone last came off the charger before t. */
    fun lastUnplug(before: Long): Long? {
        for (i in samples.indices.reversed()) {
            val s = samples[i]
            if (s.time > before) continue
            if (s.charging) return if (i + 1 < samples.size && samples[i + 1].time <= before) samples[i + 1].time else null
        }
        return null
    }

    fun points(from: Long, to: Long): List<BatterySample> = samples.filter { it.time in from..to }
}
