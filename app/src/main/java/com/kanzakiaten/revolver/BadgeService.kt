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

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        super.onNotificationPosted(sbn, rankingMap)
        if (sbn != null) runCatching { flow(sbn, rankingMap) }
    }

    // 同じ内容の更新を何度も流さないための控え
    private val flowed = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 100
    }

    // 画面に流す通知を選ぶ。進行中・音楽・ダウンロード・サイレント・おやすみモードで止めたものは流さない
    private fun flow(n: StatusBarNotification, ranks: RankingMap?) {
        val no = n.notification
        if (n.isOngoing || n.packageName == packageName) return
        if (no.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (no.category == Notification.CATEGORY_TRANSPORT || no.category == Notification.CATEGORY_PROGRESS) return
        val ex = no.extras ?: return
        if (ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0) return
        val r = Ranking()
        if (ranks?.getRanking(n.key, r) == true) {
            if (r.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT || !r.matchesInterruptionFilter()) return
        }
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_TEXT) ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        val now = title + "\n" + text
        if (flowed.put(n.key, now) == now) return
        val prefs = Prefs(this)
        if (prefs.comments) prefs.addCommentApp(n.packageName)
        Comments.push(this, n.packageName, title, text)
    }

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
