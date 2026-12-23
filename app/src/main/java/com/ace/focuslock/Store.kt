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

    var onboarded by mutableStateOf(false)
    var strict by mutableStateOf(true)
    var masterOn by mutableStateOf(true)
    var allowCalls by mutableStateOf(true)
    var blockNotify by mutableStateOf(true)
    var quoteIdx by mutableStateOf(0)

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
        load()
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

            val sch = o.optJSONArray("schedules") ?: JSONArray()
            for (i in 0 until sch.length()) schedules.add(Schedule.from(sch.getJSONObject(i)))
            val lim = o.optJSONArray("limits") ?: JSONArray()
            for (i in 0 until lim.length()) limits.add(Limit.from(lim.getJSONObject(i)))
            val grp = o.optJSONArray("groups") ?: JSONArray()
            for (i in 0 until grp.length()) groups.add(Group.from(grp.getJSONObject(i)))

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
            focusDayKey = o.optString("focusDay", todayKey())
            blockedDayKey = o.optString("blockedDay", todayKey())
            todayFocusSec = focusDays[focusDayKey] ?: 0
            blockedToday = 0
            pruneSessions()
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
        limits.clear()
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
        val days = JSONObject()
        for ((k, v) in focusDays) days.put(k, v)
        o.put("days", days)
        val byApp = JSONObject()
        for ((k, v) in blockedByApp) byApp.put(k, v)
        o.put("blockedByApp", byApp)
        sp.edit().putString("state", o.toString()).apply()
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

    fun startSession(minutes: Int) {
        val now = System.currentTimeMillis()
        val t = allTargets()
        val s = Schedule(
            id = newId(), name = "Focus $minutes", days = Days.ALL, startMin = 0, endMin = 0,
            targets = ArrayList(t), enabled = true, colorIdx = 1, endsAt = now + minutes * 60000L, isSession = true
        )
        schedules.add(s)
        persist()
    }

    fun activeSession(now: Long): Schedule? = schedules.firstOrNull { it.isSession && it.endsAt > now }

    fun endSession() {
        schedules.removeAll { it.isSession }
        persist()
    }

    private fun pruneSessions() {
        val now = System.currentTimeMillis()
        schedules.removeAll { it.isSession && it.endsAt <= now }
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

    fun registerBlock(pkg: String) {
        val key = todayKey()
        if (key != blockedDayKey) {
            blockedDayKey = key
            blockedToday = 0
        }
        blockedToday += 1
        totalBlocked += 1
        blockedByApp[pkg] = (blockedByApp[pkg] ?: 0) + 1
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
        blockedByApp.clear()
        todayFocusSec = 0
        streak = 0
        persist()
    }

    fun recomputeStreak() {
        var best = 0
        var cur = 0
        var prev = ""
        val keys = focusDays.filter { (it.value) >= FOCUS_DAY_SEC }.keys.sorted()
        for (k in keys) {
            cur = if (prev.isNotEmpty() && isNextDay(prev, k)) cur + 1 else 1
            if (cur > best) best = cur
            prev = k
        }
        if (best > longest) longest = best
        var run = 0
        if ((focusDays[todayKey()] ?: 0) >= FOCUS_DAY_SEC) run = 1
        var cal = Calendar.getInstance()
        var steps = 1
        while (steps < 400) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -1)
            val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            if ((focusDays[key] ?: 0) >= FOCUS_DAY_SEC) run += 1 else break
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

    fun focusMinutes(): Int = todayFocusSec / 60

    fun topBlocked(): List<Pair<String, Int>> = blockedByApp.entries.map { Pair(it.key, it.value) }.sortedByDescending { it.second }.take(6)

    fun usedMinutes(target: String): Int {
        val pkgs = targetPkgs(target)
        if (pkgs.isEmpty()) return 0
        return (Usage.usedSeconds(app, pkgs) / 60L).toInt()
    }
}
