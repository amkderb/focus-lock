package com.ace.focuslock

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

object Usage {
    private var lastAt = 0L
    private val cached = HashMap<String, Long>()

    fun startOfDay(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun todayPerPackage(ctx: Context): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now - lastAt >= 7000L) {
            cached.clear()
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                try {
                    val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startOfDay(), now)
                    if (stats != null) {
                        for (s in stats) {
                            val p = s.packageName ?: continue
                            cached[p] = (cached[p] ?: 0L) + s.totalTimeInForeground / 1000L
                        }
                    }
                } catch (t: Throwable) {
                    // no usage access, the limits cannot be measured
                }
            }
            lastAt = now
        }
        return cached.toMap()
    }

    fun usedSeconds(ctx: Context, pkgs: List<String>): Long {
        if (pkgs.isEmpty()) return 0L
        val map = todayPerPackage(ctx)
        return pkgs.sumOf { map[it] ?: 0L }
    }

    fun topApps(ctx: Context, limit: Int = 6): List<Pair<String, Long>> {
        val map = todayPerPackage(ctx)
        val out = ArrayList<Pair<String, Long>>()
        for ((p, sec) in map) {
            if (sec < 1L) continue
            if (p == ctx.packageName) continue
            out.add(Pair(p, sec))
        }
        out.sortByDescending { it.second }
        return out.take(limit)
    }

    fun granted(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = try {
            if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            }
        } catch (t: Throwable) {
            AppOpsManager.MODE_ERRORED
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
