package com.ace.focuslock

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.util.Calendar

object Foreground {
    @Volatile
    var pkg: String? = null

    internal var handler: Handler? = null
    private var lastBlockPkg = ""
    private var lastBlockAt = 0L
    private var lastCountPkg = ""
    private var lastCountAt = 0L
    private var lastBrokenAt = 0L

    fun start(ctx: Context) {
        if (handler != null) return
        val h = Handler(Looper.getMainLooper())
        handler = h
        h.postDelayed(Ticker(ctx.applicationContext), 800L)
    }

    fun stop() {
        handler?.removeCallbacksAndMessages(null)
        handler = null
    }

    fun onForeground(ctx: Context, name: String?) {
        pkg = name
        if (name == null) return
        if (handler == null) start(ctx)
        evaluate(ctx, name)
    }

    internal fun tick(ctx: Context) {
        val store = Store.of(ctx)
        val now = System.currentTimeMillis()
        store.checkExpiredSessions(now)
        if (store.masterOn) {
            val running = store.activeSession(now) != null || Rules.activeSchedules(store, now).isNotEmpty()
            if (running) store.addFocus(1)
        }
        val name = pkg ?: return
        evaluate(ctx, name)
    }

    private fun evaluate(ctx: Context, name: String) {
        val store = Store.of(ctx)
        if (!store.masterOn) return
        if (Rules.alwaysAllowed(ctx, store, name)) return
        val now = System.currentTimeMillis()

        if (name == "com.android.settings") {
            val locking = store.activeSession(now) != null || Rules.activeSchedules(store, now).isNotEmpty()
            if (locking && store.strict && now - lastBrokenAt > 60000L) {
                lastBrokenAt = now
                store.registerBroken()
            }
            return
        }

        val v = Rules.verdict(ctx, store, name, now) ?: return
        if (name == lastBlockPkg && now - lastBlockAt < 3500L) return
        lastBlockPkg = name
        lastBlockAt = now
        if (name != lastCountPkg || now - lastCountAt > 45000L) {
            lastCountPkg = name
            lastCountAt = now
            store.registerBlock(name, v.title)
        }
        showBlock(ctx, name, v)
    }

    fun showBlock(ctx: Context, pkg: String, v: Verdict) {
        val i = Intent(ctx, BlockActivity::class.java)
        i.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        )
        i.putExtra("pkg", pkg)
        i.putExtra("label", Apps.label(ctx, pkg))
        i.putExtra("title", v.title)
        i.putExtra("reason", v.reason)
        i.putExtra("until", v.until)
        i.putExtra("strict", v.strict)
        i.putExtra("style", v.style)
        i.putExtra("start", v.startsAt)
        try {
            ctx.startActivity(i)
        } catch (t: Throwable) {
            // the overlay permission is off, Android refuses the launch
        }
    }

    fun showDemo(ctx: Context) {
        val i = Intent(ctx, BlockActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val now = System.currentTimeMillis()
        i.putExtra("pkg", "com.demo.app")
        i.putExtra("label", "Demo App")
        i.putExtra("title", "LOCKED BY STUDY")
        i.putExtra("reason", "This is a preview. Your Study schedule runs 16:00 to 18:00, strict mode: no cancel, no timer.")
        i.putExtra("until", now + 42L * 60000L)
        i.putExtra("start", now)
        i.putExtra("strict", true)
        i.putExtra("demo", true)
        try {
            ctx.startActivity(i)
        } catch (t: Throwable) {
            // nothing to show it on
        }
    }

    private class Ticker(val ctx: Context) : Runnable {
        override fun run() {
            try {
                Foreground.tick(ctx)
            } catch (t: Throwable) {
                // never let one bad tick kill the watcher
            }
            Foreground.handler?.postDelayed(this, 1000L)
        }
    }

    fun secondsToNextWindow(store: Store, now: Long): Long {
        var best = Long.MAX_VALUE
        for (s in store.schedules) {
            if (!s.enabled || s.isSession) continue
            val c = Calendar.getInstance()
            c.timeInMillis = now
            val cal = c.clone() as Calendar
            cal.set(Calendar.HOUR_OF_DAY, (s.startMin / 60) % 24)
            cal.set(Calendar.MINUTE, s.startMin % 60)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            for (d in 0..7) {
                val cand = cal.clone() as Calendar
                cand.add(Calendar.DAY_OF_MONTH, d)
                if (s.days and Days.bitFor(cand.get(Calendar.DAY_OF_WEEK)) == 0) continue
                val k = String.format("%04d-%02d-%02d", cand.get(Calendar.YEAR), cand.get(Calendar.MONTH) + 1, cand.get(Calendar.DAY_OF_MONTH))
                if (s.skipDate == k) continue
                if (s.exceptions.contains(k)) continue
                val at = cand.timeInMillis
                if (at > now && at - now < best) best = at - now
            }
        }
        return if (best == Long.MAX_VALUE) -1L else best
    }
}
