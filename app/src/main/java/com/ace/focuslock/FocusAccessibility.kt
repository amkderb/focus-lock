package com.ace.focuslock

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class FocusAccessibility : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        Foreground.start(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val name = event.packageName?.toString()
            if (!name.isNullOrEmpty()) Foreground.onForeground(applicationContext, name)
        }
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        Foreground.stop()
        super.onDestroy()
    }
}
