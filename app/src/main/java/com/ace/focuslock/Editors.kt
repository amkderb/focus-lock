package com.ace.focuslock

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppPickerScreen(
    title: String,
    multi: Boolean,
    allowGroups: Boolean,
    initial: Set<String>,
    confirmLabel: (Int) -> String,
    onBack: (() -> Unit)?,
    onSkip: (() -> Unit)? = null,
    onDone: (List<String>) -> Unit
) {
    val ctx = LocalContext.current
    val store = remember { Store.of(ctx) }
    val focus = LocalFocusManager.current
    val kb = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>().also { it.addAll(initial) } }
    val onboarding = onSkip != null

    LaunchedEffect(Unit) { Eggs.fire(store, "open_picker") }

    fun toggleKey(k: String) {
        if (selected.contains(k)) selected.remove(k) else selected.add(k)
    }

    fun quickPick(words: List<String>) {
        for (a in Apps.list(ctx)) {
            val hay = (a.label + " " + a.pkg).lowercase()
            if (words.any { hay.contains(it) }) {
                if (!selected.contains(a.pkg)) selected.add(a.pkg)
            }
        }
    }

    val rows = Apps.search(ctx, query)

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        ScreenHeader(title, onBack = onBack, right = if (multi) "${selected.size} SELECTED" else "")
        Field(value = query, onChange = {
            query = it
            if (it.isNotBlank()) {
                if (Apps.search(ctx, it).isEmpty()) Eggs.fire(store, "search_empty")
                else if (it.length >= 3) Eggs.fire(store, "search_hit")
            }
        }, label = "Search", desc = "Search apps field")
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            if (onboarding) {
                SectionTitle("QUICK PICKS", "ONE TAP")
                RowScroll {
                    Chip("SOCIAL", false, onClick = {
                        quickPick(listOf("instagram", "snapchat", "facebook", "twitter", "tiktok", "telegram", "messenger", "threads", "x.android"))
                    }, accent = C.Pink)
                    Chip("VIDEO", false, onClick = {
                        quickPick(listOf("youtube", "netflix", "twitch", "prime video", "shahid", "tiktok", "anime", "crunchyroll"))
                    }, accent = C.Rose)
                    Chip("GAMES", false, onClick = {
                        quickPick(listOf("game", "clash", "pubg", "freefire", "roblox", "minecraft", "candy", "car", "racing"))
                    }, accent = C.Violet)
                }
            }
            if (allowGroups && store.groups.isNotEmpty()) {
                SectionTitle("GROUPS")
                RowScroll {
                    for (g in store.groups) {
                        val key = "grp:" + g.id
                        Chip(g.name, selected.contains(key), onClick = {
                            if (multi) toggleKey(key) else onDone(listOf(key))
                        }, accent = C.byIdx(g.colorIdx))
                    }
                }
            }
            SectionTitle("APPS", if (query.isBlank()) "" else rows.size.toString() + " FOUND")
            if (rows.isEmpty()) EmptyNote("No app matches \"" + query + "\"")
            for (a in rows) {
                val key = a.pkg
                val sel = selected.contains(key)
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(C.Card)
                        .border(1.dp, if (sel) C.Mint else C.Border, RoundedCornerShape(14.dp))
                        .clickable {
                            if (multi) toggleKey(key) else onDone(listOf(key))
                            focus.clearFocus()
                            kb?.hide()
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = Apps.icon(ctx, key)
                    if (icon != null) {
                        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(30.dp))
                    } else {
                        Box(Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.pkg, color = C.Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (sel) C.Emerald else C.Card2)
                            .border(1.dp, if (sel) C.Mint else C.Border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (sel) "✓" else "", color = C.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (multi) {
            PButton(confirmLabel(selected.size), modifier = Modifier.fillMaxWidth()) { onDone(selected.toList()) }
        }
        if (onSkip != null) {
            Spacer(Modifier.height(8.dp))
            GhostButton("SKIP FOR NOW", modifier = Modifier.fillMaxWidth()) { onSkip() }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun ScheduleEditor(store: Store, id: String?, onBack: () -> Unit) {
    val existing = remember(id) { store.schedules.firstOrNull { it.id == id } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var days by remember { mutableStateOf(existing?.days ?: Days.ALL) }
    var startMin by remember { mutableStateOf(existing?.startMin ?: (19 * 60)) }
    var endMin by remember { mutableStateOf(existing?.endMin ?: (20 * 60)) }
    var targets by remember { mutableStateOf(existing?.targets?.toList() ?: emptyList<String>()) }
    var colorIdx by remember { mutableStateOf(existing?.colorIdx ?: 0) }
    var skipToday by remember { mutableStateOf(existing?.skipDate == todayKey()) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        AppPickerScreen(
            title = "PICK APPS & GROUPS",
            multi = true,
            allowGroups = true,
            initial = targets.toSet(),
            confirmLabel = { n -> "DONE ($n)" },
            onBack = { picking = false }
        ) { list ->
            targets = list
            picking = false
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader(
            if (existing == null) "NEW SCHEDULE" else "EDIT SCHEDULE",
            onBack = onBack,
            right = if (existing != null) "DELETE" else "",
            onRight = {
                if (existing != null) {
                    store.deleteSchedule(existing.id)
                    onBack()
                }
            }
        )
        Field(value = name, onChange = { name = it }, label = "Name", desc = "Schedule name field")
        Spacer(Modifier.height(10.dp))
        SectionTitle("DAYS", Days.label(days))
        RowScroll {
            for (i in 0 until 7) {
                val bit = Days.bits[i]
                Chip(Days.letters[i], days and bit != 0, onClick = { days = days xor bit }, accent = C.byIdx(colorIdx))
            }
        }
        RowScroll {
            Chip("EVERY DAY", days == Days.ALL, onClick = { days = Days.ALL })
            Chip("SUN-THU", days == Days.SCHOOL, onClick = { days = Days.SCHOOL })
            Chip("WEEKEND", days == Days.FRI or Days.SAT, onClick = { days = Days.FRI or Days.SAT })
        }
        Spacer(Modifier.height(6.dp))
        SectionTitle("TIME")
        KCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("START", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SmallBtn("START -", C.Muted) { startMin = (startMin + 24 * 60 - 30) % (24 * 60) }
                Spacer(Modifier.width(6.dp))
                Text(hhmm(startMin), color = C.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                SmallBtn("START +") { startMin = (startMin + 30) % (24 * 60) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("END", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SmallBtn("END -", C.Muted) { endMin = (endMin + 24 * 60 - 30) % (24 * 60) }
                Spacer(Modifier.width(6.dp))
                Text(hhmm(endMin), color = C.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                SmallBtn("END +") { endMin = (endMin + 30) % (24 * 60) }
            }
            if (startMin > endMin) {
                Text("Runs overnight into the next day", color = C.Amber, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        SwitchRow("Skip today", "This schedule stays off for the rest of today", skipToday) { skipToday = it }
        Spacer(Modifier.height(10.dp))
        SectionTitle("TARGETS", targets.size.toString() + " CHOSEN")
        KCard {
            Text(Rules.describeTargets(store, targets), color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            GhostButton("PICK APPS & GROUPS", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { picking = true }
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("COLOUR")
        RowScroll {
            val cols = listOf("EMERALD", "GOLD", "CYAN", "VIOLET", "PINK", "LIME", "BLUE", "AMBER")
            for (i in cols.indices) {
                Chip(cols[i], colorIdx == i, onClick = { colorIdx = i }, accent = C.byIdx(i))
            }
        }
        Spacer(Modifier.height(12.dp))
        PButton("SAVE SCHEDULE", modifier = Modifier.fillMaxWidth()) {
            val clean = name.trim().ifEmpty { "Lock" }
            store.saveSchedule(
                Schedule(
                    id = existing?.id ?: newId(),
                    name = clean,
                    days = days,
                    startMin = startMin,
                    endMin = endMin,
                    targets = targets.toMutableList(),
                    enabled = existing?.enabled ?: true,
                    colorIdx = colorIdx,
                    skipDate = if (skipToday) todayKey() else "",
                    exceptions = existing?.exceptions ?: emptyList()
                )
            )
            Eggs.fire(store, "sched_saved")
            onBack()
        }
        if (existing != null && existing.exceptions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("SKIPPED DATES: " + existing.exceptions.joinToString(", "), color = C.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            GhostButton("CLEAR SKIPPED DATES", modifier = Modifier.fillMaxWidth(), fg = C.Danger) {
                store.clearSkips(existing.id)
                Eggs.fire(store, "exception_clear")
                onBack()
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(8.dp))
            GhostButton("DUPLICATE SCHEDULE", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
                store.duplicateSchedule(existing.id)
                Eggs.fire(store, "dup_sched")
                onBack()
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun LimitEditor(store: Store, id: String?, onBack: () -> Unit) {
    val existing = remember(id) { store.limits.firstOrNull { it.id == id } }
    var target by remember { mutableStateOf(existing?.target ?: "") }
    var minutes by remember { mutableStateOf(existing?.minutes ?: 60) }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        AppPickerScreen(
            title = "PICK APP OR GROUP",
            multi = false,
            allowGroups = true,
            initial = if (target.isEmpty()) emptySet() else setOf(target),
            confirmLabel = { "DONE" },
            onBack = { picking = false }
        ) { list ->
            if (list.isNotEmpty()) target = list[0]
            picking = false
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader(
            if (existing == null) "NEW LIMIT" else "EDIT LIMIT",
            onBack = onBack,
            right = if (existing != null) "DELETE" else "",
            onRight = {
                if (existing != null) {
                    store.deleteLimit(existing.id)
                    onBack()
                }
            }
        )
        SectionTitle("TARGET")
        KCard {
            Text(if (target.isEmpty()) "No app chosen yet" else store.targetLabel(target), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            GhostButton("PICK APP OR GROUP", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { picking = true }
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("DAILY LIMIT", minutes.toString() + " MIN")
        RowScroll {
            for (m in listOf(15, 30, 45, 60, 90, 120)) {
                Chip("$m MIN", minutes == m, onClick = { minutes = m }, accent = C.Cyan)
            }
        }
        Text(minutes.toString() + " min a day, resets at midnight", color = C.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        SwitchRow("Enabled", "Count this limit", enabled) { enabled = it }
        Spacer(Modifier.height(12.dp))
        PButton("SAVE LIMIT", modifier = Modifier.fillMaxWidth()) {
            if (target.isNotEmpty()) {
                store.saveLimit(Limit(id = existing?.id ?: newId(), target = target, minutes = minutes, enabled = enabled))
                Eggs.fire(store, "limit_saved")
                onBack()
            }
        }
        if (target.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Pick an app or group first", color = C.Amber, fontSize = 11.sp)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun GroupEditor(store: Store, id: String?, onBack: () -> Unit) {
    val existing = remember(id) { store.groups.firstOrNull { it.id == id } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var colorIdx by remember { mutableStateOf(existing?.colorIdx ?: 1) }
    var members by remember { mutableStateOf(existing?.members?.toList() ?: emptyList<String>()) }
    var limitMin by remember { mutableStateOf(existing?.dailyLimitMin ?: 0) }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var blockStyle by remember { mutableStateOf(existing?.blockStyle ?: 0) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        AppPickerScreen(
            title = "PICK GROUP APPS",
            multi = true,
            allowGroups = false,
            initial = members.toSet(),
            confirmLabel = { n -> "DONE ($n)" },
            onBack = { picking = false }
        ) { list ->
            members = list
            picking = false
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader(
            if (existing == null) "NEW GROUP" else "EDIT GROUP",
            onBack = onBack,
            right = if (existing != null) "DELETE" else "",
            onRight = {
                if (existing != null) {
                    store.deleteGroup(existing.id)
                    onBack()
                }
            }
        )
        Field(value = name, onChange = { name = it }, label = "Group name", desc = "Group name field")
        Spacer(Modifier.height(10.dp))
        SectionTitle("COLOUR")
        RowScroll {
            val cols = listOf("EMERALD", "GOLD", "CYAN", "VIOLET", "PINK", "LIME", "BLUE", "AMBER")
            for (i in cols.indices) {
                Chip(cols[i], colorIdx == i, onClick = { colorIdx = i }, accent = C.byIdx(i))
            }
        }
        Spacer(Modifier.height(6.dp))
        SectionTitle("APPS", members.size.toString() + " CHOSEN")
        KCard {
            val names = if (members.isEmpty()) "No apps yet" else {
                val head = members.take(3).joinToString(", ") { store.targetLabel(it) }
                if (members.size > 3) head + " +" + (members.size - 3) + " more" else head
            }
            Text(names, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            GhostButton("PICK APPS", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { picking = true }
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("GROUP DAILY LIMIT", if (limitMin == 0) "OFF" else limitMin.toString() + " MIN")
        RowScroll {
            Chip("OFF", limitMin == 0, onClick = { limitMin = 0 }, accent = C.Cyan)
            for (m in listOf(30, 60, 90, 120)) {
                Chip("$m MIN", limitMin == m, onClick = { limitMin = m }, accent = C.Cyan)
            }
        }
        Spacer(Modifier.height(6.dp))
        SectionTitle("BLOCK PAGE", C.styleName(blockStyle))
        RowScroll {
            val styles = listOf("SYSTEM", "MONARCH", "SHADOW", "CRIMSON", "OCEAN", "EMBER")
            for (i in styles.indices) {
                Chip(styles[i], blockStyle == i, onClick = {
                    blockStyle = i
                    Eggs.fire(store, "style_set")
                }, accent = C.styleColor(i))
            }
        }
        SwitchRow("Enabled", "Count this group", enabled) { enabled = it }
        Spacer(Modifier.height(12.dp))
        PButton("SAVE GROUP", modifier = Modifier.fillMaxWidth()) {
            store.saveGroup(
                Group(
                    id = existing?.id ?: newId(),
                    name = name.trim().ifEmpty { "Group" },
                    colorIdx = colorIdx,
                    members = members.toMutableList(),
                    dailyLimitMin = limitMin,
                    enabled = enabled,
                    blockStyle = blockStyle
                )
            )
            Eggs.fire(store, "group_saved")
            onBack()
        }
        Spacer(Modifier.height(20.dp))
    }
}
