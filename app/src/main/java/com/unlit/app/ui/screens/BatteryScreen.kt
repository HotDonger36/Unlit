package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Expander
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
fun BatteryScreen(refresh: Int, onBack: () -> Unit) {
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
        Metrics(
            Triple("${pts.last().level}%", if (day.isToday) "now" else "end of day", null),
            Triple("${pts.minOf { it.level }}%", "lowest", null),
            Triple(Fmt.pct(apps.appsBattery), "used on phone", null),
        )
        val phone = T.p.phone
        val charging = T.p.charging
        val line = T.p.accent
        val grid = T.p.divider
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                val w = size.width; val h = size.height
                val span = (dayEnd - day.dayStart).toFloat()
                fun x(t: Long) = ((t - day.dayStart) / span * w).coerceIn(0f, w)
                fun y(l: Int) = h - h * l / 100f
                for (g in listOf(0, 50, 100)) drawLine(grid, Offset(0f, y(g)), Offset(w, y(g)), 1f)
                for (s in day.sessions) drawRect(phone.copy(alpha = 0.12f), Offset(x(s.start), 0f), Size(maxOf(x(s.end) - x(s.start), 1.5f), h))
                for ((a, b) in track.chargingSpans(day.dayStart, day.end)) drawRect(charging.copy(alpha = 0.18f), Offset(x(a), 0f), Size(x(b) - x(a), h))
                val path = Path()
                pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.time), y(p.level)) else path.lineTo(x(p.time), y(p.level)) }
                drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            HourAxis()
            Legend("Level" to T.p.accent, "On phone" to T.p.phone, "Charging" to T.p.charging)
        }
        Expander {
            Column {
                ValueRow("Used while on phone", Fmt.pct(apps.appsBattery), "Estimated")
                ValueRow("Idle drain", Fmt.pct(apps.idleBattery), "While the phone was down")
                track.chargingSpans(day.dayStart, day.end).forEach { (a, b) ->
                    ValueRow("Charging", "${Fmt.time(a)} to ${if (b >= System.currentTimeMillis() - 60_000) "now" else Fmt.time(b)}")
                }
                val big = apps.apps.filter { it.label != "Lock screen and other" }.maxByOrNull { it.battery }
                if (big != null && big.battery >= 1) ValueRow("Biggest drain", Fmt.pct(big.battery), "${big.label}, ${Fmt.dur(big.ms)} open")
            }
        }
    }
}
