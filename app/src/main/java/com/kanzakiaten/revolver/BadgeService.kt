package com.kanzakiaten.revolver

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// マガジンに込める1発 = 1件の通知
data class NotifRound(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val time: Long,
    val clearable: Boolean,
    val contentIntent: PendingIntent?,
)

object BadgeStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts
    private val _rounds = MutableStateFlow<List<NotifRound>>(emptyList())
    val rounds: StateFlow<List<NotifRound>> = _rounds
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    fun set(map: Map<String, Int>) { _counts.value = map }
    internal fun setRounds(list: List<NotifRound>) { _rounds.value = list }
    internal fun setConnected(v: Boolean) { _connected.value = v }

    @Volatile internal var service: BadgeService? = null

    // 排莢 = 通知を消す
    fun eject(key: String) {
        try { service?.cancelNotification(key) } catch (_: Exception) {}
    }

    fun ejectAll() {
        try { service?.cancelAllNotifications() } catch (_: Exception) {}
    }
}

// 通知の数をアプリごとに数えて、薬室のバッジとマガジンに使う
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() {
        BadgeStore.service = this
        BadgeStore.setConnected(true)
        refresh()
        // 再起動やアプリ更新のあと、ホームを開く前でもつまみを戻す
        QuickDraw.sync(this)
    }

    override fun onListenerDisconnected() {
        BadgeStore.service = null
        BadgeStore.setConnected(false)
        BadgeStore.set(emptyMap())
        BadgeStore.setRounds(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val list = try { activeNotifications } catch (_: Exception) { null } ?: return
        val map = HashMap<String, Int>()
        val rounds = ArrayList<NotifRound>()
        for (n in list) {
            if (n.isOngoing) continue
            if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (n.packageName == packageName) continue
            map[n.packageName] = (map[n.packageName] ?: 0) + 1
            val ex = n.notification.extras
            val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            rounds += NotifRound(
                key = n.key,
                pkg = n.packageName,
                title = title,
                text = text,
                time = n.postTime,
                clearable = n.isClearable,
                contentIntent = n.notification.contentIntent,
            )
        }
        rounds.sortByDescending { it.time }
        BadgeStore.set(map)
        BadgeStore.setRounds(rounds)
    }
}
