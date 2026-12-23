package com.ace.focuslock

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RulesScreen(store: Store, gated: ((() -> Unit) -> Unit), push: (Route) -> Unit) {
    val schedules = store.schedules.filter { !it.isSession }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("RULES & LIMITS", right = schedules.count { it.enabled }.toString() + " ON")

        SectionTitle("SCHEDULES", schedules.size.toString() + " TOTAL")
        if (schedules.isEmpty()) EmptyNote("No schedules yet")
        for (s in schedules) {
            KCard(accent = if (s.enabled) C.byIdx(s.colorIdx) else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { push(Route.ScheduleEdit(s.id)) } }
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
            }
        }
        PButton("+ NEW SCHEDULE", modifier = Modifier.fillMaxWidth()) {
            gated { push(Route.ScheduleEdit(null)) }
        }
        Spacer(Modifier.height(14.dp))

        SectionTitle("DAILY LIMITS", store.limits.size.toString() + " TOTAL")
        if (store.limits.isEmpty()) EmptyNote("No daily limits yet")
        for (l in store.limits) {
            KCard(accent = if (l.enabled) C.Cyan else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { push(Route.LimitEdit(l.id)) } }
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
            gated { push(Route.LimitEdit(null)) }
        }
        Spacer(Modifier.height(14.dp))

        SectionTitle("GROUPS", store.groups.size.toString() + " TOTAL")
        if (store.groups.isEmpty()) EmptyNote("No groups yet")
        for (g in store.groups) {
            KCard(accent = if (g.enabled) C.byIdx(g.colorIdx) else C.Border, modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { gated { push(Route.GroupEdit(g.id)) } }
                    ) {
                        Text(g.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        val count = if (g.members.size == 1) "1 app" else g.members.size.toString() + " apps"
                        val lim = if (g.dailyLimitMin > 0) " · " + g.dailyLimitMin + " min a day" else " · no daily limit"
                        Text(count + lim, color = C.Muted, fontSize = 11.sp)
                        if (g.members.isNotEmpty()) {
                            val names = g.members.take(3).joinToString(", ") { store.targetLabel(it) }
                            val more = if (g.members.size > 3) " +" + (g.members.size - 3) + " more" else ""
                            Text(names + more, color = C.Dim, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Toggle(g.enabled) { gated { store.saveGroup(g.copy(enabled = !g.enabled)) } }
                }
            }
        }
        PButton("+ NEW GROUP", modifier = Modifier.fillMaxWidth()) {
            gated { push(Route.GroupEdit(null)) }
        }
        Spacer(Modifier.height(20.dp))
    }
}
