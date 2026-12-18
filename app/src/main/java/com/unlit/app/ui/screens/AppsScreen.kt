package com.unlit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.AppStat
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Repository
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.ui.components.AppIcon
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate

@Composable
fun AppsScreen(refresh: Int, onBattery: () -> Unit, day: LocalDate? = null, onBack: (() -> Unit)? = null) {
    val app = TrackerApp.instance
    val repo = app.repo
    val today = Days.today()
    // Opened for one day (from Battery's biggest drain): show that day.
    var mode by remember { mutableIntStateOf(if (day != null) 4 else 0) }
    var custom by remember { mutableStateOf(day?.let { it to it }) }
    val firstDay = remember { repo.db.oldest()?.let { Days.of(it) } ?: today }
    var picking by remember { mutableStateOf(false) }
    val (from, to) = when (mode) {
        0 -> today to today
        1 -> today.minusDays(6) to today
        2 -> today.minusDays(29) to today
        3 -> minOf(firstDay, today) to today
        else -> custom ?: (today to today)
    }
    val data = rememberLoad(refresh, from, to) {
        val now = System.currentTimeMillis()
        val unplug = repo.battery(Days.start(today.minusDays(2)), now).lastUnplug(now)
        Triple(repo.apps(from, to), BatterySampler.read(app), unplug)
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, b -> custom = a to b; mode = 4; picking = false })
    val days = to.toEpochDay() - from.toEpochDay() + 1

    Screen(title = "Apps", onBack = onBack) {
        Segmented(listOf(0 to "Today", 1 to "Week", 2 to "Month", 3 to "All", 4 to "Pick"), mode) { if (it == 4) picking = true else mode = it }
        if (data == null) { Loading(); return@Screen }
        val (sum, now, unplug) = data

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Fmt.dur(if (days > 1) sum.phoneMs / days else sum.phoneMs), style = T.hero, color = T.p.fg)
            Text(
                when {
                    mode == 3 -> "on your phone a day, since ${Fmt.dayMonth(from)}"
                    days > 1 -> "on your phone a day, ${Fmt.range(from, to)}"
                    from == today -> "on your phone today"
                    else -> "on your phone, ${Fmt.longDate(from)}"
                },
                style = T.row, color = T.p.muted,
            )
        }

        // Battery at a glance: what apps used, and where the charge is now.
        Column {
            HDivider()
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Glance(
                    Fmt.pct(sum.appsBattery), "Battery used by apps",
                    if (days > 1) "Estimated · ${Fmt.pct(sum.appsBattery / days)} a day" else "Estimated",
                    Modifier.weight(1f), null,
                )
                Box(Modifier.width(1.dp).fillMaxHeight().background(T.p.divider))
                Glance(
                    now?.let { "${it.level}%" } ?: "-", "Battery now",
                    when {
                        now?.charging == true -> "Charging"
                        unplug != null -> "Off charger ${Fmt.time(unplug)}"
                        else -> null
                    },
                    Modifier.weight(1f).padding(start = 16.dp), onBattery,
                )
            }
            HDivider()
        }

        val top = sum.apps.firstOrNull()?.ms ?: 1L
        val shown = sum.apps.take(5)
        val rest = sum.apps.drop(5)
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("MOST USED", style = T.section, color = T.p.muted, modifier = Modifier.weight(1f))
                Text(
                    "Battery chart", style = T.monoSmall, color = T.p.accent,
                    modifier = Modifier.clickable(onClick = onBattery).padding(vertical = 4.dp),
                )
            }
            HDivider()
            if (sum.apps.isEmpty()) ListRow(null, "No app use recorded yet", null, null)
            shown.forEach { AppLine(it, top) }
            if (rest.isNotEmpty()) {
                AppLine(
                    AppStat(Repository.OTHER, "Other (${rest.size} apps)", rest.sumOf { it.ms }, rest.sumOf { it.battery }),
                    top,
                )
            }
        }
        Note("Battery per app is estimated from the charge level during each session.")

        Expander("More detail") {
            Column {
                ValueRow("Idle drain", Fmt.pct(sum.idleBattery), "While the phone was down")
            }
            if (rest.isNotEmpty()) Section("Every other app") { rest.forEach { AppLine(it, top) } }
            Note(
                "Android doesn't share real battery use per app, so Unlit estimates it from how much the charge dropped while each app was open. " +
                    "Precise battery tracking in Settings makes this sharper.",
            )
        }
    }
}

@Composable
private fun Glance(value: String, label: String, sub: String?, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = T.rowSub, color = T.p.muted, maxLines = 1)
        Text(value, style = T.number, color = T.p.fg, maxLines = 1)
        if (sub != null) Text(sub, style = T.rowSub, color = T.p.faint, maxLines = 1)
    }
}

@Composable
private fun AppLine(a: AppStat, top: Long) {
    val pkg = if (a.pkg == Repository.OTHER) null else a.pkg
    ListRow(
        leading = null, title = a.label,
        sub = "${Fmt.pct(a.battery)} battery",
        trailing = Fmt.dur(a.ms),
        icon = { AppIcon(pkg, a.label) },
        bar = a.ms.toFloat() / top,
    )
}
