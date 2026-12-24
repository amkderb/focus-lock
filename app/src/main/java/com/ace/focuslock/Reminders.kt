package com.ace.focuslock

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL = "focus_reminders"
    private const val REQ = 7101

    data class NextLock(val at: Long, val name: String)

    fun ensureChannel(ctx: Context) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL) == null) {
                    val ch = NotificationChannel(CHANNEL, "Lock reminders", NotificationManager.IMPORTANCE_DEFAULT)
                    ch.description = "Reminds you before a scheduled lock starts"
                    nm.createNotificationChannel(ch)
                }
            }
        } catch (t: Throwable) {
            // a device without notifications still schedules nothing
        }
    }

    fun nextStart(store: Store, now: Long): NextLock? {
        var best: NextLock? = null
        for (s in store.schedules) {
            if (!s.enabled || s.isSession) continue
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            cal.set(Calendar.HOUR_OF_DAY, (s.startMin / 60) % 24)
            cal.set(Calendar.MINUTE, s.startMin % 60)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            for (d in 0..7) {
                val c = cal.clone() as Calendar
                c.add(Calendar.DAY_OF_MONTH, d)
                if (s.days and Days.bitFor(c.get(Calendar.DAY_OF_WEEK)) == 0) continue
                val k = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                if (s.skipDate == k) continue
                if (s.exceptions.contains(k)) continue
                val at = c.timeInMillis
                if (at > now + 5000L && (best == null || at < best.at)) best = NextLock(at, s.name)
            }
        }
        return best
    }

    fun reschedule(ctx: Context, store: Store) {
        try {
            ensureChannel(ctx)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val base = Intent(ctx, RemindReceiver::class.java).setAction("com.ace.focuslock.REMIND")
            val old = PendingIntent.getBroadcast(ctx, REQ, base, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.cancel(old)
            if (store.remindBefore <= 0 || !store.masterOn) return
            val now = System.currentTimeMillis()
            val nx = nextStart(store, now) ?: return
            val trigger = nx.at - store.remindBefore * 60000L
            val at = if (trigger > now + 2000L) trigger else nx.at
            val i = Intent(ctx, RemindReceiver::class.java).setAction("com.ace.focuslock.REMIND")
            i.putExtra("name", nx.name)
            i.putExtra("at", nx.at)
            i.putExtra("min", store.remindBefore)
            val pi = PendingIntent.getBroadcast(ctx, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (t: Throwable) {
            // no alarm service here
        }
    }

    fun notifyNow(ctx: Context, name: String, at: Long, min: Int) {
        try {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val open = Intent(ctx, MainActivity::class.java)
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(ctx, 7202, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title = name + " starts at " + clockLabel(at)
            val body = "Focus Lock turns on in " + min + " min. Last chance to wrap up."
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            nm.notify(7301, n)
        } catch (t: Throwable) {
            // notifications off, the lock still starts on time
        }
    }
}

class RemindReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        try {
            val store = Store.of(ctx)
            val name = intent?.getStringExtra("name") ?: "Focus Lock"
            val at = intent?.getLongExtra("at", 0L) ?: 0L
            val min = intent?.getIntExtra("min", store.remindBefore) ?: store.remindBefore
            if (store.remindBefore > 0 && store.masterOn && at > 0L) {
                ReminderScheduler.notifyNow(ctx, name, at, min)
            }
            ReminderScheduler.reschedule(ctx, store)
        } catch (t: Throwable) {
            // a reminder that fails changes nothing
        }
    }
}
