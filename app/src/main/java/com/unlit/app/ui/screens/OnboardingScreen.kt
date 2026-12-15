package com.unlit.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.tracking.PreciseTrackingService
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.theme.T

/** First run: asks for usage access, the one permission the app can't work without. */
@Composable
fun OnboardingScreen(refresh: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val app = TrackerApp.instance
    val prefs = app.prefs
    val granted = remember(refresh) { app.repo.reader.hasPermission() }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Screen(title = "Welcome to Unlit", overline = "Time away from your phone") {
        Text(
            "Unlit shows how long you stay away from your phone, when you put it down and pick it up, which apps you use and roughly how much battery they take.",
            style = T.body, color = T.p.text2,
        )
        Card {
            Text("1. Allow usage access", style = T.h2, color = T.p.text)
            Text(
                "Android keeps a log of when the screen turns on and off and which app is open. Unlit needs your OK to read it. Nothing leaves your phone.",
                style = T.small, color = T.p.muted,
            )
            if (granted) {
                Text("Allowed", style = T.label, color = T.p.away)
            } else {
                Button(
                    onClick = {
                        val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        // Some phones can open the page for this app directly.
                        i.data = Uri.parse("package:" + ctx.packageName)
                        runCatching { ctx.startActivity(i) }.onFailure {
                            ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = T.p.accent, contentColor = Color(0xFF111111)),
                ) { Text("Open usage access", style = T.label) }
                Text("Find Unlit in the list, turn it on, then come back.", style = T.tiny, color = T.p.muted)
            }
        }
        Card {
            Text("2. Battery tracking", style = T.h2, color = T.p.text)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(
                    "Precise tracking records every 1% change, so per-app battery estimates are much better. It keeps a quiet notification.",
                    style = T.small, color = T.p.muted, modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = prefs.preciseBattery,
                    onCheckedChange = {
                        prefs.updatePreciseBattery(it)
                        if (it) {
                            if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            PreciseTrackingService.start(ctx)
                        } else PreciseTrackingService.stop(ctx)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = T.p.accent, checkedThumbColor = Color(0xFF111111)),
                )
            }
        }
        Text(
            "Today's view fills in right away from Android's log of the last few days. Battery history starts now.",
            style = T.small, color = T.p.muted,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    BatterySampler.record(ctx)
                    prefs.setOnboarded()
                    if (Build.VERSION.SDK_INT >= 33 && prefs.nightReport) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    onDone()
                },
                enabled = granted,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = T.p.accent, contentColor = Color(0xFF111111)),
            ) { Text("Start", style = T.label) }
        }
    }
}

