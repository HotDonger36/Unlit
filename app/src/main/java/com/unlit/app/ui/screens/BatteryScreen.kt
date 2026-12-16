package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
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
fun BatteryScreen(refresh: Int, onBack: () -> Unit, onApps: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var date by remember { mutableStateOf(today) }
    var picking by remember { mutableStateOf(false) }
    val data = rememberLoad(refresh, date) {
        val day = repo.day(date)
        Triple(day, repo.battery(day.dayStart, Days.end(date)), repo.apps(date, date))
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, _ -> date = a; picking = false })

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
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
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
            Metrics(
                Triple(Fmt.pct(apps.appsBattery), "Used by apps", null),
                Triple(Fmt.pct(apps.idleBattery), "Idle drain", null),
                Triple("%02d:%02d".format(charged / 3_600_000, charged / 60_000 % 60), "Charged", null),
            )
            Spacer(Modifier.height(12.dp))
            HDivider()
            val big = apps.apps.filter { it.label != "Lock screen and other" }.maxByOrNull { it.battery }
            if (big != null && big.battery >= 1) {
                ValueRow("Biggest drain: ${big.label}", "", "${Fmt.pct(big.battery)} in ${Fmt.dur(big.ms)}", onClick = onApps)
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
