package com.ace.focuslock

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
    var pickName by remember { mutableStateOf("") }
    var warnPause by remember { mutableStateOf(false) }
    var warnCooldown by remember { mutableStateOf(false) }
    var modeMsg by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(store.focusModes.firstOrNull()?.id ?: "") }

    LaunchedEffect(Unit) {
        Eggs.fire(store, "open_home")
        Eggs.timeCheck(store)
        while (true) {
            now = System.currentTimeMillis()
            store.checkExpiredSessions(now)
            delay(1000)
        }
    }
    val session = store.activeSession(now)
    val active = Rules.activeSchedules(store, now)
    val nextSec = remember(now / 5000) { Foreground.secondsToNextWindow(store, now) }
    val summary = store.lastSummary

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("FOCUS LOCK", right = "v1.5", onTitleTap = { Eggs.fire(store, "tap_title") })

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

        if (warnPause) {
            KCard(accent = C.Rose, modifier = Modifier.padding(bottom = 10.dp)) {
                Text("[WARNING] PAUSE EVERYTHING?", color = C.Rose, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pausing turns off every schedule, limit and session until you turn Focus Lock back on. Pauses so far: " + store.pauseCount + ".",
                    color = C.Muted, fontSize = 11.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    GhostButton("KEEP IT ON", modifier = Modifier.weight(1f), fg = C.Mint) { warnPause = false }
                    Spacer(Modifier.width(8.dp))
                    PButton("PAUSE ANYWAY", modifier = Modifier.weight(1f), bg = C.Rose, fg = C.Text) {
                        warnPause = false
                        Eggs.fire(store, "pause")
                        gated {
                            Eggs.fire(store, "master_toggle")
                            store.setMaster(false)
                        }
                    }
                }
            }
        }

        if (warnCooldown) {
            KCard(accent = C.Amber, modifier = Modifier.padding(bottom = 10.dp)) {
                Text("PAUSE COOLDOWN", color = C.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "You paused at " + clockLabel(store.lastPauseAt) + ". Another pause unlocks in " + countdownLabel(store.pauseCooldownLeft(System.currentTimeMillis())) + ".",
                    color = C.Muted, fontSize = 11.sp
                )
                Spacer(Modifier.height(8.dp))
                GhostButton("OK, KEEP IT ON", modifier = Modifier.fillMaxWidth(), fg = C.Mint) { warnCooldown = false }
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
                    if (want) {
                        Eggs.fire(store, "master_toggle")
                        store.setMaster(true)
                    } else {
                        if (store.canPause(System.currentTimeMillis())) {
                            warnPause = true
                        } else {
                            warnCooldown = true
                            Eggs.fire(store, "pause_cooldown")
                        }
                    }
                }
            }
        }

        if (summary != null) {
            KCard(accent = if (summary.completed) C.Gold else C.Amber, modifier = Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (summary.completed) "SESSION COMPLETE" else "SESSION ENDED",
                            color = if (summary.completed) C.Gold else C.Amber,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            summary.minutes.toString() + " MIN · " + summary.blocked + " BLOCKED",
                            color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            (if (summary.completed) "Finished " else "Stopped ") + clockLabel(summary.endedAt) + " · streak " + store.streak,
                            color = C.Muted, fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SmallBtn("CLEAR", C.Muted) { store.clearSummary() }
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
                        gated {
                            Eggs.fire(store, "session_end")
                            store.endSession()
                        }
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
                    progress = (store.todayFocusSec.toFloat() / store.todayGoalSec().toFloat()).coerceIn(0f, 1f),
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
                    Text("THIS WEEK " + (store.weekFocusSec() / 60) + "/" + store.weeklyGoalMin + " MIN · SCORE " + store.focusScore(), color = C.Cyan, fontSize = 10.sp)
                    Text(store.todayGoalMin().toString() + " min of focus fills the ring", color = C.Dim, fontSize = 10.sp)
                }
            }
        }

        SectionTitle("FOCUS SESSION", Rules.describeTargets(store, store.allTargets()))
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("Start a lock right now on your distraction apps", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            RowScroll {
                for (m in listOf(15, 25, 45, 60, 90)) {
                    Chip("$m MIN", pickMin == m && pickName.isEmpty(), onClick = { pickMin = m; pickName = "" }, accent = C.Emerald)
                }
                Chip("QUICK 15", pickMin == 15 && pickName == "Quick", onClick = { pickMin = 15; pickName = "Quick" }, accent = C.Gold)
                Chip("DEEP WORK 90", pickMin == 90 && pickName == "Deep work", onClick = { pickMin = 90; pickName = "Deep work"; Eggs.fire(store, "deep_work") }, accent = C.Gold)
                Chip("READING 45", pickMin == 45 && pickName == "Reading", onClick = { pickMin = 45; pickName = "Reading" }, accent = C.Gold)
            }
            Spacer(Modifier.height(4.dp))
            PButton("START SESSION", modifier = Modifier.fillMaxWidth()) {
                Eggs.fire(store, "session_start")
                store.startSession(pickMin, pickName)
            }
            Spacer(Modifier.height(6.dp))
            Text("Strict mode locks it until the timer ends.", color = C.Dim, fontSize = 10.sp)
        }

        GhostButton("TRY A BLOCK SCREEN", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
            Eggs.fire(store, "block_demo")
            Foreground.showDemo(ctx)
        }

        Spacer(Modifier.height(14.dp))
        SectionTitle("FOCUS MODES", store.focusModes.size.toString() + " SAVED")
        KCard(accent = C.Violet.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp)) {
            Text("One tap switches on one set of schedules and groups.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            RowScroll {
                for (m in store.focusModes) {
                    Chip(m.name.uppercase(), selectedMode == m.id, onClick = { selectedMode = m.id }, accent = C.byIdx(m.colorIdx))
                }
            }
            val sel = store.focusModes.firstOrNull { it.id == selectedMode }
            if (sel != null) {
                val schNames = sel.scheduleIds.mapNotNull { id -> store.schedules.firstOrNull { it.id == id }?.name }
                val grpNames = sel.groupIds.mapNotNull { id -> store.group(id)?.name }
                Text(
                    "Schedules: " + (if (schNames.isEmpty()) "none" else schNames.joinToString(", ")) +
                        " · Groups: " + (if (grpNames.isEmpty()) "unchanged" else grpNames.joinToString(", ")) +
                        (if (sel.sessionMin > 0) " · " + sel.sessionMin + " min session" else ""),
                    color = C.Muted, fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
            }
            if (modeMsg.isNotEmpty()) {
                Text(modeMsg, color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
            }
            Row(Modifier.fillMaxWidth()) {
                PButton("APPLY MODE", modifier = Modifier.weight(1f)) {
                    val cur = store.focusModes.firstOrNull { it.id == selectedMode }
                    if (cur != null) {
                        store.applyMode(cur.id)
                        modeMsg = "MODE APPLIED · " + cur.name.uppercase()
                        Eggs.fire(store, "mode_apply")
                    }
                }
                Spacer(Modifier.width(8.dp))
                GhostButton("SAVE CURRENT", modifier = Modifier.weight(1f), fg = C.Gold) {
                    val made = store.saveCurrentMode()
                    selectedMode = made.id
                    modeMsg = "MODE SAVED · " + made.name.uppercase()
                    Eggs.fire(store, "mode_saved")
                }
            }
            if (sel != null) {
                Spacer(Modifier.height(6.dp))
                SmallBtn("DELETE MODE", C.Danger) {
                    store.deleteMode(selectedMode)
                    selectedMode = store.focusModes.firstOrNull()?.id ?: ""
                    modeMsg = "MODE REMOVED"
                    Eggs.fire(store, "mode_delete")
                }
            }
        }

        SectionTitle("APP TIME TODAY", "SCREEN TIME")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val appTimes = remember(now / 15000) { store.homeAppMinutes() }
            if (appTimes.isEmpty()) EmptyNote("No screen time logged today yet.")
            else {
                val maxM = (appTimes.maxOf { it.second }.coerceAtLeast(1)).toFloat()
                for (row in appTimes) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.first, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(row.second.toString() + " min", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    ProgressBar(row.second / maxM, C.Cyan)
                    Spacer(Modifier.height(4.dp))
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Today's time in your locked apps, measured with Usage access.", color = C.Dim, fontSize = 9.sp)
        }
        Spacer(Modifier.height(18.dp))
    }
}
