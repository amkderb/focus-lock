package com.ace.focuslock

import android.content.Context
import java.util.Calendar

data class Verdict(
    val title: String,
    val reason: String,
    val until: Long,
    val strict: Boolean,
    val kind: String,
    val scheduleId: String = ""
)

object Phones {
    fun isCallApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("dialer") || p.contains("emergency") || p.contains("contacts") ||
            p.contains("incallui") || p == "com.android.phone" || p == "com.google.android.phone"
    }
}

object Quotes {
    val all = listOf(
        "The app will still be there. Your time will not.",
        "Discipline is picking what you want most over what you want now.",
        "You are not missing anything. You already saw this app an hour ago.",
        "Future you is watching. Say something worth watching.",
        "One lock at a time. That is the whole trick.",
        "Nothing on that screen is worth the thing you said you wanted.",
        "Boredom is the price of a clear head. Pay it.",
        "You built an app while other people were scrolling. Keep going.",
        "The streak is the reward. Everything else is noise.",
        "Phone down. Life up.",
        "Strict mode does not negotiate. Neither does the exam.",
        "Ten minutes of real work beats two hours of almost starting."
    )

    fun next(store: Store): Pair<Int, String> {
        val i = (store.quoteIdx + 1) % all.size
        store.quoteIdx = i
        store.persist()
        return Pair(i, all[i])
    }

    fun current(store: Store): String = all[((store.quoteIdx % all.size) + all.size) % all.size]
}

object Rules {

    fun targetHas(store: Store, target: String, pkg: String): Boolean {
        if (target.startsWith("grp:")) {
            val g = store.group(target.removePrefix("grp:")) ?: return false
            return g.enabled && g.members.contains(pkg)
        }
        return target == pkg
    }

    fun alwaysAllowed(ctx: Context, store: Store, pkg: String): Boolean {
        if (pkg == ctx.packageName) return true
        if (pkg == "com.android.systemui") return true
        if (pkg.contains("android.settings") || pkg == "com.android.settings") return false
        if (store.allowCalls && Phones.isCallApp(pkg)) return true
        return false
    }

    fun active(s: Schedule, now: Long): Boolean {
        if (!s.enabled) return false
        if (s.endsAt > 0L) return now < s.endsAt
        val c = Calendar.getInstance()
        c.timeInMillis = now
        if (s.days and Days.bitFor(c.get(Calendar.DAY_OF_WEEK)) == 0) return false
        val min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return if (s.startMin <= s.endMin) min >= s.startMin && min < s.endMin else min >= s.startMin || min < s.endMin
    }

    fun activeSchedules(store: Store, now: Long): List<Schedule> = store.schedules.filter { !it.isSession && active(it, now) }

    fun windowEnd(s: Schedule, now: Long): Long {
        if (s.endsAt > 0L) return s.endsAt
        val c = Calendar.getInstance()
        c.timeInMillis = now
        val min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val out = c.clone() as Calendar
        out.set(Calendar.SECOND, 0)
        out.set(Calendar.MILLISECOND, 0)
        out.set(Calendar.HOUR_OF_DAY, (s.endMin / 60) % 24)
        out.set(Calendar.MINUTE, s.endMin % 60)
        if (s.startMin > s.endMin) {
            if (min >= s.startMin) out.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (out.timeInMillis <= now) out.add(Calendar.DAY_OF_MONTH, 1)
        return out.timeInMillis
    }

    fun nextMidnight(now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    fun verdict(ctx: Context, store: Store, pkg: String, now: Long): Verdict? {
        if (!store.masterOn) return null
        if (alwaysAllowed(ctx, store, pkg)) return null

        val session = store.activeSession(now)
        if (session != null && session.targets.any { targetHas(store, it, pkg) }) {
            return Verdict(
                "FOCUS LOCK ON",
                "Your " + session.name + " run is going. Strict mode: no cancel, no timer, no bypass.",
                session.endsAt, store.strict, "session", session.id
            )
        }

        for (s in activeSchedules(store, now)) {
            if (s.targets.any { targetHas(store, it, pkg) }) {
                val end = windowEnd(s, now)
                return Verdict(
                    s.name.uppercase(),
                    "This is your " + s.name + " schedule until " + clockLabel(end) + ". Strict mode: no cancel, no timer, no bypass.",
                    end, store.strict, "schedule", s.id
                )
            }
        }

        for (l in store.limits) {
            if (!l.enabled) continue
            if (!targetHas(store, l.target, pkg)) continue
            val secs = Usage.usedSeconds(ctx, store.targetPkgs(l.target))
            if (secs >= l.minutes * 60L) {
                return Verdict(
                    "DAILY LIMIT REACHED",
                    "That is " + l.minutes + " min today. The limit resets at midnight.",
                    nextMidnight(now), store.strict, "limit", l.id
                )
            }
        }

        for (g in store.groups) {
            if (!g.enabled || g.dailyLimitMin <= 0) continue
            if (!g.members.contains(pkg)) continue
            val secs = Usage.usedSeconds(ctx, g.members)
            if (secs >= g.dailyLimitMin * 60L) {
                return Verdict(
                    g.name.uppercase() + " LIMIT",
                    "That is " + g.dailyLimitMin + " min in " + g.name + " today. The limit resets at midnight.",
                    nextMidnight(now), store.strict, "group", g.id
                )
            }
        }
        return null
    }

    fun describeTargets(store: Store, list: List<String>): String {
        if (list.isEmpty()) return "No apps chosen yet"
        val names = list.map { store.targetLabel(it) }
        if (names.size <= 3) return names.joinToString(", ")
        return names.take(2).joinToString(", ") + " +" + (names.size - 2) + " more"
    }
}
