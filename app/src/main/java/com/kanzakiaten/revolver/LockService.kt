package com.kanzakiaten.revolver

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent

// ダブルタップでの画面オフだけに使うユーザー補助サービス。
// 決済アプリはユーザー補助がオンだと止まることがあるので、ほかの機能はここに載せない
class LockService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    companion object {
        @Volatile var instance: LockService? = null
        // ユーザー補助を自分からオフにする
        fun turnOff() { instance?.disableSelf(); instance = null }
        fun lock(): Boolean {
            val s = instance ?: return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
