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
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("color", colorIdx)
        o.put("limit", dailyLimitMin)
        o.put("enabled", enabled)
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
                enabled = o.optBoolean("enabled", true)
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
    val isSession: Boolean = false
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
                isSession = o.optBoolean("session", false)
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
