package com.ace.focuslock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun focusRank(totalMin: Int): String = when {
    totalMin >= 1200 -> "S"
    totalMin >= 600 -> "A"
    totalMin >= 300 -> "B"
    totalMin >= 120 -> "C"
    totalMin >= 30 -> "D"
    else -> "E"
}

@Composable
fun StatsScreen(store: Store, gated: ((() -> Unit) -> Unit), push: (Route) -> Unit) {
    val ctx = LocalContext.current
    var reportMsg by remember { mutableStateOf("") }
    var csvMsg by remember { mutableStateOf("") }
    var blockMsg by remember { mutableStateOf("") }
    var freezeMsg by remember { mutableStateOf("") }
    var stRefresh by remember { mutableStateOf(0) }
    var stMsg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        store.refreshFreezes()
        Eggs.fire(store, "open_stats")
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("PROGRESS", right = "DAY " + store.streak, onTitleTap = { Eggs.fire(store, "tap_title") })

        KCard(accent = C.Gold, modifier = Modifier.padding(bottom = 10.dp)) {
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
                    Text("TODAY FOCUS", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(store.focusMinutes().toString() + " / " + store.todayGoalMin() + " min", color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("RANK " + focusRank(store.totalFocusMin()) + " · " + store.totalFocusMin() + " min all time", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("DAILY GOAL", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            RowScroll {
                for (g in listOf(10, 20, 30, 45, 60)) {
                    Chip(g.toString() + "m", store.dailyGoalMin == g, onClick = {
                        store.setDailyGoal(g)
                        Eggs.fire(store, "daily_goal")
                    }, accent = C.Cyan)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("WEEKEND GOAL (FRI-SAT)", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            RowScroll {
                Chip("WK SAME", store.weekendGoalMin == 0, onClick = { store.setWeekendGoal(0) }, accent = C.Frost)
                for (g in listOf(10, 20, 30, 45, 60)) {
                    Chip("WK ${g}m", store.weekendGoalMin == g, onClick = {
                        store.setWeekendGoal(g)
                        Eggs.fire(store, "weekend_goal")
                    }, accent = C.Frost)
                }
            }
            Text(
                if (store.weekendGoalMin > 0) "Weekend goal: " + store.weekendGoalMin + " min" else "Weekend goal: same as daily",
                color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }

        SectionTitle("WEEKLY GOAL", (store.weekFocusSec() / 60).toString() + " / " + store.weeklyGoalMin + " MIN")
        KCard(accent = C.Cyan, modifier = Modifier.padding(bottom = 10.dp)) {
            val weekMin = store.weekFocusSec() / 60
            val frac = if (store.weeklyGoalMin <= 0) 0f else weekMin.toFloat() / store.weeklyGoalMin.toFloat()
            ProgressBar(frac, C.Cyan)
            Spacer(Modifier.height(6.dp))
            Text(
                weekMin.toString() + " / " + store.weeklyGoalMin + " MIN THIS WEEK" + if (weekMin >= store.weeklyGoalMin) " · GOAL MET" else "",
                color = if (weekMin >= store.weeklyGoalMin) C.Mint else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            RowScroll {
                for (g in listOf(60, 120, 180, 240, 300)) {
                    Chip("$g MIN", store.weeklyGoalMin == g, onClick = {
                        store.setWeeklyGoal(g)
                        Eggs.fire(store, "weekly_goal")
                    }, accent = C.Cyan)
                }
            }
            Text("PAUSES " + store.pauseCount + (if (store.lastPauseAt > 0) " · last " + clockLabel(store.lastPauseAt) else ""), color = C.Dim, fontSize = 10.sp)
        }

        SectionTitle("WEEKLY GOAL BY WEEK", store.weeksMet().toString() + " OF 4 MET")
        KCard(accent = C.Cyan.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 10.dp)) {
            val weeks = store.weeklyBreakdown()
            for (w in weeks) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("WEEK " + w.label, color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(86.dp))
                    Text(w.minutes.toString() + " / " + w.goal + " MIN", color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (w.met) Pill("MET", C.Mint)
                }
                ProgressBar(if (w.goal > 0) w.minutes.toFloat() / w.goal.toFloat() else 0f, C.Cyan)
                Spacer(Modifier.height(6.dp))
            }
            Text("One row per Sunday-to-Saturday week, with the goal set for that week.", color = C.Dim, fontSize = 9.sp)
        }

        SectionTitle("FOCUS SCORE")
        KCard(accent = C.Gold, modifier = Modifier.padding(bottom = 10.dp)) {
            val sc = store.focusScore()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sc.toString(), color = C.Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("FOCUS SCORE", color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("weekly goal + streak + finished sessions + blocks, minus broken locks", color = C.Dim, fontSize = 9.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            ProgressBar(sc / 100f, C.Gold)
        }

        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("STREAK", store.streak.toString(), "days in a row", C.Gold, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("LONGEST", store.longest.toString(), "best streak", C.Mint, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("BLOCKED TODAY", store.blockedToday.toString(), "open tries stopped", C.Cyan, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("TOTAL BLOCKED", store.totalBlocked.toString(), "all time", C.Violet, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("BROKEN LOCKS", store.brokenLocks.toString(), "Settings opened in a lock", C.Rose, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("DINO BEST", store.dinoBest.toString(), "block screen run", C.Gold, Modifier.weight(1f))
        }

        SectionTitle("STREAK FREEZE", store.freezesLeft.toString() + " LEFT THIS MONTH")
        KCard(accent = C.Frost, modifier = Modifier.padding(bottom = 10.dp)) {
            Text("FREEZES LEFT " + store.freezesLeft + " / 2", color = C.Frost, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text("A freeze covers yesterday when it was not a focus day, so your streak stays alive. 2 freezes a month.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            PButton("FREEZE YESTERDAY", modifier = Modifier.fillMaxWidth(), bg = C.Frost, fg = C.Ink) {
                val done = store.useStreakFreeze()
                freezeMsg = when {
                    done -> { Eggs.fire(store, "freeze_used"); "YESTERDAY FROZEN · STREAK SAVED" }
                    store.freezesLeft <= 0 -> "NO FREEZES LEFT THIS MONTH"
                    else -> "YESTERDAY ALREADY COUNTS"
                }
            }
            if (freezeMsg.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(freezeMsg, color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        SectionTitle("LAST 7 DAYS", "MIN FOCUS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val days = store.last7()
            val maxV = ((days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)).toFloat()
            Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom) {
                for ((label, sec) in days) {
                    val frac by animateFloatAsState(targetValue = (sec.toFloat() / maxV).coerceIn(0f, 1f), animationSpec = tween(500), label = "dayBar")
                    Column(
                        Modifier.weight(1f).height(120.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            Modifier.width(18.dp).height((36 + 64 * frac).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sec >= Store.FOCUS_DAY_SEC) C.Emerald else C.Card2)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label.take(2), color = C.Muted, fontSize = 9.sp)
                    }
                }
            }
        }

        SectionTitle("WEEK HEATMAP", "5 WEEKS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val grid = store.heatmap5()
            for (row in grid) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    for (cell in row) {
                        val key = cell.first
                        val sec = cell.second
                        val col = when {
                            key.isEmpty() -> C.Bg2
                            sec >= Store.FOCUS_DAY_SEC * 3 -> C.Mint
                            sec >= Store.FOCUS_DAY_SEC * 2 -> C.Emerald
                            sec >= Store.FOCUS_DAY_SEC -> C.Cyan.copy(alpha = 0.75f)
                            sec > 0 -> C.Card2
                            else -> C.Bg2
                        }
                        Box(Modifier.weight(1f).padding(end = 3.dp).height(22.dp).clip(RoundedCornerShape(4.dp)).background(col))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Each square is a day; brighter means more focus minutes.", color = C.Dim, fontSize = 9.sp)
        }

        SectionTitle("SESSION CHART", "MIN PER RUN")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val bars = store.sessionChart()
            if (bars.isEmpty()) EmptyNote("No sessions charted yet.")
            else {
                val maxM = (bars.maxOf { it.second }.coerceAtLeast(1)).toFloat()
                Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom) {
                    for (bar in bars) {
                        val frac by animateFloatAsState(targetValue = (bar.second / maxM).coerceIn(0f, 1f), animationSpec = tween(500), label = "sessBar")
                        Column(
                            Modifier.weight(1f).height(120.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(bar.second.toString(), color = C.Mint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Box(
                                Modifier.width(18.dp).height((24 + 58 * frac).dp)
                                    .clip(RoundedCornerShape(4.dp)).background(C.Emerald)
                            )
                            Text(bar.first.take(2), color = C.Muted, fontSize = 9.sp)
                        }
                    }
                }
            }
        }

        SectionTitle("SESSION AVERAGE")
        KCard(accent = C.Mint.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth()) {
                StatTile("AVG LENGTH", store.avgSessionMin().toString() + "m", "finished runs", C.Mint, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                StatTile("STRICT RUNS", store.strictSessionCount().toString(), "in strict mode", C.Rose, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "COMPLETED " + store.completedSessionCount() + " OF " + store.sessionLog.size + " RUNS · AVG " + store.avgSessionMin() + " MIN",
                color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }

        SectionTitle("SESSION HISTORY", store.sessionLog.size.toString() + " RUNS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val runs = store.sessionLog.takeLast(8).reversed()
            if (runs.isEmpty()) EmptyNote("No focus sessions yet. Start one from HOME.")
            for (r in runs) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name + " · " + r.minutes + " min", color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            dateLabel(r.startedAt) + " " + clockLabel(r.startedAt) + " · " + r.blocked + " blocked" + if (r.strict) " · strict" else "",
                            color = C.Muted, fontSize = 10.sp
                        )
                    }
                    Text(
                        if (r.completed) "COMPLETE" else if (r.endedAt > 0) "ENDED" else "RUNNING",
                        color = if (r.completed) C.Mint else if (r.endedAt > 0) C.Amber else C.Gold,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SectionTitle("MOST BLOCKED APPS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val top = store.topBlocked()
            if (top.isEmpty()) EmptyNote("Nothing blocked yet. Open a locked app to see it here.")
            val topMax = (top.firstOrNull()?.second ?: 1).coerceAtLeast(1)
            for ((pkg, n) in top) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(store.targetLabel(pkg), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(n.toString() + " blocks", color = C.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                ProgressBar(n.toFloat() / topMax.toFloat(), C.Mint)
                Spacer(Modifier.height(4.dp))
            }
        }

        SectionTitle("SCREEN TIME TODAY")
        KCard(accent = C.Cyan.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp)) {
            val used = remember(stRefresh) { Usage.topApps(ctx, 6) }
            val totalMin = used.sumOf { it.second } / 60L
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TOTAL " + totalMin + " MIN", color = C.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SmallBtn("REFRESH", C.Cyan) {
                    stRefresh += 1
                    stMsg = "SCREEN TIME UPDATED · " + clockLabel(System.currentTimeMillis())
                    Eggs.fire(store, "screen_time")
                }
            }
            if (stMsg.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(stMsg, color = C.Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            if (used.isEmpty()) EmptyNote("No screen time read yet. Check that Usage access is on.")
            else {
                val maxSec = (used.maxOf { it.second }.coerceAtLeast(1L)).toFloat()
                for (row in used) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Apps.label(ctx, row.first), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text((row.second / 60L).toString() + " min", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    ProgressBar(row.second / maxSec, C.Cyan)
                    Spacer(Modifier.height(4.dp))
                }
            }
            Text("Time in each app today, measured with Usage access. Companion view.", color = C.Dim, fontSize = 9.sp)
        }

        SectionTitle("BLOCK LOG", store.blockLog.size.toString() + " TRIES")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val log = store.blockLog.takeLast(8).reversed()
            if (log.isEmpty()) EmptyNote("No blocked tries logged yet.")
            for (b in log) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(clockLabel(b.at), color = C.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                    Text(store.targetLabel(b.pkg), color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(b.title, color = C.Gold, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            GhostButton("VIEW ALL BLOCK LOG", modifier = Modifier.fillMaxWidth(), fg = C.Cyan) { push(Route.BlockLog) }
        }

        SectionTitle("DINO RUN")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("Beat your best " + store.dinoBest + " while a lock is on.", color = C.Muted, fontSize = 11.sp)
            Text("DINO BOARD · BEST " + store.dinoBest + " · LV " + store.dinoLevelBest + " · PLAYS " + store.dinoPlays, color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            DinoJump(height = 150.dp)
        }

        if (reportMsg.isNotEmpty()) {
            Text(reportMsg, color = C.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        }
        GhostButton("WEEKLY REPORT CARD", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
            val name = ReportCard.save(ctx, store)
            reportMsg = if (name.isEmpty()) "REPORT CARD FAILED" else "REPORT CARD SAVED · " + name
            Eggs.fire(store, "report_card")
        }
        Spacer(Modifier.height(8.dp))
        if (csvMsg.isNotEmpty()) {
            Text(csvMsg, color = C.Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        }
        GhostButton("EXPORT STATS CSV", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
            val path = store.exportCsv()
            csvMsg = if (path.isEmpty()) "CSV EXPORT FAILED" else "CSV EXPORTED · " + path.substringAfterLast("/")
            Eggs.fire(store, "stats_export")
        }
        Spacer(Modifier.height(8.dp))
        if (blockMsg.isNotEmpty()) {
            Text(blockMsg, color = C.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        }
        GhostButton("EXPORT BLOCK LOG", modifier = Modifier.fillMaxWidth(), fg = C.Cyan) {
            val path = store.exportBlockCsv()
            blockMsg = if (path.isEmpty()) "BLOCK LOG EXPORT FAILED" else "BLOCK LOG EXPORTED · " + path.substringAfterLast("/")
            Eggs.fire(store, "block_csv")
        }
        Spacer(Modifier.height(8.dp))
        GhostButton("RESET STATS", modifier = Modifier.fillMaxWidth(), fg = C.Danger) {
            gated { store.resetStats() }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun BlockLogScreen(store: Store, onBack: () -> Unit) {
    var filter by remember { mutableStateOf("all") }
    var dayFilter by remember { mutableStateOf("all") }
    LaunchedEffect(Unit) { Eggs.fire(store, "block_detail") }
    val apps = store.blockedByApp.entries.sortedByDescending { it.value }.map { it.key }
    val dayMap = HashMap<String, Int>()
    for (b in store.blockLog) {
        val d = dateLabel(b.at)
        dayMap[d] = (dayMap[d] ?: 0) + 1
    }
    val days = dayMap.entries.map { Pair(it.key, it.value) }.sortedByDescending { it.first }.take(5)
    val byDay = if (dayFilter == "all") store.blockLog.toList() else store.blockLog.filter { dateLabel(it.at) == dayFilter }
    val rows = if (filter == "all") byDay else byDay.filter { it.pkg == filter }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("BLOCK LOG", onBack = onBack, right = store.blockLog.size.toString() + " TRIES")
        RowScroll {
            Chip("ALL DAYS", dayFilter == "all", onClick = { dayFilter = "all" }, accent = C.Cyan)
            for (d in days) {
                Chip(d.first, dayFilter == d.first, onClick = {
                    dayFilter = d.first
                    Eggs.fire(store, "block_day")
                }, accent = C.Gold)
            }
        }
        RowScroll {
            Chip("ALL", filter == "all", onClick = { filter = "all" }, accent = C.Cyan)
            for (pkg in apps) {
                Chip(store.targetLabel(pkg), filter == pkg, onClick = {
                    filter = pkg
                    Eggs.fire(store, "block_filter")
                }, accent = C.Gold)
            }
        }
        SectionTitle("BY DAY", days.size.toString() + " DAYS")
        KCard(accent = C.Gold.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp)) {
            if (days.isEmpty()) EmptyNote("No blocked tries logged yet.")
            val maxD = (days.map { it.second }.maxOrNull() ?: 1).coerceAtLeast(1)
            for (d in days) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.first, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(d.second.toString() + " tries", color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                ProgressBar(d.second.toFloat() / maxD.toFloat(), C.Gold)
                Spacer(Modifier.height(4.dp))
            }
        }
        KCard(accent = C.Cyan, modifier = Modifier.padding(bottom = 10.dp)) {
            Text("SHOWING " + rows.size + " OF " + store.blockLog.size + " TRIES", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            if (rows.isEmpty()) EmptyNote("No blocked tries logged yet.")
            for (b in rows.reversed()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(store.targetLabel(b.pkg), color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(dateLabel(b.at) + " " + clockLabel(b.at) + " · " + b.title, color = C.Muted, fontSize = 11.sp)
                    }
                    Text(b.pkg, color = C.Dim, fontSize = 9.sp)
                }
            }
        }
        GhostButton("EXPORT BLOCK LOG", modifier = Modifier.fillMaxWidth(), fg = C.Cyan) {
            store.exportBlockCsv()
            Eggs.fire(store, "block_csv")
        }
        Spacer(Modifier.height(20.dp))
    }
}
