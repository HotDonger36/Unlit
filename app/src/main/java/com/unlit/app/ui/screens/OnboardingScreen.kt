package com.unlit.app.ui.screens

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

    Screen {
        Text(
            "See how long you stay away from your phone, when you put it down and pick it up, and which apps take your time and battery.",
            style = T.body, color = T.p.body,
        )
        Section("To start") {
            ValueRow(
                "Allow usage access", if (granted) "Allowed" else "Open",
                "Android logs when the screen turns on and off and which app is open. Unlit reads it. Nothing leaves your phone.",
                valueColor = if (granted) T.p.accent else T.p.muted,
                onClick = if (granted) null else ({
                    val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setData(Uri.parse("package:" + ctx.packageName))
                    runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                }),
            )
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
        }, filled = true, enabled = granted)
    }
}
