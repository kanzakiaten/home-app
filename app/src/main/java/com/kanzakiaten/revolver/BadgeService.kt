package com.kanzakiaten.revolver

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object BadgeStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts
    fun set(map: Map<String, Int>) { _counts.value = map }
}

// 通知の数をアプリごとに数えて、薬室のバッジに使う
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onListenerDisconnected() = BadgeStore.set(emptyMap())
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val list = try { activeNotifications } catch (_: Exception) { null } ?: return
        val map = HashMap<String, Int>()
        for (n in list) {
            if (n.isOngoing) continue
            if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            map[n.packageName] = (map[n.packageName] ?: 0) + 1
        }
        BadgeStore.set(map)
    }
}
