package com.unlit.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.net.Leaderboard
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.WideButton
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlinx.coroutines.launch

@Composable
fun LeaderboardScreen(onBack: () -> Unit) {
    val app = TrackerApp.instance
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableIntStateOf(1) }
    val today = Days.today()
    val from = when (mode) { 0 -> today; 1 -> today.minusDays(6); else -> today.minusDays(29) }
    val result = rememberLoad(from) {
        runCatching {
            Leaderboard.upload(app)
            Leaderboard.load(app, from)
        }
    }
    Screen(title = "Friends", onBack = onBack) {
        Text("Average phone time a day. Least time wins.", style = T.mono, color = T.p.muted)
        Segmented(listOf(0 to "Today", 1 to "Week", 2 to "Month"), mode) { mode = it }
        when {
            !Leaderboard.configured -> {
                Text("The leaderboard server isn't connected in this build.", style = T.row, color = T.p.fg)
                Note("Add SUPABASE_URL and SUPABASE_ANON_KEY as described in backend/README.md, then rebuild.")
            }
            result == null -> Loading()
            result.isFailure -> {
                Text("Couldn't reach the leaderboard.", style = T.row, color = T.p.fg)
                Note(result.exceptionOrNull()?.message ?: "")
            }
            else -> {
                val list = result.getOrThrow()
                val meIdx = list.indexOfFirst { it.isMe }
                if (meIdx >= 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("#${meIdx + 1}", style = T.hero, color = T.p.accent)
                        Text(
                            if (meIdx > 0) "${Fmt.dur((list[meIdx].avgMinutes - list[meIdx - 1].avgMinutes) * 60_000L)} behind ${list[meIdx - 1].nickname}"
                            else "You're in the lead",
                            style = T.row, color = T.p.muted,
                        )
                    }
                }
                Section("${list.size} opted in") {
                    if (list.size <= 1) ListRow(null, "Nobody else here yet", "Invite a friend with your group code", null)
                    list.forEachIndexed { i, f ->
                        ListRow(
                            "${i + 1}", f.nickname + if (f.isMe) " (you)" else "",
                            f.topApp?.let { "Most used: $it" }, Fmt.dur(f.avgMinutes * 60_000L),
                            dot = if (f.isMe) T.p.accent else null,
                        )
                    }
                }
            }
        }
        ValueRow("Group code", app.prefs.groupCode)
        WideButton("Invite a friend", {
            val text = "Join my phone-time leaderboard on Unlit: open Settings, tap the version 7 times, and use group code ${app.prefs.groupCode}"
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite a friend"))
        }, filled = true)
        WideButton("Leave leaderboard", { scope.launch { Leaderboard.leave(app); onBack() } })
    }
}
