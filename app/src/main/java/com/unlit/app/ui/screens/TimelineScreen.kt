package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.BatteryTrack
import com.unlit.app.data.DayData
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Session
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Feel
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.TextButtonU
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

private class TimelineData(val day: DayData, val track: BatteryTrack, val labels: Map<String, String>)

private const val HOUR = 3_600_000L

@Composable
fun TimelineScreen(
    refresh: Int,
    startDate: LocalDate?,
    onHistory: () -> Unit,
    onBack: (() -> Unit)?,
) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var date by remember(startDate) { mutableStateOf(startDate ?: today) }
    val data = rememberLoad(refresh, date) {
        val day = repo.day(date)
        val labels = HashMap<String, String>()
        for (s in day.sessions) for (a in s.apps) labels.getOrPut(a.pkg) { repo.reader.label(a.pkg) }
        TimelineData(day, repo.battery(day.dayStart, Days.end(date)), labels)
    }
    // Two dots on the graph mark a period. With no period picked they sit at the start and end of the day.
    var range by remember(date) { mutableStateOf<Pair<Float, Float>?>(null) }
    val haptics = LocalHapticFeedback.current

    Screen(title = "Timeline", onBack = onBack) {
        Text(Fmt.longDate(date), style = T.mono, color = T.p.muted)
        val sel = when (date) { today -> 0; today.minusDays(1) -> 1; else -> -1 }
        Segmented(listOf(0 to "Today", 1 to "Yesterday", 2 to "History"), sel) {
            when (it) {
                0 -> date = today
                1 -> date = today.minusDays(1)
                else -> onHistory()
            }
        }
        if (data == null) { Loading(); return@Screen }
        val day = data.day
        val maxHour = if (day.isToday) Days.hourOf(date, day.end) else 24f
        fun msAt(h: Float) = day.dayStart + (h * HOUR).toLong()
        val (startH, endH) = range ?: (0f to maxHour)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${Fmt.time(msAt(startH))} to ${if (day.isToday && endH >= maxHour - 0.01f) "now" else Fmt.time(msAt(endH))}", style = T.number, color = T.p.fg)
                    Text("Drag either dot to pick a period", style = T.rowSub, color = T.p.muted)
                }
                if (range != null) TextButtonU("Whole day", { range = null })
            }

            val accent = T.p.accent
            val away = T.p.away
            val phone = T.p.phone
            val empty = T.p.track
            val grid = T.p.divider
            val dotColor = T.p.fg
            val bg = T.p.bg
            val labelStyle = T.monoSmall.copy(color = T.p.faint)
            val measurer = rememberTextMeasurer()
            val pts = data.track.points(day.dayStart, day.end)
            val labelW = 34.dp
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .pointerInput(date, maxHour) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val w = size.width - labelW.toPx()
                            fun hourAt(x: Float) = (x / w * 24f).coerceIn(0f, maxHour)
                            val cur = range ?: (0f to maxHour)
                            val h0 = hourAt(down.position.x)
                            // The dot nearer the finger follows it; the other stays put.
                            val handle = if (abs(h0 - cur.first) <= abs(h0 - cur.second)) 0 else 1
                            Feel.tick(haptics)
                            var lastHour = h0.toInt()
                            fun move(h: Float) {
                                // A light tick each time a dot crosses a whole hour.
                                if (h.toInt() != lastHour) { lastHour = h.toInt(); Feel.tick(haptics) }
                                val c = range ?: (0f to maxHour)
                                val gap = 0.25f
                                range = if (handle == 0) h.coerceAtMost(c.second - gap).coerceAtLeast(0f) to c.second
                                else c.first to h.coerceAtLeast(c.first + gap).coerceAtMost(maxHour)
                            }
                            move(h0)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                move(hourAt(ch.position.x))
                                ch.consume()
                            }
                        }
                    }
            ) {
                val w = size.width - labelW.toPx()
                val stripH = 8.dp.toPx()
                val graphH = size.height - stripH - 14.dp.toPx()
                val top = 8.dp.toPx()
                fun x(t: Long) = ((t - day.dayStart).toFloat() / (24f * HOUR) * w).coerceIn(0f, w)
                fun xh(h: Float) = h / 24f * w
                fun y(level: Double) = top + (graphH - top) * (1f - level.toFloat() / 100f)

                for (g in listOf(100, 50, 0)) {
                    drawLine(grid, Offset(0f, y(g.toDouble())), Offset(w, y(g.toDouble())), 1f)
                    val t = measurer.measure("$g%", labelStyle)
                    drawText(t, topLeft = Offset(size.width - t.size.width, y(g.toDouble()) - t.size.height / 2f))
                }

                // Battery level as a purple area fading down.
                if (pts.size >= 2) {
                    val line = Path()
                    pts.forEachIndexed { k, p -> if (k == 0) line.moveTo(x(p.time), y(p.level.toDouble())) else line.lineTo(x(p.time), y(p.level.toDouble())) }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(x(pts.last().time), graphH)
                        lineTo(x(pts.first().time), graphH)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), accent.copy(alpha = 0f)), startY = top, endY = graphH))
                    drawPath(line, accent, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                // Pickup strip: away in the accent, phone time in the foreground colour.
                val sy = size.height - stripH
                val r = CornerRadius(stripH / 2)
                drawRoundRect(empty, Offset(0f, sy), Size(w, stripH), r)
                drawRect(away, Offset(0f, sy), Size(xh(maxHour), stripH))
                for (s in day.sessions) drawRect(phone, Offset(x(s.start), sy), Size(max(x(s.end) - x(s.start), 2f), stripH))

                // Dim what lies outside the period.
                val a = xh(startH)
                val b = xh(endH)
                val shade = bg.copy(alpha = 0.65f)
                drawRect(shade, Offset(0f, 0f), Size(a, size.height))
                drawRect(shade, Offset(b, 0f), Size(w - b, size.height))

                // The two dots, each on the battery line (or mid-graph when there's no battery data).
                for (h in listOf(startH, endH)) {
                    val px = xh(h)
                    val level = data.track.levelAt(msAt(h))
                    val py = if (level != null) y(level) else (top + graphH) / 2
                    drawLine(dotColor.copy(alpha = 0.35f), Offset(px, top), Offset(px, size.height), 1.dp.toPx())
                    drawCircle(bg, 6.5.dp.toPx(), Offset(px, py))
                    drawCircle(dotColor, 5.dp.toPx(), Offset(px, py))
                    drawCircle(accent, 2.dp.toPx(), Offset(px, py))
                }
            }
            Box(Modifier.padding(end = labelW)) { HourAxis() }
        }

        // Totals for the whole day, or the selected period.
        val a = range?.let { msAt(it.first) } ?: day.dayStart
        val b = range?.let { msAt(it.second) } ?: day.end
        var on = 0L
        for (s in day.sessions) on += max(0L, minOf(s.end, b) - maxOf(s.start, a))
        val awayMs = max(0L, (b - a) - on)
        Metrics(
            Triple(Fmt.dur(awayMs), "away", T.p.away),
            Triple(Fmt.dur(on), "on phone", null),
            Triple(if (data.track.isEmpty) "-" else Fmt.pct(data.track.drop(a, b)), "battery", null),
        )

        Section(if (range != null) "In this period" else if (day.isToday) "All of today" else "All day", "time · battery") {
            val rows = blocks(data, a, b)
            if (rows.isEmpty()) ListRow(null, "Nothing recorded here yet", null, null)
            rows.forEach { row ->
                ListRow(row.time, row.title, row.sub, row.batt.ifBlank { null }, dot = if (row.on) T.p.phone else T.p.away)
            }
        }
    }
}

private class Block(val time: String, val on: Boolean, val title: String, val sub: String, val batt: String)

private fun blocks(data: TimelineData, a: Long, b: Long): List<Block> {
    val day = data.day
    val out = ArrayList<Block>()
    val all: List<Triple<Long, Long, Session?>> =
        day.sessions.map { Triple(it.start, it.end, it) } + day.gaps().map { Triple<Long, Long, Session?>(it.start, it.end, null) }
    for ((s0, e0, sess) in all.sortedByDescending { it.first }) {
        val lo = maxOf(a, s0); val hi = minOf(b, e0)
        if (hi <= lo) continue
        val batt = if (data.track.isEmpty) "" else Fmt.pct(data.track.drop(lo, hi))
        if (sess != null) {
            val per = HashMap<String, Long>()
            for (sp in sess.apps) {
                val x = maxOf(sp.start, lo); val y = minOf(sp.end, hi)
                if (y > x) per[sp.pkg] = (per[sp.pkg] ?: 0) + (y - x)
            }
            val sub = per.entries.sortedByDescending { it.value }.take(4)
                .joinToString(" · ") { (data.labels[it.key] ?: it.key) + " " + Fmt.dur(it.value) }
            out.add(Block(Fmt.time(lo), true, "On phone " + Fmt.dur(hi - lo), sub, batt))
        } else {
            val until = if (hi >= day.end && day.isToday) "now" else Fmt.time(hi)
            out.add(Block(Fmt.time(lo), false, "Away " + Fmt.dur(hi - lo), "Until $until", batt))
        }
    }
    return out
}

