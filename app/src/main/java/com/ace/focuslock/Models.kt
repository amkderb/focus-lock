package com.ace.focuslock

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

object Days {
    const val SUN = 1
    const val MON = 2
    const val TUE = 4
    const val WED = 8
    const val THU = 16
    const val FRI = 32
    const val SAT = 64
    const val ALL = SUN or MON or TUE or WED or THU or FRI or SAT
    const val SCHOOL = SUN or MON or TUE or WED or THU

    val letters = listOf("S", "M", "T", "W", "T", "F", "S")
    val bits = listOf(SUN, MON, TUE, WED, THU, FRI, SAT)
    val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    fun bitFor(dow: Int): Int = bits[((dow - 1) % 7 + 7) % 7]

    fun label(days: Int): String {
        if (days == 0) return "No days"
        if (days == ALL) return "Every day"
        if (days == SCHOOL) return "Sun-Thu"
        val on = names.filterIndexed { i, _ -> days and bits[i] != 0 }
        return on.joinToString(" ")
    }
}

data class Group(
    val id: String,
    val name: String,
    val colorIdx: Int,
    val members: MutableList<String>,
    val dailyLimitMin: Int = 0,
    val enabled: Boolean = true,
    val blockStyle: Int = 0
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("color", colorIdx)
        o.put("limit", dailyLimitMin)
        o.put("enabled", enabled)
        o.put("blockStyle", blockStyle)
        val a = JSONArray()
        members.forEach { a.put(it) }
        o.put("members", a)
        return o
    }

    companion object {
        fun from(o: JSONObject): Group {
            val m = ArrayList<String>()
            val a = o.optJSONArray("members") ?: JSONArray()
            for (i in 0 until a.length()) m.add(a.optString(i))
            return Group(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Group"),
                colorIdx = o.optInt("color", 0),
                members = m,
                dailyLimitMin = o.optInt("limit", 0),
                enabled = o.optBoolean("enabled", true),
                blockStyle = o.optInt("blockStyle", 0)
            )
        }
    }
}

data class Schedule(
    val id: String,
    val name: String,
    val days: Int,
    val startMin: Int,
    val endMin: Int,
    val targets: MutableList<String>,
    val enabled: Boolean = true,
    val colorIdx: Int = 0,
    val endsAt: Long = 0L,
    val isSession: Boolean = false,
    val skipDate: String = "",
    val exceptions: List<String> = emptyList()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("days", days)
        o.put("start", startMin)
        o.put("end", endMin)
        o.put("enabled", enabled)
        o.put("color", colorIdx)
        o.put("endsAt", endsAt)
        o.put("session", isSession)
        o.put("skipDate", skipDate)
        val ex = JSONArray()
        exceptions.forEach { ex.put(it) }
        o.put("exceptions", ex)
        val a = JSONArray()
        targets.forEach { a.put(it) }
        o.put("targets", a)
        return o
    }

    companion object {
        fun from(o: JSONObject): Schedule {
            val t = ArrayList<String>()
            val a = o.optJSONArray("targets") ?: JSONArray()
            for (i in 0 until a.length()) t.add(a.optString(i))
            val ex = ArrayList<String>()
            val ea = o.optJSONArray("exceptions") ?: JSONArray()
            for (i in 0 until ea.length()) ex.add(ea.optString(i))
            return Schedule(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Lock"),
                days = o.optInt("days", Days.ALL),
                startMin = o.optInt("start", 0),
                endMin = o.optInt("end", 0),
                targets = t,
                enabled = o.optBoolean("enabled", true),
                colorIdx = o.optInt("color", 0),
                endsAt = o.optLong("endsAt", 0L),
                isSession = o.optBoolean("session", false),
                skipDate = o.optString("skipDate", ""),
                exceptions = ex
            )
        }
    }
}

data class Limit(
    val id: String,
    val target: String,
    val minutes: Int,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("target", target)
        o.put("minutes", minutes)
        o.put("enabled", enabled)
        return o
    }

    companion object {
        fun from(o: JSONObject): Limit = Limit(
            id = o.optString("id", UUID.randomUUID().toString()),
            target = o.optString("target", ""),
            minutes = o.optInt("minutes", 60),
            enabled = o.optBoolean("enabled", true)
        )
    }
}

data class SessionRecord(
    val id: String,
    val name: String,
    val minutes: Int,
    val startedAt: Long,
    val endedAt: Long,
    val strict: Boolean,
    val completed: Boolean,
    val blocked: Int
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("minutes", minutes)
        o.put("startedAt", startedAt)
        o.put("endedAt", endedAt)
        o.put("strict", strict)
        o.put("completed", completed)
        o.put("blocked", blocked)
        return o
    }

    companion object {
        fun from(o: JSONObject): SessionRecord = SessionRecord(
            id = o.optString("id"),
            name = o.optString("name", "Focus"),
            minutes = o.optInt("minutes", 0),
            startedAt = o.optLong("startedAt", 0L),
            endedAt = o.optLong("endedAt", 0L),
            strict = o.optBoolean("strict", false),
            completed = o.optBoolean("completed", false),
            blocked = o.optInt("blocked", 0)
        )
    }
}

data class BlockAttempt(val pkg: String, val at: Long, val title: String) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("pkg", pkg)
        o.put("at", at)
        o.put("title", title)
        return o
    }

    companion object {
        fun from(o: JSONObject): BlockAttempt = BlockAttempt(
            pkg = o.optString("pkg"),
            at = o.optLong("at", 0L),
            title = o.optString("title", "")
        )
    }
}

data class EmergencyContact(val name: String, val number: String) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("name", name)
        o.put("number", number)
        return o
    }

    companion object {
        fun from(o: JSONObject): EmergencyContact = EmergencyContact(
            name = o.optString("name"),
            number = o.optString("number")
        )
    }
}

data class SessionSummary(
    val name: String,
    val minutes: Int,
    val blocked: Int,
    val endedAt: Long,
    val completed: Boolean
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("name", name)
        o.put("minutes", minutes)
        o.put("blocked", blocked)
        o.put("endedAt", endedAt)
        o.put("completed", completed)
        return o
    }

    companion object {
        fun from(o: JSONObject): SessionSummary = SessionSummary(
            name = o.optString("name", "Focus"),
            minutes = o.optInt("minutes", 0),
            blocked = o.optInt("blocked", 0),
            endedAt = o.optLong("endedAt", 0L),
            completed = o.optBoolean("completed", false)
        )
    }
}

data class FocusMode(
    val id: String,
    val name: String,
    val colorIdx: Int,
    val scheduleIds: List<String>,
    val groupIds: List<String>,
    val sessionMin: Int = 0
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("color", colorIdx)
        o.put("session", sessionMin)
        val s = JSONArray()
        scheduleIds.forEach { s.put(it) }
        o.put("schedules", s)
        val g = JSONArray()
        groupIds.forEach { g.put(it) }
        o.put("groups", g)
        return o
    }

    companion object {
        fun from(o: JSONObject): FocusMode {
            val s = ArrayList<String>()
            val sa = o.optJSONArray("schedules") ?: JSONArray()
            for (i in 0 until sa.length()) s.add(sa.optString(i))
            val g = ArrayList<String>()
            val ga = o.optJSONArray("groups") ?: JSONArray()
            for (i in 0 until ga.length()) g.add(ga.optString(i))
            return FocusMode(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Mode"),
                colorIdx = o.optInt("color", 0),
                scheduleIds = s,
                groupIds = g,
                sessionMin = o.optInt("session", 0)
            )
        }
    }
}

data class WeekRow(val label: String, val minutes: Int, val goal: Int, val met: Boolean)

fun newId(): String = UUID.randomUUID().toString()

fun hhmm(min: Int): String {
    val h = ((min / 60) % 24 + 24) % 24
    val m = ((min % 60) + 60) % 60
    return (if (h < 10) "0$h" else "$h") + ":" + (if (m < 10) "0$m" else "$m")
}

fun clockLabel(ms: Long): String {
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    val h = c.get(Calendar.HOUR_OF_DAY)
    val m = c.get(Calendar.MINUTE)
    return (if (h < 10) "0$h" else "$h") + ":" + (if (m < 10) "0$m" else "$m")
}

fun dateLabel(ms: Long): String {
    if (ms <= 0L) return "--"
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

fun countdownLabel(msLeft: Long): String {
    val total = if (msLeft < 0) 0L else msLeft / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

fun todayKey(): String {
    val c = Calendar.getInstance()
    return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

fun minuteLabel(sec: Int): String = when {
    sec < 60 -> "${sec}s"
    sec < 3600 -> "${sec / 60}m"
    else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
}
