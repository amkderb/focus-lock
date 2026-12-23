package com.ace.focuslock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class InstalledApp(val pkg: String, val label: String)

object Apps {
    private var cache: List<InstalledApp>? = null
    private val icons = HashMap<String, ImageBitmap?>()

    @Suppress("DEPRECATION")
    fun list(ctx: Context): List<InstalledApp> {
        val have = cache
        if (have != null) return have
        val pm = ctx.packageManager
        val out = ArrayList<InstalledApp>()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                pm.queryIntentActivities(intent, 0)
            }
        } catch (t: Throwable) {
            ArrayList<ResolveInfo>()
        }
        for (r in resolved) {
            val pkg = r.activityInfo?.packageName ?: continue
            if (pkg == ctx.packageName) continue
            val label = try {
                r.loadLabel(pm).toString()
            } catch (t: Throwable) {
                pkg
            }
            if (out.none { it.pkg == pkg }) out.add(InstalledApp(pkg, label))
        }
        out.sortBy { it.label.lowercase() }
        cache = out
        return out
    }

    fun label(ctx: Context, pkg: String): String {
        val hit = list(ctx).firstOrNull { it.pkg == pkg }
        return hit?.label ?: pkg
    }

    fun icon(ctx: Context, pkg: String): ImageBitmap? {
        if (icons.containsKey(pkg)) return icons[pkg]
        val bmp = try {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(112, 112).asImageBitmap()
        } catch (t: Throwable) {
            null
        }
        icons[pkg] = bmp
        return bmp
    }

    fun search(ctx: Context, q: String): List<InstalledApp> {
        val all = list(ctx)
        if (q.isBlank()) return all
        val needle = q.lowercase()
        return all.filter { it.label.lowercase().contains(needle) || it.pkg.lowercase().contains(needle) }
    }
}
