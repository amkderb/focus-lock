package com.ace.focuslock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        if (intent == null) return
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val store = Store.of(ctx)
            if (Perms.a11yOn(ctx)) Foreground.start(ctx)
            ReminderScheduler.reschedule(ctx, store)
        }
    }
}
