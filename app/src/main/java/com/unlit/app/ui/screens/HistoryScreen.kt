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
import androidx.compose.material3.DatePickerDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.TextButtonU
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.components.rememberLoad
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun HistoryScreen(refresh: Int, onBack: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var mode by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val firstDay = remember { repo.db.oldest()?.let { Days.of(it) } ?: today }
    val (from, to) = when (mode) {
        0 -> today.minusDays(6) to today
        1 -> today.minusDays(29) to today
        2 -> minOf(firstDay, today.minusDays(6)) to today
        else -> custom ?: (today.minusDays(6) to today)
    }
    val length = (to.toEpochDay() - from.toEpochDay() + 1)
    val data = rememberLoad(refresh, from, to) {
        repo.days(from, to) to repo.days(from.minusDays(length), from.minusDays(1))
    }

    if (picking) RangePickerDialog(
        onDismiss = { picking = false },
        onPick = { a, b -> custom = a to b; mode = 3; picking = false },
    )

    Screen(title = "History", onBack = onBack) {
        Segmented(listOf(0 to "7 days", 1 to "30 days", 2 to "All time", 3 to "Pick"), mode) {
            if (it == 3) picking = true else mode = it
        }
        if (data == null) { Loading(); return@Screen }
        val (days, prev) = data
        val withData = days.filter { it.sessions.isNotEmpty() }
        val prevData = prev.filter { it.sessions.isNotEmpty() }
        val avg = if (withData.isEmpty()) 0L else withData.sumOf { it.phoneMs } / withData.size
        val prevAvg = if (prevData.size >= 2) prevData.sumOf { it.phoneMs } / prevData.size else null

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Fmt.dur(avg), style = T.hero, color = T.p.fg)
            Text("on your phone a day, ${Fmt.range(from, to)}", style = T.row, color = T.p.muted)
            if (prevAvg != null) {
                val d = avg - prevAvg
                Text(
                    if (abs(d) < 60_000) "Same as the period before"
                    else "${Fmt.dur(abs(d))} ${if (d < 0) "less" else "more"} than the period before",
                    style = T.mono, color = if (d <= 0) T.p.away else T.p.muted,
                )
            }
        }
        Bars(days.map { it.phoneMs }, days.map { Fmt.weekday(Days.of(it.dayStart)).take(if (days.size > 10) 1 else 3) })

        Expander("When you were on the phone") {
            Column {
                days.reversed().forEach { d ->
                    val date = Days.of(d.dayStart)
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenDay(date) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(Fmt.weekdayNum(date), style = T.mono, color = T.p.muted, modifier = Modifier.width(48.dp))
                        DayStrip(d.sessions, d.dayStart, Days.end(date), d.end, Modifier.weight(1f), height = 10.dp, showAway = false)
                        Text(if (d.sessions.isEmpty()) "-" else Fmt.dur(d.phoneMs), style = T.monoSmall, color = T.p.muted, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    }
                    HDivider()
                }
                Row(Modifier.padding(start = 58.dp, end = 62.dp, top = 6.dp)) { HourAxis() }
            }
            Note("Tap a day to open its timeline. Android keeps detailed usage for about a week; days Unlit has seen are kept here.")
        }
    }
}

@Composable
private fun Bars(values: List<Long>, labels: List<String>) {
    val fg = T.p.fg
    val bg = T.p.track
    val maxV = (values.maxOrNull() ?: 0L).coerceAtLeast(3_600_000L)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val n = values.size
            val slot = size.width / n
            val bw = (slot * 0.45f).coerceAtMost(14.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = size.height * v / maxV
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(bg.copy(alpha = 0.5f), Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 2))
                drawRoundRect(if (i == n - 1) fg else fg.copy(alpha = 0.6f), Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { Text(it, style = T.monoSmall, color = T.p.faint, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RangePickerDialog(onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val state = androidx.compose.material3.rememberDateRangePickerState()
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = T.p.menuBg),
        confirmButton = {
            TextButtonU("Show", {
                val a = state.selectedStartDateMillis
                val b = state.selectedEndDateMillis ?: a
                if (a != null && b != null) {
                    // The picker gives UTC midnight; turn it into plain dates.
                    val da = java.time.Instant.ofEpochMilli(a).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val db = java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    onPick(minOf(da, db), minOf(maxOf(da, db), Days.today()))
                } else onDismiss()
            })
        },
        dismissButton = { TextButtonU("Cancel", onDismiss, color = T.p.muted) },
    ) {
        // No "Select dates" title: the dialog's buttons already say what it does.
        androidx.compose.material3.DateRangePicker(state = state, modifier = Modifier.weight(1f), title = null)
    }
}

