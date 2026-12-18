package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.Legend
import com.unlit.app.ui.components.RollingText
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.IconBtn
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UI
import kotlin.math.abs

@Composable
fun NightScreen(refresh: Int, onBack: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var morning by remember { mutableStateOf(today) }
    val r = rememberLoad(refresh, morning) { repo.nightWithAverage(morning) }
    val eve = morning.minusDays(1)
    Screen(
        title = "Night report",
        onBack = onBack,
        actions = {
            IconBtn(UI.Left, "Earlier night", { morning = morning.minusDays(1) })
            IconBtn(UI.Right, "Later night", { if (morning < today) morning = morning.plusDays(1) }, enabled = morning < today)
        },
    ) {
        if (r == null) { Loading(); return@Screen }
        val free = r.freeNight
        val sleep = r.sleep

        // Moon, label, the one number.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Moon(T.p.accent)
            Spacer(Modifier.height(10.dp))
            Text(
                (if (morning == today) "Last sleep" else "Sleep ending ${Fmt.longDate(morning)}").uppercase(),
                style = T.monoSmall.copy(letterSpacing = 0.14.em), color = T.p.muted,
            )
            RollingText(free?.let { Fmt.dur(it.ms) } ?: "-", T.hero.copy(fontSize = 56.sp), T.p.fg)
            Text("without your phone", style = T.row, color = T.p.muted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val a = r.windowStart; val b = maxOf(r.windowEnd, a + 3_600_000L)
            DayStrip(r.sessions, a, b, minOf(System.currentTimeMillis(), b), height = 30.dp)
            HourAxis((0..4).map { Fmt.time(a + (b - a) * it / 4) })
            Legend("phone down" to T.p.away, "picked up" to T.p.phone)
        }
        Column {
            HDivider()
            ValueRow("Total sleep", sleep?.let { Fmt.dur(it.ms) } ?: "-", "From put down to first pickup")
            ValueRow("Put down", sleep?.let { Fmt.time(it.start) } ?: "-")
            val checks = r.sessions.filter { sleep != null && it.start >= sleep.start && it.start < sleep.end }
            ValueRow(
                "Picked up in the night",
                if (checks.size == 1) "1 time" else "${checks.size} times",
                checks.firstOrNull()?.let { "${Fmt.time(it.start)}, for ${Fmt.dur(it.ms)}" + if (checks.size > 1) " and more" else "" },
            )
            ValueRow("First pickup", sleep?.let { if (it.ongoing) "-" else Fmt.time(it.end) } ?: "-")
        }
        val avg = r.avgFreeNightMs
        if (free != null && avg != null) {
            val d = free.ms - avg
            Text(
                buildAnnotatedString {
                    append("That is ")
                    withStyle(SpanStyle(color = T.p.accent)) { append(Fmt.dur(abs(d)) + if (d >= 0) " more" else " less") }
                    append(" than your usual sleep.")
                },
                style = T.body.copy(fontSize = 16.sp), color = T.p.body,
            )
        }
        Expander {
            Column {
                if (avg != null) ValueRow("Your usual sleep", Fmt.dur(avg), "Longest stretch, average of the last week")
                ValueRow(
                    "On phone before sleep", Fmt.dur(r.lateMs),
                    r.lateTopApp?.let { "Mostly $it" } ?: "In the 2 hours before you put it down",
                )
                ValueRow("Pickups in between", r.nightPickups.toString(), "Quick checks while you slept")
            }
            Note(if (TrackerApp.instance.prefs.sleepAuto) "Unlit finds your sleep from your phone, not the clock: the longest stretch of 3 hours or more it lay untouched, any time of day. Quick checks under 5 minutes stay part of the same sleep. You can set your own sleep hours in Settings." else "Using the sleep hours you set in Settings. The longest stretch is the longest time inside them you didn't touch the phone.")
        }
    }
}

/** The night icon: a thin crescent, drawn with room around it so no edge is cut off. */
@Composable
private fun Moon(color: Color) {
    val path = remember { PathParser().parsePathString("M62 30a26 26 0 1 0 0 48a20 20 0 1 1 0-48z").toPath() }
    Canvas(Modifier.size(64.dp)) {
        // The crescent spans x 26..82, y 30..78 on the design grid; frame it in 20..88 with margin for the stroke.
        val scale = size.minDimension / 68f
        withTransform({
            translate(-20f * scale, -20f * scale)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawPath(path, color, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
        }
    }
}
