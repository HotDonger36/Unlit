package com.unlit.app

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.unlit.app.widget.Widgets
import com.unlit.app.ui.components.press
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.unlit.app.data.ThemeMode
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.screens.AppsScreen
import com.unlit.app.ui.screens.BatteryScreen
import com.unlit.app.ui.screens.HistoryScreen
import com.unlit.app.ui.screens.InsightsScreen
import com.unlit.app.ui.screens.LeaderboardScreen
import com.unlit.app.ui.screens.NightScreen
import com.unlit.app.ui.screens.OnboardingScreen
import com.unlit.app.ui.screens.SettingsScreen
import com.unlit.app.ui.screens.TimelineScreen
import com.unlit.app.ui.screens.TodayScreen
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UI
import com.unlit.app.ui.theme.UnlitTheme
import java.time.LocalDate

private data class Tab(val route: String, val label: String, val icon: ImageVector)

/** Three tabs, like Unutma. Everything else opens from Today. */
private val TABS = listOf(
    Tab("today", "Today", UI.Today),
    Tab("battery", "Battery", UI.Battery),
    Tab("apps", "Apps", UI.Apps),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val open = intent?.getStringExtra("open")
        setContent {
            val prefs = TrackerApp.instance.prefs
            val dark = when (prefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            UnlitTheme(dark, prefs.accent, prefs.textSize.scale) {
                var refresh by remember { mutableIntStateOf(0) }
                // Reload data every time the app comes back to the front.
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    BatterySampler.record(this@MainActivity)
                    refresh++
                    lifecycleScope.launch(Dispatchers.IO) { Widgets.refresh(this@MainActivity); runCatching { Widgets.publishPreviews(this@MainActivity) } }
                }
                Box(Modifier.fillMaxSize().background(T.p.bg)) {
                    if (!prefs.onboarded) OnboardingScreen(refresh) { refresh++ }
                    else AppNav(refresh, open)
                }
            }
        }
    }
}

@Composable
private fun AppNav(refresh: Int, open: String?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    LaunchedEffect(open) { if (open != null && open != "today") runCatching { nav.navigate(open) } }
    // A tab always opens its main screen: drop any sub-screen that was open.
    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id)
        launchSingleTop = true
    }
    val back: () -> Unit = { nav.popBackStack() }
    Column(Modifier.fillMaxSize().background(T.p.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars)) {
            NavHost(nav, startDestination = "today") {
                composable("today") {
                    TodayScreen(
                        refresh,
                        onSettings = { nav.navigate("settings") },
                        onTimeline = { nav.navigate("timeline") },
                        onNight = { nav.navigate("night") },
                        onInsights = { nav.navigate("insights") },
                        onHistory = { nav.navigate("history") },
                        onBattery = { go("battery") },
                    )
                }
                composable("timeline") { TimelineScreen(refresh, null, onHistory = { nav.navigate("history") }, onBack = back) }
                composable("day/{date}", arguments = listOf(navArgument("date") { type = NavType.StringType })) { e ->
                    val d = LocalDate.parse(e.arguments?.getString("date"))
                    TimelineScreen(refresh, d, onHistory = back, onBack = back)
                }
                composable("apps") { AppsScreen(refresh, onBattery = { go("battery") }) }
                composable("apps/{date}", arguments = listOf(navArgument("date") { type = NavType.StringType })) { e ->
                    val d = LocalDate.parse(e.arguments?.getString("date"))
                    AppsScreen(refresh, onBattery = back, day = d, onBack = back)
                }
                composable("night") { NightScreen(refresh, onBack = back) }
                composable("insights") { InsightsScreen(refresh, onBack = back) }
                composable("history") { HistoryScreen(refresh, onBack = back, onOpenDay = { nav.navigate("day/$it") }) }
                composable("battery") { BatteryScreen(refresh, onBack = null, onApps = { d -> nav.navigate("apps/$d") }) }
                composable("settings") { SettingsScreen(onBack = back, onLeaderboard = { nav.navigate("leaderboard") }) }
                composable("leaderboard") { LeaderboardScreen(onBack = back) }
            }
        }
        HDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            TABS.forEach { t ->
                val on = route == t.route
                Column(
                    Modifier.weight(1f).fillMaxHeight().press(role = Role.Tab, haptic = !on, padX = (-14).dp, padY = (-6).dp) { go(t.route) }.semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, null, tint = if (on) T.p.accent else T.p.muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(t.label, style = T.mono, color = if (on) T.p.fg else T.p.muted)
                }
            }
        }
    }
}
