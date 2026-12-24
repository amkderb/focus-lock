package com.ace.focuslock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject
import java.util.Calendar

class FocusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    override fun onEnabled(context: Context) {
        refresh(context)
    }

    companion object {
        fun refresh(ctx: Context) {
            try { FocusRingWidget.refresh(ctx) } catch (t: Throwable) { }
            try {
                val mgr = AppWidgetManager.getInstance(ctx) ?: return
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, FocusWidget::class.java))
                if (ids == null || ids.isEmpty()) return
                val views = build(ctx)
                for (id in ids) mgr.updateAppWidget(id, views)
            } catch (t: Throwable) {
                // no widget host here
            }
        }

        private fun build(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.widget_focus)
            var min = 0
            var goal = 10
            var streak = 0
            try {
                val sp = ctx.getSharedPreferences("focuslock", Context.MODE_PRIVATE)
                val raw = sp.getString("state", "") ?: ""
                if (raw.isNotEmpty()) {
                    val o = JSONObject(raw)
                    goal = o.optInt("dailyGoal", 10)
                    streak = o.optInt("streak", 0)
                    val c = Calendar.getInstance()
                    val dow = c.get(Calendar.DAY_OF_WEEK)
                    val wk = o.optInt("weekendGoal", 0)
                    if ((dow == Calendar.FRIDAY || dow == Calendar.SATURDAY) && wk > 0) goal = wk
                    val days = o.optJSONObject("days") ?: JSONObject()
                    val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                    min = days.optInt(key, 0) / 60
                }
            } catch (t: Throwable) {
                // show zeros rather than fail
            }
            views.setTextViewText(R.id.widget_min, min.toString() + " MIN TODAY")
            views.setTextViewText(R.id.widget_sub, "goal " + goal + " min · streak " + streak)
            val i = Intent(ctx, MainActivity::class.java)
            val pi = PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            val startIntent = Intent(ctx, QuickActionReceiver::class.java).setAction("com.ace.focuslock.START_25")
            val spi = PendingIntent.getBroadcast(ctx, 1, startIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_start, spi)
            return views
        }
    }
}

class FocusRingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    override fun onEnabled(context: Context) {
        refresh(context)
    }

    companion object {
        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx) ?: return
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, FocusRingWidget::class.java))
                if (ids == null || ids.isEmpty()) return
                val views = build(ctx)
                for (id in ids) mgr.updateAppWidget(id, views)
            } catch (t: Throwable) {
                // no widget host here
            }
        }

        private fun build(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.widget_focus_ring)
            var min = 0
            var goal = 10
            var streak = 0
            try {
                val sp = ctx.getSharedPreferences("focuslock", Context.MODE_PRIVATE)
                val raw = sp.getString("state", "") ?: ""
                if (raw.isNotEmpty()) {
                    val o = JSONObject(raw)
                    goal = o.optInt("dailyGoal", 10)
                    streak = o.optInt("streak", 0)
                    val c = Calendar.getInstance()
                    val dow = c.get(Calendar.DAY_OF_WEEK)
                    val wk = o.optInt("weekendGoal", 0)
                    if ((dow == Calendar.FRIDAY || dow == Calendar.SATURDAY) && wk > 0) goal = wk
                    val days = o.optJSONObject("days") ?: JSONObject()
                    val key = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                    min = days.optInt(key, 0) / 60
                }
            } catch (t: Throwable) {
                // show zeros rather than fail
            }
            if (goal <= 0) goal = 1
            val pct = (min * 100 / goal).coerceIn(0, 100)
            views.setProgressBar(R.id.widget_ring_progress, 100, pct, false)
            views.setTextViewText(R.id.widget_ring_pct, pct.toString() + "%")
            views.setTextViewText(R.id.widget_ring_min, min.toString() + " MIN")
            views.setTextViewText(R.id.widget_ring_sub, "goal " + goal + " · streak " + streak)
            val i = Intent(ctx, MainActivity::class.java)
            val pi = PendingIntent.getActivity(ctx, 2, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_ring_root, pi)
            val startIntent = Intent(ctx, QuickActionReceiver::class.java).setAction("com.ace.focuslock.START_25")
            val spi = PendingIntent.getBroadcast(ctx, 3, startIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_ring_start, spi)
            return views
        }
    }
}

class QuickActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        if (intent?.action == "com.ace.focuslock.START_25") {
            try {
                val s = Store.of(ctx)
                if (s.activeSession(System.currentTimeMillis()) == null) s.startSession(25, "Quick")
                FocusWidget.refresh(ctx)
            } catch (t: Throwable) {
                // a widget tap that fails starts nothing
            }
        }
    }
}
