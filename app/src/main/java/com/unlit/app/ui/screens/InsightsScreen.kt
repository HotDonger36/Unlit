package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.WeeklyInsight
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(refresh: Int, onBack: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val w = rememberLoad(refresh) { repo.weekly() }
    Screen(title = "This week", onBack = onBack) {
        if (w == null) { Loading(); return@Screen }
        Text("Week of ${Fmt.range(Days.of(w.from), Days.of(w.to))}", style = T.mono, color = T.p.muted)
        if (w.totalPickups == 0) {
            Text("Your first weekly summary arrives after a full day of data.", style = T.row, color = T.p.fg)
            return@Screen
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            plainWords(w).forEach { Text(it, style = T.body, color = T.p.body) }
        }
        val prev = w.prevPickupsPerDay
        val d = prev?.let { (it - w.pickupsPerDay).roundToInt() }
        Metrics(
            Triple(Fmt.dur(w.avgPhoneMs), "on phone a day", null),
            Triple(w.pickupsPerDay.roundToInt().toString(), when {
                d == null -> "pickups a day"
                d > 0 -> "pickups a day, $d fewer"
                d < 0 -> "pickups a day, ${abs(d)} more"
                else -> "pickups a day"
            }, null),
            Triple(w.avgFreeNightMs?.let { Fmt.dur(it) } ?: "-", "phone-free nights", T.p.away),
        )
        if (w.firstApps.isNotEmpty()) {
            Expander("First app after a pickup") {
                Section("Out of ${w.totalPickups} pickups") {
                    w.firstApps.forEachIndexed { i, f ->
                        ListRow("${i + 1}", f.label, null, "${(f.share * 100).roundToInt()}%", bar = f.share.toFloat())
                    }
                }
                val top = w.firstApps.firstOrNull()
                val q = w.quickReturnShare
                if (top != null && top.label != "Other" && q != null) {
                    Note("${top.label} pulls you back most. ${(q * 10).roundToInt()} of 10 of those pickups last under 2 min.")
                }
            }
        }
    }
}

private fun plainWords(w: WeeklyInsight): List<String> {
    val out = ArrayList<String>()
    val prev = w.prevAvgPhoneMs
    if (prev != null) {
        val d = w.avgPhoneMs - prev
        out.add(
            if (abs(d) < 5 * 60_000) "You spent about as long on your phone as last week, ${Fmt.dur(w.avgPhoneMs)} a day."
            else "You spent ${Fmt.dur(abs(d))} a day ${if (d < 0) "less" else "more"} on your phone than last week."
        )
    } else {
        out.add("You spent ${Fmt.dur(w.avgPhoneMs)} a day on your phone.")
    }
    w.heaviestDay?.let {
        val late = if (w.heaviestLateShare >= 0.35) ", mostly late at night" else ""
        out.add("${Fmt.weekdayLong(Days.of(it))} was your heaviest day$late.")
    }
    w.chargeTip?.let { out.add(it) }
    return out
}
