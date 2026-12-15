package com.unlit.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.net.Friend
import com.unlit.app.net.Leaderboard
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Chips
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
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
    Screen(title = "Friends leaderboard", overline = "Settings", onBack = onBack) {
        Text("Average phone time a day. Least time wins.", style = T.small, color = T.p.muted)
        Chips(listOf("Today", "This week", "This month"), mode) { mode = it }
        when {
            !Leaderboard.configured -> Card {
                Text("The leaderboard server isn't connected in this build.", style = T.body, color = T.p.text)
                Text("Add SUPABASE_URL and SUPABASE_ANON_KEY as described in backend/README.md, then rebuild.", style = T.small, color = T.p.muted)
            }
            result == null -> Loading()
            result.isFailure -> Card {
                Text("Couldn't reach the leaderboard.", style = T.body, color = T.p.text)
                Text(result.exceptionOrNull()?.message ?: "", style = T.small, color = T.p.muted)
            }
            else -> {
                val list = result.getOrThrow()
                val meIdx = list.indexOfFirst { it.isMe }
                if (meIdx >= 0) {
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("#${meIdx + 1}", style = T.big, color = T.p.accent)
                            Column {
                                if (meIdx > 0) {
                                    val ahead = list[meIdx - 1]
                                    Text("${Fmt.dur((list[meIdx].avgMinutes - ahead.avgMinutes) * 60_000L)} behind ${ahead.nickname}", style = T.body, color = T.p.text)
                                } else Text("You're in the lead", style = T.body, color = T.p.text)
                                Text("${list.size} " + if (list.size == 1) "friend opted in" else "friends opted in", style = T.small, color = T.p.muted)
                            }
                        }
                    }
                }
                Card {
                    if (list.size <= 1) Text("Nobody else here yet. Invite a friend with your group code.", style = T.small, color = T.p.muted)
                    list.forEachIndexed { i, f -> FriendRow(i + 1, f) }
                }
            }
        }
        Text("Group code: ${app.prefs.groupCode}", style = T.label, color = T.p.text2)
        Button(
            onClick = {
                val text = "Join my phone-time leaderboard on Unlit. Open Settings, tap Version 7 times, and use group code ${app.prefs.groupCode}"
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite a friend"))
            },
            colors = ButtonDefaults.buttonColors(containerColor = T.p.accent, contentColor = Color(0xFF111111)),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Invite a friend", style = T.label) }
        OutlinedButton(
            onClick = { scope.launch { Leaderboard.leave(app); onBack() } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Leave leaderboard", style = T.label, color = T.p.text2) }
    }
}

@Composable
private fun FriendRow(rank: Int, f: Friend) {
    val bg = if (f.isMe) T.p.cardHigh else Color.Transparent
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg)
            .then(if (f.isMe) Modifier.border(1.dp, T.p.accent, RoundedCornerShape(12.dp)) else Modifier)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("$rank", style = T.label, color = T.p.muted, modifier = Modifier.width(18.dp))
        Box(Modifier.size(36.dp).clip(CircleShape).background(T.p.cardHigh), contentAlignment = Alignment.Center) {
            Text(f.nickname.take(1).uppercase(), style = T.label, color = T.p.text)
        }
        Column(Modifier.weight(1f)) {
            Text(f.nickname + if (f.isMe) " (you)" else "", style = T.label, color = T.p.text)
            f.topApp?.let { Text("Most used: $it", style = T.tiny, color = T.p.muted) }
        }
        Text(Fmt.dur(f.avgMinutes * 60_000L), style = T.label, color = if (rank == 1) T.p.away else T.p.text2)
    }
}
