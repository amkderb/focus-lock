package com.ace.focuslock

import android.content.Context
import java.util.Calendar

data class Verdict(
    val title: String,
    val reason: String,
    val until: Long,
    val strict: Boolean,
    val kind: String,
    val scheduleId: String = "",
    val style: Int = 0,
    val startsAt: Long = 0L
)

object Phones {
    fun isCallApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("dialer") || p.contains("emergency") || p.contains("contacts") ||
            p.contains("incallui") || p == "com.android.phone" || p == "com.google.android.phone"
    }
}

data class QuoteItem(val cat: String, val text: String)

object Quotes {
    val CATS = listOf("ALL", "CALM", "FIRE", "WIT", "STUDY", "MINE")

    val builtin = listOf(
        QuoteItem("CALM", "The app will still be there. Your time will not."),
        QuoteItem("CALM", "Boredom is the price of a clear head. Pay it."),
        QuoteItem("CALM", "Phone down. Life up."),
        QuoteItem("CALM", "One lock at a time. That is the whole trick."),
        QuoteItem("CALM", "Breathe in. The timer is already moving."),
        QuoteItem("FIRE", "Discipline is picking what you want most over what you want now."),
        QuoteItem("FIRE", "Nothing on that screen is worth the thing you said you wanted."),
        QuoteItem("FIRE", "You built an app while other people were scrolling. Keep going."),
        QuoteItem("FIRE", "Strict mode does not negotiate. Neither does the exam."),
        QuoteItem("FIRE", "You are not missing anything. You already saw this app an hour ago."),
        QuoteItem("WIT", "Future you is watching. Say something worth watching."),
        QuoteItem("WIT", "The app will not remember you opened it. The streak will."),
        QuoteItem("WIT", "Ten minutes of scrolling buys zero memories."),
        QuoteItem("STUDY", "Ten minutes of real work beats two hours of almost starting."),
        QuoteItem("STUDY", "The streak is the reward. Everything else is noise."),
        QuoteItem("STUDY", "Close it now and the page will wait. It always waits."),
        QuoteItem("STUDY", "Revise the hard one first. Then the rest is downhill."),
        QuoteItem("STUDY", "One page. Then decide about the next one.")
    )

    fun all(store: Store): List<QuoteItem> = builtin + store.customQuotes.map { QuoteItem("MINE", it) }

    fun list(store: Store, cat: String): List<QuoteItem> {
        val everything = all(store)
        val pick = if (cat == "ALL" || cat.isEmpty()) everything else everything.filter { it.cat == cat }
        return if (pick.isEmpty()) everything else pick
    }

    fun current(store: Store): String {
        val list = list(store, store.quoteCat)
        if (list.isEmpty()) return ""
        return list[((store.quoteIdx % list.size) + list.size) % list.size].text
    }

    fun next(store: Store): Pair<Int, String> {
        val list = list(store, store.quoteCat)
        if (list.isEmpty()) return Pair(0, "")
        val cur = ((store.quoteIdx % list.size) + list.size) % list.size
        val i: Int = if (store.quoteShuffle) {
            if (list.size <= 1) 0 else {
                val r = java.util.Random()
                var k = r.nextInt(list.size)
                if (k == cur) k = (k + 1) % list.size
                k
            }
        } else (cur + 1) % list.size
        store.quoteIdx = i
        store.persist()
        return Pair(i, list[i].text)
    }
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
        if (s.skipDate == todayKey()) return false
        if (s.exceptions.contains(todayKey())) return false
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

    fun windowStart(s: Schedule, now: Long): Long {
        val end = windowEnd(s, now)
        val durMin = ((s.endMin - s.startMin) + 1440) % 1440
        val dur = (if (durMin <= 0) 1440 else durMin) * 60000L
        return end - dur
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

    private fun noStyle(store: Store, s: Schedule): Int {
        if (s.targets.size == 1 && s.targets[0].startsWith("grp:")) {
            return store.group(s.targets[0].removePrefix("grp:"))?.blockStyle ?: 0
        }
        return 0
    }

    fun verdict(ctx: Context, store: Store, pkg: String, now: Long): Verdict? {
        if (!store.masterOn) return null
        if (alwaysAllowed(ctx, store, pkg)) return null

        val session = store.activeSession(now)
        if (session != null && session.targets.any { targetHas(store, it, pkg) }) {
            val rec = store.sessionLog.firstOrNull { it.id == session.id }
            val start = rec?.startedAt ?: now
            return Verdict(
                "FOCUS LOCK ON",
                "Your " + session.name + " run is going. Strict mode: no cancel, no timer, no bypass.",
                session.endsAt, store.strict, "session", session.id, 0, start
            )
        }

        for (s in activeSchedules(store, now)) {
            if (s.targets.any { targetHas(store, it, pkg) }) {
                val end = windowEnd(s, now)
                val rule = if (s.skipDate == todayKey()) " Schedule skipped today." else " Strict mode: no cancel, no timer, no bypass."
                return Verdict(
                    s.name.uppercase(),
                    "This is your " + s.name + " schedule until " + clockLabel(end) + "." + rule,
                    end, store.strict, "schedule", s.id, noStyle(store, s), windowStart(s, now)
                )
            }
        }

        for (l in store.limits) {
            if (!l.enabled) continue
            if (!targetHas(store, l.target, pkg)) continue
            val secs = Usage.usedSeconds(ctx, store.targetPkgs(l.target))
            if (secs >= l.minutes * 60L) {
                val style = if (l.target.startsWith("grp:")) store.group(l.target.removePrefix("grp:"))?.blockStyle ?: 0 else 0
                return Verdict(
                    "DAILY LIMIT REACHED",
                    "That is " + l.minutes + " min today. The limit resets at midnight.",
                    nextMidnight(now), store.strict, "limit", l.id, style, now - 86400000L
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
                    "That is " + g.dailyLimitMin + " min in " + g.name + " today. It resets at midnight.",
                    nextMidnight(now), store.strict, "group", g.id, g.blockStyle, now - 86400000L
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
