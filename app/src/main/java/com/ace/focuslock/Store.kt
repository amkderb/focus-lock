package com.ace.focuslock

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.jvm.JvmName

class Store private constructor(private val app: Context) {

    companion object {
        const val FOCUS_DAY_SEC = 600
        const val PAUSE_COOLDOWN_MS = 30 * 60 * 1000L

        @Volatile
        private var inst: Store? = null

        fun of(ctx: Context): Store {
            val cur = inst
            if (cur != null) return cur
            synchronized(Store::class.java) {
                val again = inst
                if (again != null) return again
                val made = Store(ctx.applicationContext)
                inst = made
                return made
            }
        }
    }

    private val sp: SharedPreferences = app.getSharedPreferences("focuslock", Context.MODE_PRIVATE)

    val schedules = mutableStateListOf<Schedule>()
    val limits = mutableStateListOf<Limit>()
    val groups = mutableStateListOf<Group>()
    val customQuotes = mutableStateListOf<String>()
    val emergencyContacts = mutableStateListOf<EmergencyContact>()
    val sessionLog = mutableStateListOf<SessionRecord>()
    val blockLog = mutableStateListOf<BlockAttempt>()
    val eggsFound = mutableStateMapOf<String, Long>()
    val focusModes = mutableStateListOf<FocusMode>()
    val weekGoals = mutableStateMapOf<String, Int>()

    var onboarded by mutableStateOf(false)
    var strict by mutableStateOf(true)
    var masterOn by mutableStateOf(true)
    var allowCalls by mutableStateOf(true)
    var blockNotify by mutableStateOf(true)
    var quoteIdx by mutableStateOf(0)
    var weeklyGoalMin by mutableStateOf(120)
    var pauseCount by mutableStateOf(0)
    var lastPauseAt by mutableStateOf(0L)
    var lastSummary by mutableStateOf<SessionSummary?>(null)
    var blockBg by mutableStateOf(0)
    var dailyGoalMin by mutableStateOf(10)
    var freezesLeft by mutableStateOf(2)
    var freezeMonth by mutableStateOf("")
    var weekendGoalMin by mutableStateOf(0)
    var dinoPlays by mutableStateOf(0)
    var dinoLevelBest by mutableStateOf(1)
    var quoteCat by mutableStateOf("ALL")
    var quoteShuffle by mutableStateOf(false)
    var remindBefore by mutableStateOf(0)

    val frozenDays = mutableStateMapOf<String, Boolean>()

    var todayFocusSec by mutableStateOf(0)
    var focusDayKey by mutableStateOf(todayKey())
    var streak by mutableStateOf(0)
    var longest by mutableStateOf(0)
    var totalBlocked by mutableStateOf(0)
    var blockedToday by mutableStateOf(0)
    var blockedDayKey by mutableStateOf(todayKey())
    var brokenLocks by mutableStateOf(0)
    var dinoBest by mutableStateOf(0)

    val blockedByApp = mutableStateMapOf<String, Int>()
    val focusDays = mutableStateMapOf<String, Int>()

    private var focusDirty = 0

    init {
        defaultEmergencies()
        load()
    }

    private fun defaultEmergencies() {
        emergencyContacts.clear()
        emergencyContacts.add(EmergencyContact("Police", "122"))
        emergencyContacts.add(EmergencyContact("Ambulance", "123"))
        emergencyContacts.add(EmergencyContact("Fire", "180"))
    }

    // ---------- loading and saving ----------

    private fun load() {
        val raw = sp.getString("state", null)
        if (raw == null || raw.isEmpty()) {
            seed()
            persist()
            return
        }
        try {
            val o = JSONObject(raw)
            onboarded = o.optBoolean("onboarded", false)
            strict = o.optBoolean("strict", true)
            masterOn = o.optBoolean("master", true)
            allowCalls = o.optBoolean("allowCalls", true)
            blockNotify = o.optBoolean("blockNotify", true)
            quoteIdx = o.optInt("quote", 0)
            totalBlocked = o.optInt("totalBlocked", 0)
            brokenLocks = o.optInt("broken", 0)
            dinoBest = o.optInt("dinoBest", 0)
            longest = o.optInt("longest", 0)
            weeklyGoalMin = o.optInt("weeklyGoal", 120)
            pauseCount = o.optInt("pauses", 0)
            lastPauseAt = o.optLong("lastPause", 0L)
            blockBg = o.optInt("blockBg", 0)
            dailyGoalMin = o.optInt("dailyGoal", 10).coerceIn(5, 240)
            freezesLeft = o.optInt("freezes", 2).coerceIn(0, 2)
            freezeMonth = o.optString("freezeMonth", monthKey())
            weekendGoalMin = o.optInt("weekendGoal", 0).coerceIn(0, 240)
            dinoPlays = o.optInt("dinoPlays", 0)
            dinoLevelBest = o.optInt("dinoLevelBest", 1).coerceAtLeast(1)
            quoteCat = o.optString("quoteCat", "ALL")
            quoteShuffle = o.optBoolean("quoteShuffle", false)
            remindBefore = o.optInt("remindBefore", 0).coerceIn(0, 60)
            refillFreezesIfNeeded()

            val sch = o.optJSONArray("schedules") ?: JSONArray()
            for (i in 0 until sch.length()) schedules.add(Schedule.from(sch.getJSONObject(i)))
            val lim = o.optJSONArray("limits") ?: JSONArray()
            for (i in 0 until lim.length()) limits.add(Limit.from(lim.getJSONObject(i)))
            val grp = o.optJSONArray("groups") ?: JSONArray()
            for (i in 0 until grp.length()) groups.add(Group.from(grp.getJSONObject(i)))
            val fm = o.optJSONArray("modes") ?: JSONArray()
            for (i in 0 until fm.length()) focusModes.add(FocusMode.from(fm.getJSONObject(i)))
            val wg = o.optJSONObject("weekGoals") ?: JSONObject()
            val wit = wg.keys()
            while (wit.hasNext()) {
                val k = wit.next()
                weekGoals[k] = wg.optInt(k, 0)
            }

            customQuotes.clear()
            val cq = o.optJSONArray("customQuotes") ?: JSONArray()
            for (i in 0 until cq.length()) customQuotes.add(cq.optString(i))

            val em = o.optJSONArray("emergency")
            if (em != null) {
                emergencyContacts.clear()
                for (i in 0 until em.length()) emergencyContacts.add(EmergencyContact.from(em.getJSONObject(i)))
            }

            val sl = o.optJSONArray("sessionLog") ?: JSONArray()
            for (i in 0 until sl.length()) sessionLog.add(SessionRecord.from(sl.getJSONObject(i)))
            val bl = o.optJSONArray("blockLog") ?: JSONArray()
            for (i in 0 until bl.length()) blockLog.add(BlockAttempt.from(bl.getJSONObject(i)))

            val eggs = o.optJSONObject("eggs") ?: JSONObject()
            val eit = eggs.keys()
            while (eit.hasNext()) {
                val k = eit.next()
                eggsFound[k] = eggs.optLong(k, 0L)
            }

            val sum = o.optJSONObject("lastSummary")
            if (sum != null) lastSummary = SessionSummary.from(sum)

            val days = o.optJSONObject("days") ?: JSONObject()
            val dit = days.keys()
            while (dit.hasNext()) {
                val k = dit.next()
                focusDays[k] = days.optInt(k, 0)
            }
            val byApp = o.optJSONObject("blockedByApp") ?: JSONObject()
            val bit = byApp.keys()
            while (bit.hasNext()) {
                val k = bit.next()
                blockedByApp[k] = byApp.optInt(k, 0)
            }
            val frz = o.optJSONObject("frozen") ?: JSONObject()
            val fit = frz.keys()
            while (fit.hasNext()) {
                val k = fit.next()
                frozenDays[k] = frz.optBoolean(k, true)
            }
            focusDayKey = o.optString("focusDay", todayKey())
            blockedDayKey = o.optString("blockedDay", todayKey())
            todayFocusSec = focusDays[focusDayKey] ?: 0
            blockedToday = 0
            finalizeExpired(System.currentTimeMillis())
            recomputeStreak()
        } catch (t: Throwable) {
            seed()
        }
    }

    private fun seed() {
        groups.clear()
        val gid = newId()
        groups.add(Group(id = gid, name = "Distractions", colorIdx = 0, members = ArrayList(), dailyLimitMin = 0, enabled = true))
        val distract = "grp:" + gid
        schedules.clear()
        schedules.add(Schedule(id = newId(), name = "Study", days = Days.SCHOOL, startMin = 16 * 60, endMin = 18 * 60, targets = arrayListOf(distract), enabled = true, colorIdx = 0))
        schedules.add(Schedule(id = newId(), name = "Sleep", days = Days.ALL, startMin = 22 * 60, endMin = 6 * 60, targets = arrayListOf(distract), enabled = true, colorIdx = 3))
        schedules.add(Schedule(id = newId(), name = "School", days = Days.SCHOOL, startMin = 8 * 60, endMin = 14 * 60, targets = ArrayList(), enabled = false, colorIdx = 5))
        schedules.add(Schedule(id = newId(), name = "Prayer", days = Days.ALL, startMin = 13 * 60, endMin = 13 * 60 + 30, targets = arrayListOf(distract), enabled = false, colorIdx = 1))
        schedules.add(Schedule(id = newId(), name = "Work", days = Days.SCHOOL, startMin = 9 * 60, endMin = 17 * 60, targets = arrayListOf(distract), enabled = false, colorIdx = 2))
        limits.clear()
        customQuotes.clear()
        sessionLog.clear()
        blockLog.clear()
        eggsFound.clear()
        lastSummary = null
        weeklyGoalMin = 120
        pauseCount = 0
        lastPauseAt = 0L
        dailyGoalMin = 10
        freezesLeft = 2
        freezeMonth = monthKey()
        weekendGoalMin = 0
        dinoPlays = 0
        dinoLevelBest = 1
        quoteCat = "ALL"
        quoteShuffle = false
        remindBefore = 0
        weekGoals.clear()
        focusModes.clear()
        val studyId = schedules.firstOrNull { it.name == "Study" }?.id ?: ""
        val sleepId = schedules.firstOrNull { it.name == "Sleep" }?.id ?: ""
        focusModes.add(FocusMode(id = newId(), name = "Study", colorIdx = 0, scheduleIds = listOf(studyId), groupIds = listOf(gid), sessionMin = 0))
        focusModes.add(FocusMode(id = newId(), name = "Sleep", colorIdx = 3, scheduleIds = listOf(sleepId), groupIds = listOf(gid), sessionMin = 0))
        focusModes.add(FocusMode(id = newId(), name = "Quick Focus", colorIdx = 1, scheduleIds = emptyList(), groupIds = listOf(gid), sessionMin = 25))
        frozenDays.clear()
        defaultEmergencies()
    }

    fun persist() {
        val o = JSONObject()
        o.put("onboarded", onboarded)
        o.put("strict", strict)
        o.put("master", masterOn)
        o.put("allowCalls", allowCalls)
        o.put("blockNotify", blockNotify)
        o.put("quote", quoteIdx)
        o.put("totalBlocked", totalBlocked)
        o.put("broken", brokenLocks)
        o.put("dinoBest", dinoBest)
        o.put("longest", longest)
        o.put("weeklyGoal", weeklyGoalMin)
        o.put("pauses", pauseCount)
        o.put("lastPause", lastPauseAt)
        o.put("blockBg", blockBg)
        o.put("dailyGoal", dailyGoalMin)
        o.put("freezes", freezesLeft)
        o.put("freezeMonth", freezeMonth)
        o.put("weekendGoal", weekendGoalMin)
        o.put("dinoPlays", dinoPlays)
        o.put("dinoLevelBest", dinoLevelBest)
        o.put("quoteCat", quoteCat)
        o.put("quoteShuffle", quoteShuffle)
        o.put("remindBefore", remindBefore)
        o.put("streak", streak)
        o.put("focusDay", focusDayKey)
        o.put("blockedDay", blockedDayKey)
        val sch = JSONArray()
        for (s in schedules) sch.put(s.toJson())
        o.put("schedules", sch)
        val lim = JSONArray()
        for (l in limits) lim.put(l.toJson())
        o.put("limits", lim)
        val grp = JSONArray()
        for (g in groups) grp.put(g.toJson())
        o.put("groups", grp)
        val fm = JSONArray()
        for (m in focusModes) fm.put(m.toJson())
        o.put("modes", fm)
        weekGoals[weekKeyOf(System.currentTimeMillis())] = weeklyGoalMin
        val wg = JSONObject()
        for (e in weekGoals.entries.sortedBy { it.key }.toList().takeLast(12)) wg.put(e.key, e.value)
        o.put("weekGoals", wg)
        val cq = JSONArray()
        for (q in customQuotes) cq.put(q)
        o.put("customQuotes", cq)
        val em = JSONArray()
        for (e in emergencyContacts) em.put(e.toJson())
        o.put("emergency", em)
        val sl = JSONArray()
        for (r in sessionLog.takeLast(40)) sl.put(r.toJson())
        o.put("sessionLog", sl)
        val bl = JSONArray()
        for (b in blockLog.takeLast(60)) bl.put(b.toJson())
        o.put("blockLog", bl)
        val eggs = JSONObject()
        for ((k, v) in eggsFound) eggs.put(k, v)
        o.put("eggs", eggs)
        lastSummary?.let { o.put("lastSummary", it.toJson()) }
        val days = JSONObject()
        for ((k, v) in focusDays) days.put(k, v)
        o.put("days", days)
        val byApp = JSONObject()
        for ((k, v) in blockedByApp) byApp.put(k, v)
        o.put("blockedByApp", byApp)
        val frz = JSONObject()
        for ((k, v) in frozenDays) frz.put(k, v)
        o.put("frozen", frz)
        sp.edit().putString("state", o.toString()).apply()
        try { FocusWidget.refresh(app) } catch (t: Throwable) { }
        try { ReminderScheduler.reschedule(app, this) } catch (t: Throwable) { }
    }

    // ---------- edits ----------

    @JvmName("applyOnboarded")
    fun setOnboarded(v: Boolean) {
        onboarded = v
        persist()
    }

    @JvmName("applyStrict")
    fun setStrict(v: Boolean) {
        strict = v
        persist()
    }

    fun setMaster(v: Boolean) {
        if (!v && masterOn) {
            pauseCount += 1
            lastPauseAt = System.currentTimeMillis()
        }
        masterOn = v
        persist()
    }

    @JvmName("applyAllowCalls")
    fun setAllowCalls(v: Boolean) {
        allowCalls = v
        persist()
    }

    @JvmName("applyBlockNotify")
    fun setBlockNotify(v: Boolean) {
        blockNotify = v
        persist()
    }

    fun saveSchedule(s: Schedule) {
        val i = schedules.indexOfFirst { it.id == s.id }
        if (i >= 0) schedules[i] = s else schedules.add(s)
        persist()
    }

    fun deleteSchedule(id: String) {
        schedules.removeAll { it.id == id }
        persist()
    }

    fun toggleSchedule(id: String) {
        val i = schedules.indexOfFirst { it.id == id }
        if (i >= 0) {
            val s = schedules[i]
            schedules[i] = s.copy(enabled = !s.enabled)
            persist()
        }
    }

    fun toggleSkipToday(id: String) {
        val i = schedules.indexOfFirst { it.id == id }
        if (i >= 0) {
            val s = schedules[i]
            val today = todayKey()
            schedules[i] = s.copy(skipDate = if (s.skipDate == today) "" else today)
            persist()
        }
    }

    fun addPreset(kind: String) {
        val gid = groups.firstOrNull()?.id
        val distract = if (gid != null) arrayListOf("grp:$gid") else ArrayList()
        val s = when (kind) {
            "prayer" -> Schedule(id = newId(), name = "Prayer", days = Days.ALL, startMin = 13 * 60, endMin = 13 * 60 + 30, targets = distract, enabled = true, colorIdx = 1)
            "work" -> Schedule(id = newId(), name = "Work", days = Days.SCHOOL, startMin = 9 * 60, endMin = 17 * 60, targets = distract, enabled = true, colorIdx = 2)
            "reading" -> Schedule(id = newId(), name = "Reading", days = Days.ALL, startMin = 20 * 60, endMin = 21 * 60, targets = distract, enabled = true, colorIdx = 4)
            "gaming" -> Schedule(id = newId(), name = "Gaming off", days = Days.ALL, startMin = 18 * 60, endMin = 19 * 60, targets = distract, enabled = true, colorIdx = 5)
            "morning" -> Schedule(id = newId(), name = "Morning", days = Days.ALL, startMin = 6 * 60, endMin = 7 * 60, targets = distract, enabled = true, colorIdx = 6)
            "schoolnight" -> Schedule(id = newId(), name = "School Night", days = Days.SCHOOL, startMin = 21 * 60, endMin = 22 * 60, targets = distract, enabled = true, colorIdx = 7)
            else -> Schedule(id = newId(), name = "Evening", days = Days.ALL, startMin = 20 * 60, endMin = 22 * 60, targets = distract, enabled = true, colorIdx = 3)
        }
        schedules.add(s)
        persist()
    }

    fun saveLimit(l: Limit) {
        val i = limits.indexOfFirst { it.id == l.id }
        if (i >= 0) limits[i] = l else limits.add(l)
        persist()
    }

    fun deleteLimit(id: String) {
        limits.removeAll { it.id == id }
        persist()
    }

    fun toggleLimit(id: String) {
        val i = limits.indexOfFirst { it.id == id }
        if (i >= 0) {
            val l = limits[i]
            limits[i] = l.copy(enabled = !l.enabled)
            persist()
        }
    }

    fun saveGroup(g: Group) {
        val i = groups.indexOfFirst { it.id == g.id }
        if (i >= 0) groups[i] = g else groups.add(g)
        persist()
    }

    fun moveGroup(id: String, dir: Int) {
        val i = groups.indexOfFirst { it.id == id }
        val j = i + dir
        if (i < 0 || j < 0 || j >= groups.size) return
        val a = groups[i]
        groups[i] = groups[j]
        groups[j] = a
        persist()
    }

    fun deleteGroup(id: String) {
        groups.removeAll { it.id == id }
        val drop = "grp:$id"
        for (i in schedules.indices) {
            val s = schedules[i]
            if (s.targets.contains(drop)) schedules[i] = s.copy(targets = ArrayList(s.targets.filter { it != drop }))
        }
        limits.removeAll { it.target == drop }
        persist()
    }

    fun group(id: String): Group? = groups.firstOrNull { it.id == id }

    fun addQuote(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        customQuotes.add(t)
        persist()
    }

    fun removeQuote(i: Int) {
        if (i in customQuotes.indices) {
            customQuotes.removeAt(i)
            persist()
        }
    }

    fun addEmergency(name: String, number: String) {
        val n = name.trim().ifEmpty { "Contact" }
        val num = number.trim()
        if (num.isEmpty()) return
        emergencyContacts.add(EmergencyContact(n, num))
        persist()
    }

    fun removeEmergency(i: Int) {
        if (i in emergencyContacts.indices) {
            emergencyContacts.removeAt(i)
            persist()
        }
    }

    fun setWeeklyGoal(min: Int) {
        weeklyGoalMin = min.coerceIn(30, 1200)
        persist()
    }

    fun setDailyGoal(min: Int) {
        dailyGoalMin = min.coerceIn(5, 240)
        persist()
    }

    fun dailyGoalSec(): Int = dailyGoalMin * 60

    fun isWeekend(): Boolean {
        val d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return d == Calendar.FRIDAY || d == Calendar.SATURDAY
    }

    fun todayGoalMin(): Int = if (isWeekend() && weekendGoalMin > 0) weekendGoalMin else dailyGoalMin

    fun todayGoalSec(): Int = todayGoalMin() * 60

    fun setWeekendGoal(min: Int) {
        weekendGoalMin = min.coerceIn(0, 240)
        persist()
    }

    fun registerDinoRun(score: Int) {
        dinoPlays += 1
        if (score > dinoBest) dinoBest = score
        val lv = 1 + score / 15
        if (lv > dinoLevelBest) dinoLevelBest = lv
        Eggs.fire(this, "dino_play")
        persist()
    }

    fun weekStartKey(): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, -6)
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    private fun monthKey(): String {
        val c = Calendar.getInstance()
        return String.format("%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    private fun refillFreezesIfNeeded() {
        val mk = monthKey()
        if (freezeMonth != mk) {
            freezeMonth = mk
            freezesLeft = 2
        }
    }

    fun refreshFreezes() {
        val mk = monthKey()
        if (freezeMonth != mk) {
            freezeMonth = mk
            freezesLeft = 2
            persist()
        }
    }

    fun yesterdayKey(): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, -1)
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun qualifiesDay(key: String): Boolean = (focusDays[key] ?: 0) >= FOCUS_DAY_SEC || frozenDays.containsKey(key)

    fun useStreakFreeze(): Boolean {
        refreshFreezes()
        val yk = yesterdayKey()
        if (freezesLeft <= 0) return false
        if (qualifiesDay(yk)) return false
        frozenDays[yk] = true
        freezesLeft -= 1
        recomputeStreak()
        persist()
        return true
    }

    fun canPause(now: Long): Boolean = lastPauseAt <= 0L || now - lastPauseAt >= PAUSE_COOLDOWN_MS

    fun pauseCooldownLeft(now: Long): Long {
        if (lastPauseAt <= 0L) return 0L
        val left = PAUSE_COOLDOWN_MS - (now - lastPauseAt)
        return if (left > 0L) left else 0L
    }

    @JvmName("applyBlockBg")
    fun setBlockBg(v: Int) {
        blockBg = v.coerceIn(0, 3)
        persist()
    }

    fun focusScore(): Int {
        val weekMin = weekFocusSec() / 60
        val goal = if (weeklyGoalMin <= 0) 1 else weeklyGoalMin
        var s = (weekMin.toFloat() / goal.toFloat() * 40f).toInt().coerceIn(0, 40)
        s += (streak * 5).coerceIn(0, 25)
        s += (sessionLog.count { it.completed } * 4).coerceIn(0, 20)
        s += totalBlocked.coerceIn(0, 15)
        s -= brokenLocks * 5
        return s.coerceIn(0, 100)
    }

    fun heatmap5(): List<List<Pair<String, Int>>> {
        val out = ArrayList<List<Pair<String, Int>>>()
        val base = Calendar.getInstance()
        base.set(Calendar.HOUR_OF_DAY, 12)
        base.set(Calendar.MINUTE, 0)
        base.set(Calendar.SECOND, 0)
        base.set(Calendar.MILLISECOND, 0)
        val dowIdx = ((base.get(Calendar.DAY_OF_WEEK) - 1) % 7 + 7) % 7
        val start = base.clone() as Calendar
        start.add(Calendar.DAY_OF_MONTH, -(dowIdx + 7 * 4))
        val today = todayKey()
        for (w in 0 until 5) {
            val row = ArrayList<Pair<String, Int>>()
            for (d in 0 until 7) {
                val c = start.clone() as Calendar
                c.add(Calendar.DAY_OF_MONTH, w * 7 + d)
                val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                if (key > today) row.add(Pair("", -1)) else row.add(Pair(key, focusDays[key] ?: 0))
            }
            out.add(row)
        }
        return out
    }

    fun sessionChart(): List<Pair<String, Int>> = sessionLog.takeLast(8).map { Pair(clockLabel(it.startedAt), it.minutes) }

    fun duplicateSchedule(id: String) {
        val s = schedules.firstOrNull { it.id == id && !it.isSession } ?: return
        schedules.add(s.copy(id = newId(), name = (s.name + " copy").take(24), isSession = false, endsAt = 0L, skipDate = "", exceptions = emptyList()))
        persist()
    }

    fun nextRunDateKey(s: Schedule, now: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        val curMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        for (d in 0..14) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, d)
            val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            if (s.days and Days.bitFor(c.get(Calendar.DAY_OF_WEEK)) == 0) continue
            if (key == todayKey() && s.skipDate == key) continue
            if (s.exceptions.contains(key)) continue
            if (d == 0) {
                val overnight = s.startMin > s.endMin
                val over = if (!overnight) curMin >= s.endMin else (curMin >= s.endMin && curMin < s.startMin)
                if (over) continue
            }
            return key
        }
        return ""
    }

    fun skipNext(id: String) {
        val i = schedules.indexOfFirst { it.id == id && !it.isSession }
        if (i < 0) return
        val s = schedules[i]
        val key = nextRunDateKey(s, System.currentTimeMillis())
        if (key.isEmpty() || s.exceptions.contains(key)) return
        schedules[i] = s.copy(exceptions = s.exceptions + key)
        persist()
    }

    fun clearSkips(id: String) {
        val i = schedules.indexOfFirst { it.id == id && !it.isSession }
        if (i < 0) return
        val s = schedules[i]
        if (s.exceptions.isEmpty()) return
        schedules[i] = s.copy(exceptions = emptyList())
        persist()
    }

    @JvmName("applyQuoteCat")
    fun setQuoteCat(c: String) {
        quoteCat = c
        persist()
    }

    @JvmName("applyQuoteShuffle")
    fun setQuoteShuffle(v: Boolean) {
        quoteShuffle = v
        persist()
    }

    @JvmName("applyRemindBefore")
    fun setRemindBefore(min: Int) {
        remindBefore = min.coerceIn(0, 60)
        persist()
    }

    fun applyMode(id: String): FocusMode? {
        val m = focusModes.firstOrNull { it.id == id } ?: return null
        for (i in schedules.indices) {
            val s = schedules[i]
            if (s.isSession) continue
            schedules[i] = s.copy(enabled = m.scheduleIds.contains(s.id))
        }
        if (m.groupIds.isNotEmpty()) {
            for (i in groups.indices) {
                val g = groups[i]
                groups[i] = g.copy(enabled = m.groupIds.contains(g.id))
            }
        }
        persist()
        if (m.sessionMin > 0) startSession(m.sessionMin, m.name)
        return m
    }

    fun saveCurrentMode(): FocusMode {
        val n = focusModes.count { it.name.startsWith("My Mode") } + 1
        val m = FocusMode(
            id = newId(),
            name = "My Mode " + n,
            colorIdx = focusModes.size % C.Accents.size,
            scheduleIds = schedules.filter { it.enabled && !it.isSession }.map { it.id },
            groupIds = groups.filter { it.enabled }.map { it.id },
            sessionMin = 0
        )
        focusModes.add(m)
        persist()
        return m
    }

    fun deleteMode(id: String) {
        focusModes.removeAll { it.id == id }
        persist()
    }

    fun avgSessionMin(): Int {
        val done = sessionLog.filter { it.endedAt > 0 }
        if (done.isEmpty()) return 0
        var total = 0
        for (r in done) {
            total += if (r.startedAt > 0L && r.endedAt > r.startedAt) ((r.endedAt - r.startedAt) / 60000L).toInt().coerceAtLeast(0) else r.minutes
        }
        return total / done.size
    }

    fun strictSessionCount(): Int = sessionLog.count { it.strict }
    fun completedSessionCount(): Int = sessionLog.count { it.completed }

    fun weekKeyOf(ms: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.set(Calendar.HOUR_OF_DAY, 12)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        val dow = ((c.get(Calendar.DAY_OF_WEEK) - 1) % 7 + 7) % 7
        c.add(Calendar.DAY_OF_MONTH, -dow)
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun weeklyBreakdown(weeks: Int = 4): List<WeekRow> {
        val out = ArrayList<WeekRow>()
        val today = todayKey()
        val curKey = weekKeyOf(System.currentTimeMillis())
        val base = Calendar.getInstance()
        base.timeInMillis = System.currentTimeMillis()
        base.set(Calendar.HOUR_OF_DAY, 12)
        base.set(Calendar.MINUTE, 0)
        base.set(Calendar.SECOND, 0)
        base.set(Calendar.MILLISECOND, 0)
        val dow = ((base.get(Calendar.DAY_OF_WEEK) - 1) % 7 + 7) % 7
        base.add(Calendar.DAY_OF_MONTH, -dow)
        for (i in (weeks - 1) downTo 0) {
            val start = base.clone() as Calendar
            start.add(Calendar.DAY_OF_MONTH, -7 * i)
            val key = weekKeyOf(start.timeInMillis)
            var sec = 0
            for (d in 0 until 7) {
                val c = start.clone() as Calendar
                c.add(Calendar.DAY_OF_MONTH, d)
                val dk = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                if (dk > today) continue
                sec += focusDays[dk] ?: 0
            }
            val goal = if (key == curKey) weeklyGoalMin else (weekGoals[key] ?: weeklyGoalMin)
            val label = key.substring(5).replace("-", "/")
            val min = sec / 60
            out.add(WeekRow(label, min, goal, goal > 0 && min >= goal))
        }
        return out
    }

    fun weeksMet(): Int = weeklyBreakdown(4).count { it.met }

    fun homeAppMinutes(): List<Pair<String, Int>> {
        val pkgs = ArrayList<String>()
        for (t in allTargets()) for (p in targetPkgs(t)) if (!pkgs.contains(p)) pkgs.add(p)
        if (pkgs.isEmpty()) return emptyList()
        val used = Usage.todayPerPackage(app)
        val rows = ArrayList<Pair<String, Int>>()
        for (p in pkgs) {
            val sec = used[p] ?: 0L
            if (sec >= 60L) rows.add(Pair(Apps.label(app, p), (sec / 60L).toInt()))
        }
        rows.sortByDescending { it.second }
        return rows.take(4)
    }

    fun exportSettings(): String {
        return try {
            val sched = JSONArray()
            for (s in schedules) {
                if (s.isSession) continue
                val o = JSONObject()
                o.put("name", s.name)
                o.put("enabled", s.enabled)
                o.put("days", Days.label(s.days))
                o.put("start", hhmm(s.startMin))
                o.put("end", hhmm(s.endMin))
                o.put("targets", Rules.describeTargets(this, s.targets))
                sched.put(o)
            }
            val grp = JSONArray()
            for (g in groups) {
                val o = JSONObject()
                o.put("name", g.name)
                o.put("enabled", g.enabled)
                o.put("limitMin", g.dailyLimitMin)
                o.put("members", g.members.size)
                grp.put(o)
            }
            val lim = JSONArray()
            for (l in limits) {
                val o = JSONObject()
                o.put("target", targetLabel(l.target))
                o.put("minutes", l.minutes)
                o.put("enabled", l.enabled)
                lim.put(o)
            }
            val root = JSONObject()
            root.put("app", "Focus Lock")
            root.put("version", "1.5")
            root.put("exportedAt", dateLabel(System.currentTimeMillis()) + " " + clockLabel(System.currentTimeMillis()))
            root.put("strict", strict)
            root.put("master", masterOn)
            root.put("allowCalls", allowCalls)
            root.put("blockNotify", blockNotify)
            root.put("dailyGoalMin", dailyGoalMin)
            root.put("weekendGoalMin", weekendGoalMin)
            root.put("weeklyGoalMin", weeklyGoalMin)
            root.put("remindBeforeMin", remindBefore)
            root.put("quoteCategory", quoteCat)
            root.put("quoteShuffle", quoteShuffle)
            root.put("blockBg", C.blockBgName(blockBg))
            root.put("customQuotes", customQuotes.size)
            root.put("emergencyContacts", emergencyContacts.size)
            root.put("modes", focusModes.size)
            root.put("schedules", sched)
            root.put("groups", grp)
            root.put("limits", lim)
            val dir = app.getExternalFilesDir(null) ?: app.filesDir
            val f = java.io.File(dir, "focuslock-settings-" + todayKey() + ".json")
            f.writeText(root.toString(2))
            f.name
        } catch (t: Throwable) {
            ""
        }
    }

    fun backupJson(): String = sp.getString("state", "") ?: ""

    fun restoreJson(text: String): Boolean {
        val raw = text.trim()
        if (raw.isEmpty()) return false
        return try {
            val o = JSONObject(raw)
            if (!o.has("schedules") || !o.has("groups")) return false
            schedules.clear()
            limits.clear()
            groups.clear()
            customQuotes.clear()
            emergencyContacts.clear()
            sessionLog.clear()
            blockLog.clear()
            eggsFound.clear()
            focusModes.clear()
            weekGoals.clear()
            focusDays.clear()
            frozenDays.clear()
            blockedByApp.clear()
            lastSummary = null
            sp.edit().putString("state", raw).apply()
            load()
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun exportCsv(): String {
        return try {
            val sb = StringBuilder()
            sb.append("section,key,value\n")
            sb.append("summary,date,").append(todayKey()).append("\n")
            sb.append("summary,focus_min_today,").append(focusMinutes()).append("\n")
            sb.append("summary,focus_min_total,").append(totalFocusMin()).append("\n")
            sb.append("summary,focus_score,").append(focusScore()).append("\n")
            sb.append("summary,streak,").append(streak).append("\n")
            sb.append("summary,longest,").append(longest).append("\n")
            sb.append("summary,total_blocked,").append(totalBlocked).append("\n")
            sb.append("summary,broken_locks,").append(brokenLocks).append("\n")
            sb.append("summary,pauses,").append(pauseCount).append("\n")
            sb.append("section,day,min\n")
            for (e in focusDays.entries.sortedBy { it.key }) sb.append("day,").append(e.key).append(",").append(e.value / 60).append("\n")
            sb.append("section,session,minutes,completed,blocked\n")
            for (r in sessionLog) sb.append("session,").append(r.name.replace(",", " ")).append(",").append(r.minutes).append(",").append(r.completed).append(",").append(r.blocked).append("\n")
            sb.append("section,app,blocks\n")
            for (p in topBlocked()) sb.append("app,").append(targetLabel(p.first).replace(",", " ")).append(",").append(p.second).append("\n")
            sb.append("section,block,time,app,title\n")
            for (b in blockLog) sb.append("block,").append(dateLabel(b.at) + " " + clockLabel(b.at)).append(",").append(targetLabel(b.pkg).replace(",", " ")).append(",").append(b.title.replace(",", " ")).append("\n")
            val dir = app.getExternalFilesDir(null) ?: app.filesDir
            val f = java.io.File(dir, "focuslock-stats-" + todayKey() + ".csv")
            f.writeText(sb.toString())
            f.absolutePath
        } catch (t: Throwable) {
            ""
        }
    }

    fun exportBlockCsv(): String {
        return try {
            val sb = StringBuilder()
            sb.append("time,date,app,package,title\n")
            for (b in blockLog) {
                sb.append(clockLabel(b.at)).append(",").append(dateLabel(b.at)).append(",")
                    .append(targetLabel(b.pkg).replace(",", " ")).append(",")
                    .append(b.pkg).append(",").append(b.title.replace(",", " ")).append("\n")
            }
            val dir = app.getExternalFilesDir(null) ?: app.filesDir
            val f = java.io.File(dir, "focuslock-blocks-" + todayKey() + ".csv")
            f.writeText(sb.toString())
            f.absolutePath
        } catch (t: Throwable) {
            ""
        }
    }

    fun targetLabel(target: String): String {
        if (target.startsWith("grp:")) return group(target.removePrefix("grp:"))?.name ?: "Deleted group"
        return Apps.label(app, target)
    }

    fun targetPkgs(target: String): List<String> {
        if (target.startsWith("grp:")) return group(target.removePrefix("grp:"))?.members?.toList() ?: emptyList()
        return listOf(target)
    }

    fun allTargets(): List<String> {
        val out = ArrayList<String>()
        for (s in schedules) if (s.enabled && !s.isSession) for (t in s.targets) if (!out.contains(t)) out.add(t)
        if (out.isEmpty()) for (g in groups) if (g.enabled) out.add("grp:" + g.id)
        return out
    }

    // ---------- sessions ----------

    fun startSession(minutes: Int, label: String = "") {
        val now = System.currentTimeMillis()
        val t = allTargets()
        val nm = label.trim().ifEmpty { "Focus $minutes" }
        val s = Schedule(
            id = newId(), name = nm, days = Days.ALL, startMin = 0, endMin = 0,
            targets = ArrayList(t), enabled = true, colorIdx = 1, endsAt = now + minutes * 60000L, isSession = true
        )
        schedules.add(s)
        sessionLog.add(SessionRecord(id = s.id, name = s.name, minutes = minutes, startedAt = now, endedAt = 0L, strict = strict, completed = false, blocked = totalBlocked))
        persist()
    }

    fun activeSession(now: Long): Schedule? = schedules.firstOrNull { it.isSession && it.endsAt > now }

    fun endSession() {
        val now = System.currentTimeMillis()
        val s = schedules.firstOrNull { it.isSession }
        if (s != null) finishSession(s, now, false)
        schedules.removeAll { it.isSession }
        persist()
    }

    private fun finishSession(s: Schedule, endAt: Long, completed: Boolean) {
        val i = sessionLog.indexOfLast { it.id == s.id }
        val base = if (i >= 0) sessionLog[i].blocked else totalBlocked
        val blocks = (totalBlocked - base).coerceAtLeast(0)
        val mins = ((endAt - (sessionLog.getOrNull(i)?.startedAt ?: (endAt - s.endsAt + System.currentTimeMillis()))) / 60000L).toInt().coerceAtLeast(0)
        if (i >= 0) {
            sessionLog[i] = sessionLog[i].copy(endedAt = endAt, completed = completed, blocked = blocks)
        } else {
            sessionLog.add(SessionRecord(id = s.id, name = s.name, minutes = mins, startedAt = endAt - mins * 60000L, endedAt = endAt, strict = s.endsAt > 0 && strict, completed = completed, blocked = blocks))
        }
        val shortName = s.name.removePrefix("Focus ").trim()
        lastSummary = SessionSummary(name = s.name, minutes = if (mins > 0) mins else (s.name.filter { it.isDigit() }.toIntOrNull() ?: mins), blocked = blocks, endedAt = endAt, completed = completed)
        if (sessionLog.size > 40) {
            while (sessionLog.size > 40) sessionLog.removeAt(0)
        }
    }

    fun checkExpiredSessions(now: Long) {
        if (finalizeExpired(now)) persist()
    }

    private fun finalizeExpired(now: Long): Boolean {
        val expired = schedules.filter { it.isSession && it.endsAt <= now }
        if (expired.isEmpty()) return false
        for (s in expired) finishSession(s, s.endsAt, true)
        schedules.removeAll { it.isSession && it.endsAt <= now }
        return true
    }

    fun clearSummary() {
        lastSummary = null
        persist()
    }

    // ---------- stats ----------

    fun addFocus(sec: Int) {
        val key = todayKey()
        if (key != focusDayKey) {
            focusDayKey = key
            todayFocusSec = 0
        }
        todayFocusSec += sec
        focusDays[key] = (focusDays[key] ?: 0) + sec
        if (focusDays[key] ?: 0 >= FOCUS_DAY_SEC && focusDays[key] == sec) recomputeStreak()
        focusDirty += 1
        if (focusDirty >= 15) {
            focusDirty = 0
            recomputeStreak()
            persist()
        }
    }

    fun registerBlock(pkg: String, title: String = "") {
        val key = todayKey()
        if (key != blockedDayKey) {
            blockedDayKey = key
            blockedToday = 0
        }
        blockedToday += 1
        totalBlocked += 1
        blockedByApp[pkg] = (blockedByApp[pkg] ?: 0) + 1
        blockLog.add(BlockAttempt(pkg, System.currentTimeMillis(), title))
        while (blockLog.size > 60) blockLog.removeAt(0)
        persist()
    }

    fun registerBroken() {
        brokenLocks += 1
        persist()
    }

    fun resetStats() {
        totalBlocked = 0
        blockedToday = 0
        brokenLocks = 0
        focusDays.clear()
        frozenDays.clear()
        blockedByApp.clear()
        blockLog.clear()
        sessionLog.clear()
        lastSummary = null
        todayFocusSec = 0
        streak = 0
        persist()
    }

    fun recomputeStreak() {
        var best = 0
        var cur = 0
        var prev = ""
        val keys = (focusDays.filter { it.value >= FOCUS_DAY_SEC }.keys + frozenDays.keys).toSortedSet().toList()
        for (k in keys) {
            cur = if (prev.isNotEmpty() && isNextDay(prev, k)) cur + 1 else 1
            if (cur > best) best = cur
            prev = k
        }
        if (best > longest) longest = best
        var run = 0
        if (qualifiesDay(todayKey())) run = 1
        var cal = Calendar.getInstance()
        var steps = 1
        while (steps < 400) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -1)
            val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            if (qualifiesDay(key)) run += 1 else break
            cal = c
            steps += 1
        }
        streak = run
        persist()
    }

    private fun isNextDay(a: String, b: String): Boolean {
        return try {
            val pa = a.split("-")
            val pb = b.split("-")
            val ca = Calendar.getInstance()
            ca.set(pa[0].toInt(), pa[1].toInt() - 1, pa[2].toInt(), 12, 0, 0)
            ca.set(Calendar.MILLISECOND, 0)
            val cb = Calendar.getInstance()
            cb.set(pb[0].toInt(), pb[1].toInt() - 1, pb[2].toInt(), 12, 0, 0)
            cb.set(Calendar.MILLISECOND, 0)
            val diff = cb.timeInMillis - ca.timeInMillis
            diff > 0 && diff <= 86400000L * 3 / 2
        } catch (t: Throwable) {
            false
        }
    }

    fun last7(): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        val cal = Calendar.getInstance()
        for (i in 6 downTo 0) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -i)
            val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            val label = Days.names[((c.get(Calendar.DAY_OF_WEEK) - 1) % 7 + 7) % 7]
            out.add(Pair(label, focusDays[key] ?: 0))
        }
        return out
    }

    fun weekFocusSec(): Int = last7().sumOf { it.second }

    fun focusMinutes(): Int = todayFocusSec / 60

    fun totalFocusMin(): Int = focusDays.values.sum() / 60

    fun topBlocked(): List<Pair<String, Int>> = blockedByApp.entries.map { Pair(it.key, it.value) }.sortedByDescending { it.second }.take(6)

    fun usedMinutes(target: String): Int {
        val pkgs = targetPkgs(target)
        if (pkgs.isEmpty()) return 0
        return (Usage.usedSeconds(app, pkgs) / 60L).toInt()
    }
}
