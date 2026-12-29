package com.kanzakiaten.revolver

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.input.InputManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

// 届いた通知を、動画サイトのコメントのように右から左へ流す。どのアプリの上でも出る
object Comments {
    val SIZES = listOf("小" to 18f, "中" to 24f, "大" to 32f)
    val PLACES = listOf("上", "中", "下")
    // (上端の位置, 高さ) を画面の高さに対する割合で
    private val TALL = listOf(0.052f to 0.32f, 0.30f to 0.32f, 0.56f to 0.30f)
    private val WIDE = listOf(0.02f to 0.60f, 0.38f to 0.50f, 0.56f to 0.40f)
    private const val MAX_WAITING = 30

    private val scope = MainScope()
    @SuppressLint("StaticFieldLeak") // applicationContext で作った View だけを持つ
    private var layer: Layer? = null

    private class Item(val text: String, val pkg: String)

    // メインスレッドから呼ぶ
    fun push(ctx: Context, pkg: String, title: String, body: String, test: Boolean = false) {
        val app = ctx.applicationContext
        val prefs = Prefs(app)
        if (!test && !prefs.comments) return
        if (!QuickDraw.allowed(app)) return
        // 画面が消えている間・ロック中・支払い中は流さない（後からまとめて流すこともしない）
        if (app.getSystemService(PowerManager::class.java)?.isInteractive != true) return
        if (app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        if (QuickDraw.isQuiet) return
        val text = compose(title, if (prefs.commentBody) body else "")
        if (text.isEmpty()) return
        if (AppRepository.latest.isEmpty()) scope.launch { runCatching { AppRepository(app).load() } }

        layer?.let { if (it.size != prefs.commentSize || it.place != prefs.commentPlace) it.close() } // 設定を変えた直後
        val l = layer ?: Layer(app, prefs.commentSize, prefs.commentPlace).also {
            if (runCatching { it.attach() }.isFailure) return
            layer = it
        }
        l.add(Item(text, pkg))
    }

    private fun compose(title: String, body: String): String {
        val t = title.replace(Regex("\\s+"), " ").trim()
        val b = body.replace(Regex("\\s+"), " ").trim()
        val s = when {
            t.isEmpty() -> b
            b.isEmpty() -> t
            else -> "$t：$b"
        }
        // 絵文字の途中で切らない
        return if (s.codePointCount(0, s.length) <= 60) s else s.substring(0, s.offsetByCodePoints(0, 60)) + "…"
    }

    @SuppressLint("ViewConstructor")
    private class Layer(private val app: Context, val size: Int, val place: Int) : View(app) {
        private class Flying(val item: Item, val lane: Int, val run: CommentLanes.Run, val icon: Bitmap?)

        private val wm = app.getSystemService(WindowManager::class.java)
        private val dp = app.resources.displayMetrics.density
        private val ts = SIZES[size].second * dp
        private val laneH = ts * 1.5f
        private val landscape = app.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        private val screenH = app.resources.displayMetrics.heightPixels
        private val band = (if (landscape) WIDE else TALL)[place]
        private val count = (screenH * band.second / laneH).toInt().coerceIn(3, 9)
        private val lanes = CommentLanes(count)
        private val waiting = ArrayDeque<Item>()
        private val flying = ArrayList<Flying>()
        private var gone = false

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = ts; typeface = Typeface.DEFAULT_BOLD; color = Color.WHITE
        }
        private val edge = Paint(fill).apply {
            style = Paint.Style.STROKE; strokeWidth = ts * 0.17f; strokeJoin = Paint.Join.ROUND; color = Color.BLACK
        }
        private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun attach() {
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, (laneH * count).toInt(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.y = (screenH * band.first).toInt()
            // これより濃いと、下のアプリへのタッチを Android が止めてしまう
            lp.alpha = if (Build.VERSION.SDK_INT >= 31) {
                ((app.getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f) - 0.01f).coerceIn(0.3f, 0.95f)
            } else 0.9f
            if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            wm.addView(this, lp)
        }

        fun add(i: Item) {
            if (waiting.size >= MAX_WAITING) waiting.removeFirst()
            waiting.addLast(i)
            postInvalidateOnAnimation()
        }

        fun close() {
            if (gone) return
            gone = true
            if (layer === this) layer = null
            post { runCatching { wm.removeView(this) } }
        }

        // 向きが変わったら幅も段も変わるので作り直す
        override fun onConfigurationChanged(newConfig: Configuration?) {
            super.onConfigurationChanged(newConfig)
            if ((newConfig?.orientation == Configuration.ORIENTATION_LANDSCAPE) != landscape) close()
        }

        override fun onDraw(c: Canvas) {
            if (gone) return
            val now = SystemClock.uptimeMillis()
            val w = width.toFloat()
            flying.removeAll { it.run.end <= now }
            while (waiting.isNotEmpty()) {
                val i = waiting.first()
                val icon = AppRepository.latest.firstOrNull { it.packageName == i.pkg && it.shortcut == null }?.icon?.asAndroidBitmap()
                val tw = fill.measureText(i.text) + (if (icon != null) ts * 1.55f else 0f) + ts * 0.2f
                val (lane, run) = lanes.place(tw, w, ts, now) ?: break
                waiting.removeFirst()
                flying += Flying(i, lane, run, icon)
            }
            for (f in flying) {
                var x = f.run.x(w, now)
                val top = f.lane * laneH
                if (f.icon != null) {
                    val s = ts * 1.35f
                    val y = top + (laneH - s) / 2
                    c.drawBitmap(f.icon, null, RectF(x, y, x + s, y + s), bmp)
                    x += ts * 1.55f
                }
                val base = top + laneH / 2 - (fill.ascent() + fill.descent()) / 2
                c.drawText(f.item.text, x, base, edge)
                c.drawText(f.item.text, x, base, fill)
            }
            if (flying.isEmpty() && waiting.isEmpty()) close() else postInvalidateOnAnimation()
        }
    }
}
