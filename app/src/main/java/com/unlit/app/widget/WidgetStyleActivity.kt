package com.unlit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.unlit.app.TrackerApp
import com.unlit.app.data.ThemeMode
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UnlitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Shown when a widget is placed (optional) or long-pressed → Style: pick its colours. */
class WidgetStyleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val current = WidgetPrefs.style(this, id)
        setContent {
            val prefs = TrackerApp.instance.prefs
            val dark = when (prefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            UnlitTheme(dark, prefs.accent, prefs.textSize.scale) {
                Box(Modifier.fillMaxSize().background(T.p.bg)) {
                    Screen(title = "Widget style", onBack = { finish() }) {
                        Section("Colours") {
                            WidgetStyle.entries
                                .filter { it != WidgetStyle.DYNAMIC || Build.VERSION.SDK_INT >= 31 }
                                .forEach { s ->
                                    ValueRow(s.label, if (s == current) "✓" else "", valueColor = T.p.accent) {
                                        WidgetPrefs.setStyle(this@WidgetStyleActivity, id, s)
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            Widgets.refresh(this@WidgetStyleActivity)
                                            setResult(RESULT_OK, result)
                                            finish()
                                        }
                                    }
                                }
                        }
                        Note("Wallpaper colours follow your phone's Material You palette. Match Unlit follows the theme you picked in Unlit's settings.")
                    }
                }
            }
        }
    }
}
