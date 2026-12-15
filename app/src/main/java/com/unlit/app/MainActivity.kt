package com.unlit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.unlit.app.tracking.BatterySampler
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
import com.unlit.app.ui.theme.UnlitTheme
import java.time.LocalDate

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("today", "Today", Icons.Outlined.WbSunny),
    Tab("timeline", "Timeline", Icons.Outlined.Timeline),
    Tab("apps", "Apps", Icons.Outlined.Apps),
    Tab("night", "Night", Icons.Outlined.Bedtime),
    Tab("insights", "Insights", Icons.Outlined.Insights),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openTab = intent?.getStringExtra("open")
        setContent {
            val prefs = TrackerApp.instance.prefs
            UnlitTheme(prefs) {
                var refresh by remember { mutableIntStateOf(0) }
                // Reload data every time the app comes back to the front.
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    BatterySampler.record(this@MainActivity)
                    refresh++
                }
                Box(Modifier.fillMaxSize().background(T.p.bg)) {
                    if (!prefs.onboarded) {
                        OnboardingScreen(refresh) { refresh++ }
                    } else {
                        AppNav(refresh, openTab)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNav(refresh: Int, openTab: String?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    LaunchedEffect(openTab) {
        if (openTab != null && TABS.any { it.route == openTab }) nav.navigate(openTab)
    }
    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            NavHost(nav, startDestination = "today") {
                composable("today") { TodayScreen(refresh, onSettings = { nav.navigate("settings") }, onTimeline = { go("timeline") }) }
                composable("timeline") { TimelineScreen(refresh, null, onHistory = { nav.navigate("history") }, onBack = null) }
                composable(
                    "day/{date}",
                    arguments = listOf(navArgument("date") { type = NavType.StringType }),
                ) { e ->
                    val d = LocalDate.parse(e.arguments?.getString("date"))
                    TimelineScreen(refresh, d, onHistory = { nav.popBackStack() }, onBack = { nav.popBackStack() })
                }
                composable("apps") { AppsScreen(refresh, onBattery = { nav.navigate("battery") }) }
                composable("night") { NightScreen(refresh) }
                composable("insights") { InsightsScreen(refresh) }
                composable("history") {
                    HistoryScreen(refresh, onBack = { nav.popBackStack() }, onOpenDay = { nav.navigate("day/$it") })
                }
                composable("battery") { BatteryScreen(refresh, onBack = { nav.popBackStack() }) }
                composable("settings") {
                    SettingsScreen(onBack = { nav.popBackStack() }, onLeaderboard = { nav.navigate("leaderboard") })
                }
                composable("leaderboard") { LeaderboardScreen(onBack = { nav.popBackStack() }) }
            }
        }
        NavigationBar(containerColor = T.p.card) {
            TABS.forEach { t ->
                val selected = route == t.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { go(t.route) },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = { Text(t.label, style = T.tiny) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF111111),
                        selectedTextColor = T.p.text,
                        indicatorColor = T.p.accent,
                        unselectedIconColor = T.p.muted,
                        unselectedTextColor = T.p.muted,
                    ),
                )
            }
        }
    }
}
