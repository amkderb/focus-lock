package com.ace.focuslock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(store: Store, resumeTick: Int, gated: ((() -> Unit) -> Unit)) {
    val ctx = LocalContext.current
    val perm = rememberPermState(resumeTick)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var pickMin by remember { mutableStateOf(25) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val session = store.activeSession(now)
    val active = Rules.activeSchedules(store, now)
    val nextSec = remember(now / 5000) { Foreground.secondsToNextWindow(store, now) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("FOCUS LOCK", right = "v1.0")

        if (!perm.ready) {
            KCard(accent = C.Amber, modifier = Modifier.padding(bottom = 10.dp)) {
                Text("LOCKING IS OFF", color = C.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${perm.count()}/4 permissions on. Open Settings and turn on Accessibility and Draw over other apps so Focus Lock can block apps.",
                    color = C.Muted, fontSize = 11.sp
                )
            }
        }

        KCard(accent = if (store.masterOn) C.Emerald else C.Border, modifier = Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (store.masterOn) "Focus Lock is ON" else "Focus Lock is OFF",
                        color = if (store.masterOn) C.Mint else C.Danger, fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (store.masterOn) "Schedules, limits and sessions are enforced" else "Nothing is blocked until you turn it back on",
                        color = C.Muted, fontSize = 11.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                Toggle(store.masterOn) { want ->
                    if (want) store.setMaster(true) else gated { store.setMaster(false) }
                }
            }
        }

        if (session != null) {
            val left = session.endsAt - now
            KCard(accent = C.Gold, modifier = Modifier.padding(bottom = 10.dp)) {
                Text("FOCUS SESSION", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    session.name.uppercase() + " · TIME LEFT " + countdownLabel(left),
                    color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text("Targets: " + Rules.describeTargets(store, session.targets), color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                if (store.strict) {
                    Pill("STRICT MODE - CANNOT BE STOPPED", C.Rose)
                } else {
                    GhostButton("END SESSION", modifier = Modifier.fillMaxWidth(), fg = C.Danger) {
                        gated { store.endSession() }
                    }
                }
            }
        }

        if (active.isNotEmpty()) {
            KCard(accent = C.Rose, modifier = Modifier.padding(bottom = 10.dp)) {
                Text("LOCKING NOW", color = C.Rose, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(3.dp))
                for (s in active) {
                    val end = Rules.windowEnd(s, now)
                    Text(
                        s.name.uppercase() + " until " + clockLabel(end) + " · " + Rules.describeTargets(store, s.targets),
                        color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }

        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusRing(
                    progress = (store.todayFocusSec.toFloat() / Store.FOCUS_DAY_SEC.toFloat()).coerceIn(0f, 1f),
                    big = store.focusMinutes().toString(),
                    small = "MIN TODAY",
                    accent = C.Emerald,
                    size = 118.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val status = when {
                        session != null -> "Session running: " + countdownLabel(session.endsAt - now)
                        active.isNotEmpty() -> "Lock is running now"
                        nextSec > 0 -> "Next lock in " + countdownLabel(nextSec)
                        else -> "No schedules set"
                    }
                    Text(status, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Streak day " + store.streak, color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Blocked today " + store.blockedToday, color = C.Muted, fontSize = 12.sp)
                    Text("10 min of focus fills the ring", color = C.Dim, fontSize = 10.sp)
                }
            }
        }

        SectionTitle("FOCUS SESSION", "${Rules.describeTargets(store, store.allTargets())}")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("Start a lock right now on your distraction apps", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            RowScroll {
                for (m in listOf(15, 25, 45, 60, 90)) {
                    Chip("$m MIN", pickMin == m, onClick = { pickMin = m }, accent = C.Emerald)
                }
            }
            Spacer(Modifier.height(4.dp))
            PButton("START SESSION", modifier = Modifier.fillMaxWidth()) {
                store.startSession(pickMin)
            }
            Spacer(Modifier.height(6.dp))
            Text("Strict mode locks it until the timer ends.", color = C.Dim, fontSize = 10.sp)
        }

        GhostButton("TRY A BLOCK SCREEN", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
            Foreground.showDemo(ctx)
        }
        Spacer(Modifier.height(18.dp))
    }
}
