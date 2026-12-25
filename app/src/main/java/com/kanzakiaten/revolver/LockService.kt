package com.kanzakiaten.revolver

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent

// ダブルタップでの画面オフと、クイックドロー（右端のつまみ）のためのユーザー補助サービス
class LockService : AccessibilityService() {
    private var quick: QuickDraw? = null

    override fun onServiceConnected() {
        instance = this
        quick?.destroy()
        quick = QuickDraw(this)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        quick?.refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { quick?.destroy(); quick = null; if (instance === this) instance = null; super.onDestroy() }

    companion object {
        @Volatile var instance: LockService? = null
        fun refreshQuick() { instance?.quick?.refresh() }
        fun lock(): Boolean {
            val s = instance ?: return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
