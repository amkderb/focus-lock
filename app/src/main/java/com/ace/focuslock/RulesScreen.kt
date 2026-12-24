package com.ace.focuslock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RulesScreen(store: Store, gated: ((() -> Unit) -> Unit), push: (Route) -> Unit) {
    val schedules = store.schedules.filter { !it.isSession }
    val today = todayKey()
    LaunchedEffect(Unit) { Eggs.fire(store, "open_rules") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("RULES & LIMITS", right = schedules.count { it.enabled }.toString() + " ON", onTitleTap = { Eggs.fire(store, "tap_title") })

        SectionTitle("SCHEDULES", schedules.size.toString() + " TOTAL")
        if (schedules.isEmpty()) EmptyNote("No schedules yet")
        for (s in schedules) {
            val skipped = s.skipDate == today || s.exceptions.contains(today)
            KCard(accent = if (s.enabled && !skipped) C.byIdx(s.colorIdx) else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { Eggs.fire(store, "open_sched"); push(Route.ScheduleEdit(s.id)) } }
                    ) {
                        Text(s.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            Days.label(s.days) + " · " + hhmm(s.startMin) + " - " + hhmm(s.endMin),
                            color = C.Muted, fontSize = 11.sp
                        )
                        Text("Targets: " + Rules.describeTargets(store, s.targets), color = C.Dim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Toggle(s.enabled) { gated { store.toggleSchedule(s.id) } }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (skipped) Text("SKIPPED TODAY", color = C.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    else Text("ACTIVE " + Days.label(s.days).uppercase(), color = C.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    SmallBtn(if (skipped) "UNSKIP TODAY" else "SKIP TODAY", if (skipped) C.Amber else C.Muted) {
                        gated {
                            Eggs.fire(store, if (skipped) "unskip_day" else "skip_day")
                            store.toggleSkipToday(s.id)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    SmallBtn("SKIP NEXT", C.Muted) {
                        gated {
                            Eggs.fire(store, "exception_set")
                            store.skipNext(s.id)
                        }
                    }
                }
                if (s.exceptions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SKIPPED DATES " + s.exceptions.size, color = C.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                        SmallBtn("CLEAR SKIPS", C.Danger) {
                            gated {
                                Eggs.fire(store, "exception_clear")
                                store.clearSkips(s.id)
                            }
                        }
                    }
                }
            }
        }
        PButton("+ NEW SCHEDULE", modifier = Modifier.fillMaxWidth()) {
            gated { Eggs.fire(store, "open_sched"); push(Route.ScheduleEdit(null)) }
        }
        Spacer(Modifier.height(8.dp))
        SectionTitle("PRESETS", "ONE TAP")
        RowScroll {
            Chip("+ PRAYER", false, onClick = { gated { Eggs.fire(store, "preset_prayer"); store.addPreset("prayer") } }, accent = C.Gold)
            Chip("+ WORK", false, onClick = { gated { Eggs.fire(store, "preset_work"); store.addPreset("work") } }, accent = C.Cyan)
            Chip("+ READING", false, onClick = { gated { Eggs.fire(store, "preset_reading"); store.addPreset("reading") } }, accent = C.Violet)
            Chip("+ GAMING OFF", false, onClick = { gated { Eggs.fire(store, "preset_gaming"); store.addPreset("gaming") } }, accent = C.Pink)
        }
        RowScroll {
            Chip("+ MORNING", false, onClick = { gated { Eggs.fire(store, "preset_morning"); store.addPreset("morning") } }, accent = C.Lime)
            Chip("+ SCHOOL NIGHT", false, onClick = { gated { Eggs.fire(store, "preset_schoolnight"); store.addPreset("schoolnight") } }, accent = C.Amber)
        }
        Spacer(Modifier.height(10.dp))

        SectionTitle("DAILY LIMITS", store.limits.size.toString() + " TOTAL")
        if (store.limits.isEmpty()) EmptyNote("No daily limits yet")
        for (l in store.limits) {
            KCard(accent = if (l.enabled) C.Cyan else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { Eggs.fire(store, "open_limit"); push(Route.LimitEdit(l.id)) } }
                    ) {
                        Text(store.targetLabel(l.target), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(l.minutes.toString() + " min a day", color = C.Muted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Toggle(l.enabled) { gated { store.toggleLimit(l.id) } }
                }
            }
        }
        PButton("+ NEW LIMIT", modifier = Modifier.fillMaxWidth()) {
            gated { Eggs.fire(store, "open_limit"); push(Route.LimitEdit(null)) }
        }
        Spacer(Modifier.height(14.dp))

        SectionTitle("GROUPS", store.groups.size.toString() + " TOTAL")
        if (store.groups.isEmpty()) EmptyNote("No groups yet")
        for (g in store.groups) {
            KCard(accent = if (g.enabled) C.byIdx(g.colorIdx) else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { Eggs.fire(store, "open_group"); push(Route.GroupEdit(g.id)) } }
                    ) {
                        Text(g.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        val count = if (g.members.size == 1) "1 app" else g.members.size.toString() + " apps"
                        val lim = if (g.dailyLimitMin > 0) " · " + g.dailyLimitMin + " min a day" else " · no daily limit"
                        Text(count + lim, color = C.Muted, fontSize = 11.sp)
                        Text("Block page: " + C.styleName(g.blockStyle), color = C.Dim, fontSize = 11.sp)
                        if (g.members.isNotEmpty()) {
                            val names = g.members.take(3).joinToString(", ") { store.targetLabel(it) }
                            val more = if (g.members.size > 3) " +" + (g.members.size - 3) + " more" else ""
                            Text(names + more, color = C.Dim, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Toggle(g.enabled) { gated { store.saveGroup(g.copy(enabled = !g.enabled)) } }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallBtn("ORDER ↑", C.Muted) { gated { Eggs.fire(store, "group_move"); store.moveGroup(g.id, -1) } }
                    Spacer(Modifier.width(6.dp))
                    SmallBtn("ORDER ↓", C.Muted) { gated { Eggs.fire(store, "group_move"); store.moveGroup(g.id, 1) } }
                }
            }
        }
        PButton("+ NEW GROUP", modifier = Modifier.fillMaxWidth()) {
            gated { Eggs.fire(store, "open_group"); push(Route.GroupEdit(null)) }
        }
        Spacer(Modifier.height(20.dp))
    }
}
