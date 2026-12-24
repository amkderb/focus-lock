package com.ace.focuslock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar

data class Egg(val id: String, val hint: String, val tag: String, val title: String)

object EggUi {
    var banner by mutableStateOf<String?>(null)
    var bannerAt by mutableStateOf(0L)
}

object Eggs {

    private val catalog = ArrayList<Egg>()
    private val byEvent = HashMap<String, MutableList<String>>()

    private fun add(event: String, title: String, vararg hints: String) {
        var n = byEvent[event]?.size ?: 0
        for (h in hints) {
            n += 1
            val id = event + "_" + n
            catalog.add(Egg(id, h, event, title))
            byEvent.getOrPut(event) { ArrayList() }.add(id)
        }
    }

    init {
        // --- the title and the logo notice taps (22) ---
        add("tap_title", "Title Tap", "The title is listening", "Five taps on FOCUS LOCK", "Ten taps deep", "Fifteen and it hums", "Twenty taps: the System wakes", "Twenty-five taps", "Thirty: evolution", "Thirty-five", "Forty taps: gate open", "Forty-five", "Fifty taps: shadow", "Fifty-five", "Sixty: the title bows")
        add("tap_logo", "Logo Tap", "The lock glyph can feel that", "Tap the lock on the first screen twice", "Three taps on the lock", "Four taps on the lock", "Five taps on the lock", "Six taps on the lock", "Seven taps on the lock", "Eight taps on the lock", "Nine taps on the lock", "Ten taps on the lock")
        // --- screens opened (20) ---
        add("open_home", "Home Gate", "Home, sweet home", "The home ring glows again and again", "Home after ten visits")
        add("open_rules", "Rules Gate", "Rules first", "A second look at the rules")
        add("open_stats", "Stats Gate", "Numbers never lie", "Come back to PROGRESS")
        add("open_settings", "Settings Gate", "Behind the wall", "Settings twice")
        add("open_gate", "Math Gate", "Solve one equation", "Another math check", "Five gates deep", "Ten gates: the math respects you", "Twenty gates")
        add("open_picker", "Picker Gate", "Choose your distractions", "Pick again")
        add("open_sched", "Schedule Gate", "Build a window", "Edit a schedule")
        add("open_limit", "Limit Gate", "Set a ceiling", "Edit a limit")
        add("open_group", "Group Gate", "Gather them", "Edit a group")
        // --- block page (10) ---
        add("block_demo", "Block Page", "Try the block screen", "Preview twice", "Preview again and again")
        add("quote_next", "Quote Spinner", "Ask for another quote", "Another quote, twice", "Another quote, three times", "Four quotes deep")
        add("dino", "Dino Jump", "Tap to make the dino jump", "Jump ten times", "Jump twenty times")
        // --- rules built (10) ---
        add("sched_saved", "Schedule Saved", "Save your first schedule", "Two schedules saved", "Three schedules saved", "Five schedules saved")
        add("limit_saved", "Limit Saved", "Save a daily limit", "Two limits saved", "Three limits saved")
        add("group_saved", "Group Saved", "Save a group", "Two groups saved", "Three groups saved")
        // --- sessions and switches (14) ---
        add("session_start", "Session Start", "Start a focus session", "Start two sessions", "Start three sessions", "Start four sessions", "Start five sessions")
        add("session_end", "Session End", "End a session", "End two sessions")
        add("strict_toggle", "Strict Switch", "Flip strict mode", "Flip strict mode again", "Flip strict mode a third time", "Flip strict mode a fourth time")
        add("master_toggle", "Master Switch", "Pause everything", "Pause twice", "Pause three times")
        add("pause", "Pause Confirm", "Read the pause warning", "Confirm a pause twice")
        // --- quotes manager (4) ---
        add("quote_add", "Own Quote", "Add your own quote", "Add two own quotes", "Add three own quotes")
        add("quote_del", "Quote Delete", "Remove one of your quotes")
        // --- presets, skip, reorder, style, emergency (11) ---
        add("preset_prayer", "Prayer Preset", "Add the Prayer preset")
        add("preset_work", "Work Preset", "Add the Work preset")
        add("skip_day", "Skip Day", "Skip a schedule for today", "Skip a schedule twice")
        add("unskip_day", "Unskip Day", "Unskip a schedule")
        add("group_move", "Group Order", "Move a group", "Move a group again")
        add("style_set", "Block Style", "Give a group its own block page", "Change a block style twice")
        add("emerg_add", "Emergency Contact", "Add an emergency number", "Add two emergency numbers")
        add("emerg_del", "Contact Removed", "Remove an emergency number")
        // --- picker searches (5) ---
        add("search_empty", "Empty Search", "Search for nothing real", "Search for nothing again")
        add("search_hit", "Search Hit", "Find Camera in the picker", "Find Clock in the picker", "Find an app by typing")
        // --- gate (7) ---
        add("gate_wrong", "Wrong Answer", "Get the math wrong once", "Get the math wrong twice")
        add("gate_pass", "Gate Passed", "Solve the math gate", "Solve two gates", "Solve three gates", "Solve four gates", "Solve five gates")
        // --- stats and egg hunt (6) ---
        add("weekly_goal", "Weekly Goal", "Change the weekly goal", "Change the weekly goal twice")
        add("egg_hint", "Today's Hint", "Tap today's hint", "Tap today's hint twice")
        add("eggs_log", "Egg Log", "Open the egg log", "Open the egg log twice")
        // --- time of day (8) ---
        add("morning", "Early Bird", "Open Focus Lock in the early morning", "Early morning again")
        add("night", "Night Owl", "Open Focus Lock late at night", "Late night again")
        add("friday", "Friday", "Open Focus Lock on a Friday")
        add("weekend", "Weekend", "Open Focus Lock on a weekend")
        add("day1", "Day One", "Open Focus Lock on the 1st of a month")
        add("day28", "Day 28", "Open Focus Lock on the 28th of a month")
        // --- 1.2 additions ---
        add("stats_export", "Stats Export", "Export the numbers", "Export them twice")
        add("backup_copy", "Backup Copy", "Copy your backup")
        add("backup_restore", "Backup Restore", "Restore from a backup")
        add("dup_sched", "Schedule Copy", "Duplicate a schedule", "Duplicate another")
        add("bg_set", "Block Background", "Change the block background", "Change it again", "Third background")
        add("pause_cooldown", "Cooldown Hit", "Hit the pause cooldown", "Hit it twice")
        // --- 1.3 additions ---
        add("daily_goal", "Daily Goal", "Pick a daily focus goal", "Change the daily goal twice")
        add("deep_work", "Deep Work", "Start a Deep Work session")
        add("preset_reading", "Reading Preset", "Add the Reading preset")
        add("preset_gaming", "Gaming Off", "Add the Gaming Off preset")
        add("exception_set", "Skip Ahead", "Skip the next run of a schedule", "Skip two next runs")
        add("exception_clear", "Clear Skips", "Clear skipped dates")
        add("freeze_used", "Streak Freeze", "Freeze yesterday's streak", "Freeze it twice")
        add("block_csv", "Block Export", "Export the block log")
        // --- 1.4 additions ---
        add("weekend_goal", "Weekend Goal", "Pick a different goal for the weekend", "Change the weekend goal twice")
        add("block_detail", "Block Ledger", "Open the full block log", "Open it twice")
        add("block_filter", "App Filter", "Filter the block log by app")
        add("report_card", "Report Card", "Save the weekly report card", "Save it twice")
        add("preset_morning", "Morning Preset", "Add the Morning preset")
        add("preset_schoolnight", "School Night Preset", "Add the School Night preset")
        add("dino_play", "Dino Run Over", "Finish one dino run")
        add("tile_tap", "Quick Tile", "Start a session from the quick tile")
        // --- 1.5 additions ---
        add("mode_apply", "Focus Mode", "Apply a focus mode", "Apply a mode twice")
        add("mode_saved", "Mode Saved", "Save the current setup as a mode")
        add("mode_delete", "Mode Removed", "Delete a focus mode")
        add("remind_on", "Reminder On", "Turn on the session reminder", "Turn it on again")
        add("remind_off", "Reminder Off", "Turn the reminder back off")
        add("quote_cat", "Quote Category", "Pick a quote category", "Pick another quote category")
        add("quote_shuffle", "Quote Shuffle", "Flip quote shuffle")
        add("block_day", "Day Filter", "Filter the block log by day")
        add("settings_export", "Settings Export", "Export your settings")
        add("screen_time", "Screen Time", "Refresh the screen time view", "Refresh it again")
    }

    val all: List<Egg> get() = catalog
    val total: Int get() = catalog.size
    fun num(egg: Egg): Int = catalog.indexOf(egg) + 1

    fun found(store: Store, id: String): Boolean = store.eggsFound.containsKey(id)
    fun foundCount(store: Store): Int = catalog.count { store.eggsFound.containsKey(it.id) }

    private val lines = listOf(
        "Hidden clause unlocked. The System approves.",
        "You found something nobody told you about.",
        "A tiny gate opened and closed behind you.",
        "The shadows noticed that.",
        "Bonus quest complete. No reward but this.",
        "SYSTEM: curiosity stat +1",
        "The System logs this and tells no one.",
        "That is one secret scratched off the list.",
        "A ripple in the ink.",
        "Shadow soldiers applaud quietly.",
        "Achievement inscribed in small print.",
        "The gate was always open.",
        "You looked closely. Rare skill.",
        "The System keeps a private ledger."
    )

    private fun revealText(id: String): String = lines[(id.hashCode() and 0x7FFFFFFF) % lines.size]

    fun fire(store: Store, event: String): Boolean {
        val list = byEvent[event] ?: return false
        val next = list.firstOrNull { !store.eggsFound.containsKey(it) } ?: return false
        store.eggsFound[next] = System.currentTimeMillis()
        store.persist()
        EggUi.banner = revealText(next)
        EggUi.bannerAt = System.currentTimeMillis()
        return true
    }

    fun timeCheck(store: Store) {
        val c = Calendar.getInstance()
        val h = c.get(Calendar.HOUR_OF_DAY)
        val dow = c.get(Calendar.DAY_OF_WEEK)
        val d = c.get(Calendar.DAY_OF_MONTH)
        if (h in 4..7) fire(store, "morning")
        if (h >= 22 || h < 4) fire(store, "night")
        if (dow == Calendar.FRIDAY) fire(store, "friday")
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) fire(store, "weekend")
        if (d == 1) fire(store, "day1")
        if (d == 28) fire(store, "day28")
    }

    fun dailyHint(store: Store): String {
        val unfound = catalog.filter { !store.eggsFound.containsKey(it.id) }
        if (unfound.isEmpty()) return "All eggs found. The System has nothing left to hide."
        val c = Calendar.getInstance()
        val day = c.get(Calendar.DAY_OF_YEAR) + c.get(Calendar.YEAR) * 366
        return unfound[day % unfound.size].hint
    }
}

@Composable
fun EggOverlay() {
    val msg = EggUi.banner
    if (msg != null) {
        LaunchedEffect(EggUi.bannerAt) {
            delay(2800)
            EggUi.banner = null
        }
        Box(Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card)
                    .border(1.5.dp, C.Gold, RoundedCornerShape(14.dp)).padding(14.dp)
            ) {
                Text("[SYSTEM]", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(4.dp))
                Text(msg, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun EggLogScreen(store: Store, onBack: () -> Unit) {
    LaunchedEffect(Unit) { Eggs.fire(store, "eggs_log") }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        ScreenHeader("EGG LOG", onBack = onBack, right = "${Eggs.foundCount(store)}/${Eggs.total}")
        Text(
            "Hidden eggs found by tapping, exploring and just using the app. Found ones are scratched off; the rest stay as ??? slots. Today's hint sits in Settings.",
            color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp)
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(Eggs.all) { e ->
                val at = store.eggsFound[e.id]
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (at != null) C.Card2 else C.Card)
                        .border(1.dp, if (at != null) C.Gold.copy(alpha = 0.6f) else C.Border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#" + Eggs.num(e).toString().padStart(3, '0'),
                        color = C.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(42.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        if (at != null) {
                            Text("✓ " + e.title, color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("found " + dateLabel(at), color = C.Muted, fontSize = 10.sp)
                        } else {
                            Text("???", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
