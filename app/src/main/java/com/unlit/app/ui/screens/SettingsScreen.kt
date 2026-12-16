package com.unlit.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.unlit.app.BuildConfig
import com.unlit.app.R
import com.unlit.app.TrackerApp
import com.unlit.app.data.TextSize
import com.unlit.app.data.ThemeMode
import com.unlit.app.net.Leaderboard
import com.unlit.app.tracking.PreciseTrackingService
import com.unlit.app.tracking.Scheduler
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.OptionDialog
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.SwatchRow
import com.unlit.app.ui.components.SwitchRow
import com.unlit.app.ui.components.TextButtonU
import com.unlit.app.ui.components.UDialog
import com.unlit.app.ui.components.UField
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.theme.T

@Composable
fun SettingsScreen(onBack: () -> Unit, onLeaderboard: () -> Unit) {
    val ctx = LocalContext.current
    val app = TrackerApp.instance
    val prefs = app.prefs
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var optIn by remember { mutableStateOf(false) }
    var sizeDialog by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    if (optIn) OptInDialog(onDismiss = { optIn = false }, onJoined = { optIn = false; onLeaderboard() })
    if (sleepDialog) OptionDialog(
        "Sleep time", listOf(true to "Automatic", false to "Set my hours"), prefs.sleepAuto,
        { prefs.updateSleepAuto(it) }, { sleepDialog = false },
    )
    if (sizeDialog) OptionDialog("Text size", TextSize.entries.map { it to it.label }, prefs.textSize, { prefs.updateTextSize(it) }, { sizeDialog = false })

    Screen(title = "Settings", onBack = onBack) {
        Section("Appearance") {
            Column(Modifier.padding(top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Theme", style = T.row, color = T.p.fg)
                Segmented(ThemeMode.entries.map { it to it.label }, prefs.themeMode) { prefs.updateThemeMode(it) }
            }
            HDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Accent colour", style = T.row, color = T.p.fg, modifier = Modifier.weight(1f))
                SwatchRow(prefs.accent) { prefs.updateAccent(it) }
            }
            HDivider()
            ValueRow("Text size", prefs.textSize.label, onClick = { sizeDialog = true })
        }

        Section("Tracking") {
            SwitchRow("Night report", "A short summary about 30 minutes after you wake up, whenever you sleep", prefs.nightReport) {
                prefs.updateNightReport(it)
                if (it) askNotifications()
                Scheduler.scheduleNightReport(ctx)
            }
            fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
            ValueRow(
                "Sleep time",
                if (prefs.sleepAuto) "Automatic" else "${hm(prefs.sleepFrom)} to ${hm(prefs.sleepTo)}",
                if (prefs.sleepAuto) "Your longest phone-down stretch, any time of day" else "Your own sleep hours",
                onClick = { sleepDialog = true },
            )
            if (!prefs.sleepAuto) {
                ValueRow("Sleep from", hm(prefs.sleepFrom), onClick = {
                    TimePickerDialog(ctx, { _, h, min -> prefs.updateSleepFrom(h * 60 + min) }, prefs.sleepFrom / 60, prefs.sleepFrom % 60, true).show()
                })
                ValueRow("Sleep until", hm(prefs.sleepTo), onClick = {
                    TimePickerDialog(ctx, { _, h, min -> prefs.updateSleepTo(h * 60 + min) }, prefs.sleepTo / 60, prefs.sleepTo % 60, true).show()
                })
            }
            SwitchRow("Precise battery tracking", "Notes every 1% change for sharper per-app estimates. Keeps a quiet notification.", prefs.preciseBattery) {
                prefs.updatePreciseBattery(it)
                if (it) { askNotifications(); PreciseTrackingService.start(ctx) } else PreciseTrackingService.stop(ctx)
            }
            ValueRow("Usage access", if (app.repo.reader.hasPermission()) "Allowed" else "Off", onClick = {
                ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            })
        }

        Section("Privacy and about") {
            ValueRow("Your data", "On this phone")
            if (prefs.leaderboardJoined) ValueRow("Friends leaderboard", "", onClick = onLeaderboard)
            // About: icon, name and version. Tap the version 7 times for the secret leaderboard.
            Row(
                Modifier.fillMaxWidth().clickable {
                    val now = System.currentTimeMillis()
                    taps = if (now - lastTap < 1500) taps + 1 else 1
                    lastTap = now
                    if (taps >= 7) {
                        taps = 0
                        if (prefs.leaderboardJoined) onLeaderboard() else optIn = true
                    }
                }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, modifier = Modifier.size(64.dp))
                }
                Text("Unlit", style = T.rowTitle, color = T.p.fg, modifier = Modifier.weight(1f))
                Text(if (taps in 3..6) "${7 - taps} more" else BuildConfig.VERSION_NAME, style = T.monoValue, color = T.p.muted)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OptInDialog(onDismiss: () -> Unit, onJoined: () -> Unit) {
    val prefs = TrackerApp.instance.prefs
    var nick by remember { mutableStateOf(prefs.nickname) }
    var code by remember { mutableStateOf("") }
    UDialog(onDismiss, "You found the secret leaderboard") {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Compare daily phone time with friends who also opted in. Only your nickname, total phone time and most used app are shared. Leave any time.",
                style = T.rowSub, color = T.p.body,
            )
            if (!Leaderboard.configured) Note("The leaderboard server isn't set up in this build yet (see backend/README.md).")
            UField(nick, { nick = it.take(20) }, "Nickname")
            UField(code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) }, "Friend's group code (optional)")
            Note("Leave the code empty to start a new group and invite friends.")
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButtonU("Not now", onDismiss, color = T.p.muted)
            TextButtonU("Opt in", {
                prefs.joinLeaderboard(nick.trim(), if (code.length == 6) code else Leaderboard.newGroupCode())
                onJoined()
            }, enabled = nick.isNotBlank())
        }
    }
}
