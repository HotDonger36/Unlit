package com.unlit.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.unlit.app.BuildConfig
import com.unlit.app.TrackerApp
import com.unlit.app.data.ACCENTS
import com.unlit.app.data.BACKGROUNDS
import com.unlit.app.net.Leaderboard
import com.unlit.app.tracking.PreciseTrackingService
import com.unlit.app.tracking.Scheduler
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.theme.T

@Composable
fun SettingsScreen(onBack: () -> Unit, onLeaderboard: () -> Unit) {
    val ctx = LocalContext.current
    val app = TrackerApp.instance
    val prefs = app.prefs
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var optIn by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    if (optIn) OptInDialog(onDismiss = { optIn = false }, onJoined = { optIn = false; onLeaderboard() })

    Screen(title = "Settings", onBack = onBack) {
        Text("Appearance", style = T.h2, color = T.p.text)
        Card {
            Text("Accent colour", style = T.small, color = T.p.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENTS.forEach { a ->
                    val on = a.name == prefs.accent
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .border(2.dp, if (on) T.p.text else Color.Transparent, CircleShape)
                            .padding(5.dp).clip(CircleShape).background(Color(a.argb))
                            .clickable(role = Role.RadioButton, onClickLabel = a.name) { prefs.updateAccent(a.name) }
                    )
                }
            }
            Text("Background", style = T.small, color = T.p.muted, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BACKGROUNDS.forEach { b ->
                    val on = b.name == prefs.background
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(Color(b.bg))
                            .border(if (on) 2.dp else 1.dp, if (on) T.p.accent else T.p.border, RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) { prefs.updateBackground(b.name) }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 18.dp).clip(RoundedCornerShape(4.dp)).background(Color(b.card)))
                        Text(b.name, style = T.tiny, color = T.p.text2, maxLines = 1)
                    }
                }
            }
        }

        Text("Tracking", style = T.h2, color = T.p.text)
        Card {
            ToggleRow("Night report", "A summary of your night each morning", prefs.nightReport) {
                prefs.updateNightReport(it)
                if (it) askNotifications()
                Scheduler.scheduleNightReport(ctx)
            }
            if (prefs.nightReport) {
                val m = prefs.nightReportMinutes
                ValueRow("Report time", "%02d:%02d".format(m / 60, m % 60)) {
                    TimePickerDialog(ctx, { _, h, min ->
                        prefs.updateNightReportMinutes(h * 60 + min)
                        Scheduler.scheduleNightReport(ctx)
                    }, m / 60, m % 60, true).show()
                }
            }
            ToggleRow(
                "Precise battery tracking",
                "Records every 1% change for sharper per-app estimates. Shows a small notification.",
                prefs.preciseBattery,
            ) {
                prefs.updatePreciseBattery(it)
                if (it) { askNotifications(); PreciseTrackingService.start(ctx) } else PreciseTrackingService.stop(ctx)
            }
            ValueRow("Usage access", if (app.repo.reader.hasPermission()) "Allowed" else "Not allowed") {
                ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }

        Text("About", style = T.h2, color = T.p.text)
        Card {
            ValueRow("Privacy", "Data stays on phone", null)
            if (prefs.leaderboardJoined) ValueRow("Friends leaderboard", "Open", onLeaderboard)
            ValueRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") {
                val now = System.currentTimeMillis()
                taps = if (now - lastTap < 1500) taps + 1 else 1
                lastTap = now
                if (taps >= 7) {
                    taps = 0
                    if (prefs.leaderboardJoined) onLeaderboard() else optIn = true
                }
            }
            if (taps in 3..6) {
                Text("${7 - taps} more…", style = T.tiny, color = T.p.muted)
            }
        }
        Text(
            "Your usage data never leaves this phone. The friends leaderboard is off unless you find it and opt in.",
            style = T.tiny, color = T.p.muted,
        )
    }
}

@Composable
private fun ToggleRow(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!value) }.heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = T.body, color = T.p.text)
            if (sub != null) Text(sub, style = T.small, color = T.p.muted)
        }
        Switch(
            checked = value, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = T.p.accent, checkedThumbColor = Color(0xFF111111)),
        )
    }
}

@Composable
private fun ValueRow(title: String, value: String, onClick: (() -> Unit)?) {
    var m = Modifier.fillMaxWidth()
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = T.body, color = T.p.text, modifier = Modifier.weight(1f))
        Text(value, style = T.body, color = T.p.muted)
    }
}

@Composable
private fun OptInDialog(onDismiss: () -> Unit, onJoined: () -> Unit) {
    val prefs = TrackerApp.instance.prefs
    var nick by remember { mutableStateOf(prefs.nickname) }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = T.p.card,
        title = { Text("You found the secret leaderboard", style = T.h2, color = T.p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Join to compare daily phone time with friends who also opted in. Only your nickname, total phone time and most used app are shared. You can leave at any time.",
                    style = T.small, color = T.p.text2,
                )
                if (!Leaderboard.configured) {
                    Text("The leaderboard server isn't set up in this build yet (see backend/README.md).", style = T.small, color = T.p.accent)
                }
                OutlinedTextField(nick, { nick = it.take(20) }, label = { Text("Nickname") }, singleLine = true)
                OutlinedTextField(code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) }, label = { Text("Friend's group code (optional)") }, singleLine = true)
                Text("Leave the code empty to start a new group and invite friends.", style = T.tiny, color = T.p.muted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = nick.isNotBlank(),
                onClick = {
                    prefs.joinLeaderboard(nick.trim(), if (code.length == 6) code else Leaderboard.newGroupCode())
                    onJoined()
                },
            ) { Text("Opt in and show leaderboard", color = T.p.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now", color = T.p.text2) } },
    )
}
