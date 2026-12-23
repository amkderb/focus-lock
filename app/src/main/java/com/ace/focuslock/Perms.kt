package com.ace.focuslock

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

data class PermState(
    val accessibility: Boolean,
    val overlay: Boolean,
    val usage: Boolean,
    val admin: Boolean
) {
    val ready: Boolean get() = accessibility && overlay
    fun count(): Int = listOf(accessibility, overlay, usage, admin).count { it }
}

object Perms {
    fun state(ctx: Context): PermState = PermState(
        accessibility = a11yOn(ctx),
        overlay = Settings.canDrawOverlays(ctx),
        usage = Usage.granted(ctx),
        admin = adminOn(ctx)
    )

    fun a11yOn(ctx: Context): Boolean {
        val live = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val flat = ComponentName(ctx, FocusAccessibility::class.java).flattenToString()
        val shortFlat = ctx.packageName + "/." + FocusAccessibility::class.java.simpleName
        return live.contains(flat) || live.contains(shortFlat) || live.contains(ctx.packageName + "/" + FocusAccessibility::class.java.name)
    }

    fun adminOn(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        return try {
            dpm.isAdminActive(ComponentName(ctx, AdminReceiver::class.java))
        } catch (t: Throwable) {
            false
        }
    }

    fun openA11y(ctx: Context) {
        safe(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openOverlay(ctx: Context) {
        safe(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
    }

    fun openUsage(ctx: Context) {
        safe(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun openAdmin(ctx: Context) {
        val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(ctx, AdminReceiver::class.java))
        i.putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            "Focus Lock uses device admin so the app cannot be uninstalled in the middle of a strict lock."
        )
        safe(ctx, i)
    }

    fun openAppSettings(ctx: Context) {
        safe(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
    }

    private fun safe(ctx: Context, i: Intent) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (t: Throwable) {
            // the settings screen is missing on this build
        }
    }
}
