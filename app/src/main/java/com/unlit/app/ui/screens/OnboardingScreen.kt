package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.unlit.app.ui.components.TextButtonU
import com.unlit.app.ui.theme.UI

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.unlit.app.TrackerApp
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.tracking.PreciseTrackingService
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.SwitchRow
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.WideButton
import com.unlit.app.ui.theme.T

/** First run: asks for usage access, the one permission the app can't work without. */
@Composable
fun OnboardingScreen(refresh: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val app = TrackerApp.instance
    val prefs = app.prefs
    val granted = remember(refresh) { app.repo.reader.hasPermission() }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    var why by remember { mutableStateOf(false) }
    fun openAccess() {
        val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setData(Uri.parse("package:" + ctx.packageName))
        runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }

    Screen {
        // Give before asking: an example day first, so you see what you get.
        ExampleDay()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("See how much of your day is yours.", style = T.screenTitle.copy(fontSize = 26.sp, lineHeight = 32.sp), color = T.p.fg)
            Text(
                "Unlit counts the time your phone stays down. To do that it needs Usage access, which Android asks for on the next screen.",
                style = T.body, color = T.p.body,
            )
        }
        // The privacy promise, in plain words.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Promise("Everything stays on this phone")
            Promise("No account, no ads")
            Promise("Delete it all from Settings at any time")
        }
        if (!granted) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WideButton("Allow Usage access", { openAccess() }, filled = true)
                TextButtonU(if (why) "Hide" else "Why does it need this?", { why = !why }, color = T.p.muted)
                if (why) Note("Android logs when the screen turns on and off and which app is open. Unlit reads that log to find your breaks. Nothing leaves your phone unless you join the friends leaderboard.")
            }
        } else {
            Section("Ready") {
                ValueRow("Usage access", "Allowed", valueColor = T.p.accent)
                SwitchRow(
                    "Precise battery tracking", "Notes every 1% change, for much better per-app battery estimates. Keeps a quiet notification.",
                    prefs.preciseBattery,
                ) {
                    prefs.updatePreciseBattery(it)
                    if (it) {
                        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        PreciseTrackingService.start(ctx)
                    } else PreciseTrackingService.stop(ctx)
                }
            }
            Note("Today fills in right away from Android's log of the last few days. Battery history starts now.")
            WideButton("Start", {
                BatterySampler.record(ctx)
                prefs.setOnboarded()
                if (Build.VERSION.SDK_INT >= 33 && prefs.nightReport) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                onDone()
            }, filled = true)
        }
    }
}

@Composable
private fun Promise(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(UI.Tick, null, tint = T.p.accent, modifier = Modifier.size(16.dp))
        Text(text, style = T.row, color = T.p.fg)
    }
}

/** A made-up day, clearly labelled, so the first screen already shows what Unlit does. */
@Composable
private fun ExampleDay() {
    val accent = T.p.accent
    val track = T.p.selected
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("EXAMPLE DAY", style = T.monoSmall.copy(letterSpacing = 0.18.em), color = T.p.muted)
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(170.dp)) {
                val st = 5.dp.toPx()
                val r = size.minDimension / 2 - st
                val tl = Offset(center.x - r, center.y - r)
                drawCircle(track, r, center, style = Stroke(st))
                drawArc(accent, -90f, 360f * 0.27f, false, tl, Size(r * 2, r * 2), style = Stroke(st, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("4h 52", style = T.hero.copy(fontSize = 30.sp), color = T.p.fg)
                Text("on the phone", style = T.rowSub, color = T.p.muted)
            }
        }
    }
}
