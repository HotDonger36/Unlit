package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Chips
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun HistoryScreen(refresh: Int, onBack: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var mode by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val (from, to) = when (mode) {
        0 -> today.minusDays(6) to today
        1 -> today.minusDays(29) to today
        else -> custom ?: (today.minusDays(6) to today)
    }
    val length = (to.toEpochDay() - from.toEpochDay() + 1)
    val data = rememberLoad(refresh, from, to) {
        repo.days(from, to) to repo.days(from.minusDays(length), from.minusDays(1))
    }

    if (picking) RangePickerDialog(
        onDismiss = { picking = false },
        onPick = { a, b -> custom = a to b; mode = 2; picking = false },
    )

    Screen(title = "History", overline = "Time on phone", onBack = onBack) {
        Chips(listOf("7 days", "30 days", "Custom"), mode) {
            if (it == 2) picking = true else mode = it
        }
        if (data == null) { Loading(); return@Screen }
        val (days, prev) = data
        val withData = days.filter { it.sessions.isNotEmpty() }
        val prevData = prev.filter { it.sessions.isNotEmpty() }
        val avg = if (withData.isEmpty()) 0L else withData.sumOf { it.phoneMs } / withData.size
        val prevAvg = if (prevData.size >= 2) prevData.sumOf { it.phoneMs } / prevData.size else null

        Card {
            Text("Daily average, ${Fmt.range(from, to)}", style = T.small, color = T.p.muted)
            Text(Fmt.dur(avg), style = T.big, color = T.p.accent)
            if (prevAvg != null) {
                val d = avg - prevAvg
                Text(
                    if (abs(d) < 60_000) "Same as the period before"
                    else "${Fmt.dur(abs(d))} ${if (d < 0) "less" else "more"} than the period before",
                    style = T.small, color = if (d <= 0) T.p.away else T.p.text2,
                )
            }
            Bars(days.map { it.phoneMs }, days.map { Fmt.weekday(Days.of(it.dayStart)).take(if (days.size > 10) 1 else 3) })
        }

        Text("When you were on the phone", style = T.h2, color = T.p.text)
        Card {
            days.reversed().forEach { d ->
                val date = Days.of(d.dayStart)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenDay(date) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(Fmt.weekdayNum(date), style = T.small, color = T.p.text2, modifier = Modifier.width(52.dp))
                    DayStrip(d.sessions, d.dayStart, Days.end(date), d.end, Modifier.weight(1f), height = 14.dp, showAway = false)
                    Text(if (d.sessions.isEmpty()) "-" else Fmt.dur(d.phoneMs), style = T.tiny, color = T.p.muted, modifier = Modifier.width(48.dp))
                }
            }
            Row(Modifier.padding(start = 62.dp, end = 58.dp)) { HourAxis() }
            Text("Tap a day to open its timeline. Android keeps detailed usage for about a week; days the app has seen are kept here.", style = T.tiny, color = T.p.muted)
        }
    }
}

@Composable
private fun Bars(values: List<Long>, labels: List<String>) {
    val accent = T.p.accent
    val bg = T.p.cardHigh
    val maxV = (values.maxOrNull() ?: 0L).coerceAtLeast(3_600_000L)
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = values.size
        val slot = size.width / n
        val bw = slot * 0.6f
        values.forEachIndexed { i, v ->
            val h = size.height * v / maxV
            val x = i * slot + (slot - bw) / 2
            drawRoundRect(bg, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 4))
            drawRoundRect(accent, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 4))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { Text(it, style = T.tiny, color = T.p.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RangePickerDialog(onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val state = androidx.compose.material3.rememberDateRangePickerState()
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val a = state.selectedStartDateMillis
                val b = state.selectedEndDateMillis ?: a
                if (a != null && b != null) {
                    // The picker gives UTC midnight; convert to local dates.
                    val da = java.time.Instant.ofEpochMilli(a).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val db = java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    onPick(minOf(da, db), minOf(maxOf(da, db), Days.today()))
                } else onDismiss()
            }) { Text("Show") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        androidx.compose.material3.DateRangePicker(state = state, modifier = Modifier.weight(1f))
    }
}

