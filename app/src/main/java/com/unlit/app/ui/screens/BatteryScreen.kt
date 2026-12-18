package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.unlit.app.ui.components.Feel
import com.unlit.app.ui.components.TextButtonU
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Legend
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T

@Composable
fun BatteryScreen(refresh: Int, onBack: (() -> Unit)?, onApps: (java.time.LocalDate) -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var date by remember { mutableStateOf(today) }
    var picking by remember { mutableStateOf(false) }
    val data = rememberLoad(refresh, date) {
        val day = repo.day(date)
        Triple(day, repo.battery(day.dayStart, Days.end(date)), repo.apps(date, date))
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, _ -> date = a; picking = false })
    // Two dots on the graph mark a period to measure, as on the Timeline. None picked: the whole day.
    var range by remember(date) { mutableStateOf<Pair<Float, Float>?>(null) }
    val haptics = LocalHapticFeedback.current

    Screen(title = "Battery", onBack = onBack) {
        Text(Fmt.longDate(date), style = T.mono, color = T.p.muted)
        val sel = when (date) { today -> 0; today.minusDays(1) -> 1; else -> 2 }
        Segmented(listOf(0 to "Today", 1 to "Yesterday", 2 to "Pick a day"), sel) {
            when (it) { 0 -> date = today; 1 -> date = today.minusDays(1); else -> picking = true }
        }
        if (data == null) { Loading(); return@Screen }
        val (day, track, apps) = data
        val dayEnd = Days.end(date)
        val pts = track.points(day.dayStart, day.end)
        if (pts.size < 2) {
            Text("Not enough battery data for this day yet.", style = T.row, color = T.p.fg)
            Note("Unlit notes the level every 15 minutes, or at every 1% with precise tracking on. Check back in a few hours.")
            return@Screen
        }
        val now = pts.last()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(if (day.isToday) "Battery now" else "End of day", style = T.rowSub, color = T.p.muted)
                Text("${now.level}%", style = T.hero, color = T.p.fg)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (day.isToday) "Lowest today" else "Lowest", style = T.rowSub, color = T.p.muted)
                Text("${pts.minOf { it.level }}%", style = T.number, color = T.p.fg)
            }
        }
        val phone = T.p.phone
        val charging = T.p.charging
        val line = T.p.accent
        val grid = T.p.divider
        val labelStyle = T.monoSmall
        val labelColor = T.p.faint
        val measurer = rememberTextMeasurer()
        val chargeSpans = track.chargingSpans(day.dayStart, day.end)
        val maxHour = if (day.isToday) Days.hourOf(date, day.end) else 24f
        fun msAt(h: Float) = day.dayStart + (h * 3_600_000L).toLong()
        val (startH, endH) = range ?: (0f to maxHour)
        val dotColor = T.p.fg
        val bg = T.p.bg
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val la = track.levelAt(msAt(startH))
                val lb = track.levelAt(msAt(endH))
                val change = if (la != null && lb != null) (lb - la).roundToInt() else null
                Text(
                    "${Fmt.time(msAt(startH))} to ${if (day.isToday && endH >= maxHour - 0.01f) "now" else Fmt.time(msAt(endH))}" +
                        (change?.let { " · ${if (it > 0) "+" else ""}$it%" } ?: ""),
                    style = T.number, color = T.p.fg,
                )
                Text("Drag either dot to measure a period", style = T.rowSub, color = T.p.muted)
            }
            if (range != null) TextButtonU("Whole day", { range = null })
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(
                Modifier.fillMaxWidth().height(180.dp).pointerInput(date, maxHour) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val w = size.width - 34.dp.toPx()
                        fun hourAt(x: Float) = (x / w * 24f).coerceIn(0f, maxHour)
                        val cur = range ?: (0f to maxHour)
                        val h0 = hourAt(down.position.x)
                        // The dot nearer the finger follows it; the other stays put.
                        val handle = if (abs(h0 - cur.first) <= abs(h0 - cur.second)) 0 else 1
                        Feel.tick(haptics)
                        var lastHour = h0.toInt()
                        fun move(h: Float) {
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
                val labelW = 34.dp.toPx()
                val w = size.width - labelW
                val h = size.height
                val span = (dayEnd - day.dayStart).toFloat()
                fun x(t: Long) = ((t - day.dayStart) / span * w).coerceIn(0f, w)
                fun y(l: Int) = h - h * l / 100f
                for (g in listOf(0, 50, 100)) {
                    drawLine(grid, Offset(0f, y(g)), Offset(w, y(g)), 1f)
                    val t = measurer.measure("$g%", labelStyle.copy(color = labelColor))
                    drawText(t, topLeft = Offset(size.width - t.size.width, (y(g) - t.size.height / 2f).coerceIn(0f, h - t.size.height)))
                }
                // On-phone stretches as faint columns behind the line.
                for (s in day.sessions) drawRect(phone.copy(alpha = 0.10f), Offset(x(s.start), 0f), Size(maxOf(x(s.end) - x(s.start), 1.5f), h))
                val path = Path()
                pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.time), y(p.level)) else path.lineTo(x(p.time), y(p.level)) }
                val fill = Path().apply {
                    addPath(path)
                    lineTo(x(now.time), h)
                    lineTo(x(pts.first().time), h)
                    close()
                }
                drawPath(fill, line.copy(alpha = 0.12f))
                drawPath(path, line, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(line, 3.5.dp.toPx(), Offset(x(now.time), y(now.level)))
                // Dim outside the period, then the two small dots on the line.
                val xa = startH / 24f * w
                val xb = endH / 24f * w
                if (range != null) {
                    val shade = bg.copy(alpha = 0.65f)
                    drawRect(shade, Offset(0f, 0f), Size(xa, h))
                    drawRect(shade, Offset(xb, 0f), Size(w - xb, h))
                }
                for (hr in listOf(startH, endH)) {
                    val px = hr / 24f * w
                    val lv = track.levelAt(msAt(hr))
                    val py = if (lv != null) h - h * lv.toFloat() / 100f else h / 2
                    drawLine(dotColor.copy(alpha = 0.35f), Offset(px, 0f), Offset(px, h), 1.dp.toPx())
                    drawCircle(bg, 6.5.dp.toPx(), Offset(px, py))
                    drawCircle(dotColor, 5.dp.toPx(), Offset(px, py))
                    drawCircle(line, 2.dp.toPx(), Offset(px, py))
                }
            }
            // Charging marks under the graph.
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                val w = size.width - 34.dp.toPx()
                val span = (dayEnd - day.dayStart).toFloat()
                fun x(t: Long) = ((t - day.dayStart) / span * w).coerceIn(0f, w)
                for ((a, b) in chargeSpans) drawRect(charging, Offset(x(a), 0f), Size(maxOf(x(b) - x(a), 2f), size.height))
            }
            Box(Modifier.padding(end = 34.dp)) { HourAxis() }
            Legend("Level" to T.p.accent, "On phone" to T.p.phone, "Charging" to T.p.charging)
        }
        val charged = chargeSpans.sumOf { (a, b) -> b - a }
        Column {
            HDivider()
            // Same space above and below, so the figures sit in the middle of their band.
            Box(Modifier.padding(vertical = 14.dp)) {
                Metrics(
                    Triple(Fmt.pct(apps.appsBattery), "Used by apps", null),
                    Triple(Fmt.pct(apps.idleBattery), "Idle drain", null),
                    Triple("%02d:%02d".format(charged / 3_600_000, charged / 60_000 % 60), "Charged", null),
                )
            }
            HDivider()
            val big = apps.apps.filter { it.label != "Lock screen and other" }.maxByOrNull { it.battery }
            if (big != null && big.battery >= 1) {
                ValueRow("Biggest drain: ${big.label}", "", "${Fmt.pct(big.battery)} in ${Fmt.dur(big.ms)}", onClick = { onApps(date) })
            }
        }
        if (chargeSpans.isNotEmpty()) Expander("Charging times") {
            Column {
                chargeSpans.forEach { (a, b) ->
                    ValueRow("Charging", "${Fmt.time(a)} to ${if (b >= System.currentTimeMillis() - 60_000) "now" else Fmt.time(b)}")
                }
            }
        }
    }
}
