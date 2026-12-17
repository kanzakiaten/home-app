package com.kanzakiaten.revolver

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

// ホームに置いたウィジェット1つ分。位置とサイズはdp。
// id > 0 : Androidのウィジェット / id < 0 : このアプリ内蔵のウィジェット
// page 0 = ホーム / 1 = 右のウィジェットページ
data class PlacedWidget(val id: Int, val x: Float, val y: Float, val w: Float, val h: Float, val page: Int = 0)

object WidgetPage {
    const val HOME = 0
    const val RIGHT = 1
}

object BuiltinWidget {
    const val AMMO = -1      // 弾数（電池残量）
    const val MAGAZINE = -2  // マガジン（通知）
    val ALL = listOf(AMMO, MAGAZINE)
    fun label(id: Int) = when (id) {
        AMMO -> "弾数ゲージ（電池）"
        MAGAZINE -> "マガジン（通知）"
        else -> ""
    }
    fun defaultSize(id: Int) = when (id) {
        AMMO -> 210f to 46f
        else -> 210f to 46f
    }
}

object WidgetStore {
    private const val PREF = "widgets"
    private val _items = MutableStateFlow<List<PlacedWidget>>(emptyList())
    val items: StateFlow<List<PlacedWidget>> = _items
    private var appCtx: Context? = null

    fun init(ctx: Context) {
        if (appCtx != null) return
        appCtx = ctx.applicationContext
        val p = prefs()
        if (!p.getBoolean("init", false)) {
            // 初回: 時計の下に内蔵ウィジェットを2つ置いておく
            _items.value = listOf(
                PlacedWidget(BuiltinWidget.AMMO, 16f, 16f, 210f, 46f, WidgetPage.RIGHT),
                PlacedWidget(BuiltinWidget.MAGAZINE, 16f, 74f, 210f, 46f, WidgetPage.RIGHT),
            )
            save()
            p.edit().putBoolean("init", true).apply()
        } else {
            _items.value = p.getString("list", "").orEmpty().lines().mapNotNull { line ->
                val f = line.split(',')
                if (f.size < 5) null else runCatching {
                    PlacedWidget(
                        f[0].toInt(), f[1].toFloat(), f[2].toFloat(), f[3].toFloat(), f[4].toFloat(),
                        f.getOrNull(5)?.toIntOrNull() ?: WidgetPage.HOME,
                    )
                }.getOrNull()
            }
        }
        moveHomeWidgetsRight()
    }

    private fun prefs() = appCtx!!.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    // ホームに置いていたウィジェットは、右のウィジェットページへ移す（1回だけ）
    private fun moveHomeWidgetsRight() {
        val p = prefs()
        if (p.getBoolean("moved_right_v1", false)) return
        var y = 16f
        _items.value = _items.value.map { w ->
            if (w.page == WidgetPage.HOME) {
                val moved = w.copy(page = WidgetPage.RIGHT, x = 16f, y = y)
                y += w.h + 12f
                moved
            } else w
        }
        save()
        p.edit().putBoolean("moved_right_v1", true).apply()
    }

    private fun save() {
        prefs().edit().putString("list", _items.value.joinToString("\n") { "${it.id},${it.x},${it.y},${it.w},${it.h},${it.page}" }).apply()
    }

    fun add(w: PlacedWidget) { _items.value = _items.value.filter { it.id != w.id } + w; save() }
    fun update(w: PlacedWidget) { _items.value = _items.value.map { if (it.id == w.id) w else it }; save() }
    fun remove(id: Int) {
        _items.value = _items.value.filter { it.id != id }
        save()
        if (id > 0) WidgetHub.delete(id)
    }
    fun has(id: Int) = _items.value.any { it.id == id }

    // 新しく置くときの高さ: そのページで一番下にあるウィジェットのすぐ下
    fun nextY(page: Int, start: Float): Float {
        val bottom = _items.value.filter { it.page == page }.maxOfOrNull { it.y + it.h } ?: return start
        return maxOf(start, bottom + 12f)
    }
}

// 長押しを検知できるウィジェット表示（長押しで配置編集に入る）
class LongPressHostView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: (() -> Unit)? = null
    private var downX = 0f
    private var downY = 0f
    private var fired = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val longRun = Runnable {
        fired = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        onLongPress?.invoke()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fired = false
                downX = ev.x; downY = ev.y
                postDelayed(longRun, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(longRun)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longRun)
        }
        return fired
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (fired) {
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) fired = false
            return true
        }
        return super.onTouchEvent(ev)
    }

    override fun cancelLongPress() {
        super.cancelLongPress()
        removeCallbacks(longRun)
    }
}

class RevolverWidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        LongPressHostView(context)

    companion object { const val HOST_ID = 0x5256 }
}

object WidgetHub {
    private var host: RevolverWidgetHost? = null
    private var manager: AppWidgetManager? = null
    private val views = HashMap<Int, LongPressHostView>()

    fun init(ctx: Context) {
        if (host != null) return
        host = RevolverWidgetHost(ctx.applicationContext)
        manager = AppWidgetManager.getInstance(ctx.applicationContext)
    }

    fun host() = host!!
    fun manager() = manager!!

    fun startListening() = runCatching { host?.startListening() }
    fun stopListening() = runCatching { host?.stopListening() }

    fun providers(): List<AppWidgetProviderInfo> = runCatching { manager().installedProviders }.getOrDefault(emptyList())

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager().getAppWidgetInfo(id) }.getOrNull()

    // 同じウィジェットは表示し直しても同じViewを使う（中身が消えないように）
    fun viewFor(ctx: Context, id: Int): LongPressHostView? {
        views[id]?.let { v ->
            (v.parent as? ViewGroup)?.removeView(v)
            return v
        }
        val info = info(id) ?: return null
        val v = runCatching { host().createView(ctx.applicationContext, id, info) as LongPressHostView }.getOrNull() ?: return null
        views[id] = v
        return v
    }

    // ウィジェット側に今の大きさを伝える（中身のレイアウトが変わる）
    fun reportSize(id: Int, wDp: Float, hDp: Float) {
        if (id <= 0) return
        val b = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp.toInt())
        }
        runCatching { manager().updateAppWidgetOptions(id, b) }
    }

    fun delete(id: Int) {
        views.remove(id)
        runCatching { host?.deleteAppWidgetId(id) }
    }

    // 置いていないのに確保されたままのIDを片付ける
    fun cleanup(keep: Set<Int>) {
        val ids = runCatching { host?.appWidgetIds }.getOrNull() ?: return
        for (id in ids) if (id !in keep) delete(id)
    }
}
