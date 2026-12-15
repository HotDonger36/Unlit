package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.AppStat
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Repository
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.ui.components.AppIcon
import com.unlit.app.ui.components.Expander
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
fun AppsScreen(refresh: Int, onBattery: () -> Unit) {
    val app = TrackerApp.instance
    val repo = app.repo
    val today = Days.today()
    var mode by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val (from, to) = when (mode) {
        0 -> today to today
        1 -> today.minusDays(6) to today
        2 -> today.minusDays(29) to today
        else -> custom ?: (today to today)
    }
    val data = rememberLoad(refresh, from, to) {
        val now = System.currentTimeMillis()
        val unplug = repo.battery(Days.start(today.minusDays(2)), now).lastUnplug(now)
        Triple(repo.apps(from, to), BatterySampler.read(app), unplug)
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, b -> custom = a to b; mode = 3; picking = false })
    val days = to.toEpochDay() - from.toEpochDay() + 1

    Screen(title = "Apps") {
        Segmented(listOf(0 to "Today", 1 to "7 days", 2 to "30 days", 3 to "Custom"), mode) { if (it == 3) picking = true else mode = it }
        if (data == null) { Loading(); return@Screen }
        val (sum, now, unplug) = data

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Fmt.dur(if (days > 1) sum.phoneMs / days else sum.phoneMs), style = T.hero, color = T.p.fg)
            Text(
                if (days > 1) "on your phone a day, ${Fmt.range(from, to)}" else "on your phone today",
                style = T.row, color = T.p.muted,
            )
        }

        val top = sum.apps.firstOrNull()?.ms ?: 1L
        val shown = sum.apps.take(5)
        val rest = sum.apps.drop(5)
        Section("Most used") {
            if (sum.apps.isEmpty()) ListRow(null, "No app use recorded yet", null, null)
            shown.forEach { AppLine(it, top) }
        }

        Expander("Battery and all apps") {
            Column {
                ValueRow("Battery used by apps", Fmt.pct(sum.appsBattery), if (days > 1) "Estimated · ${Fmt.pct(sum.appsBattery / days)} a day" else "Estimated")
                ValueRow("Idle drain", Fmt.pct(sum.idleBattery), "While the phone was down")
                ValueRow(
                    "Battery now", now?.let { "${it.level}%" } ?: "-",
                    when {
                        now?.charging == true -> "Charging"
                        unplug != null -> "Off the charger since ${Fmt.time(unplug)}"
                        else -> null
                    },
                    onClick = onBattery,
                )
            }
            if (rest.isNotEmpty()) Section("Everything else") { rest.forEach { AppLine(it, top) } }
            Note(
                "Android doesn't share real battery use per app, so Unlit estimates it from how much the charge dropped while each app was open. " +
                    "Precise battery tracking in Settings makes this sharper.",
            )
        }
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
