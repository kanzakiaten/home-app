package com.kanzakiaten.revolver

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// クイックドロー: どのアプリの上でも、右端のつまみからシリンダーを引き抜いて次のアプリを撃つ
class QuickDraw private constructor(private val svc: Context) {
    companion object {
        // 自分のホーム画面が出ている間は、つまみを隠す
        @Volatile var homeVisible = false
        // 支払い中の誤操作を防ぐため、決済・銀行アプリを開いたら次にホームへ戻るまで隠す
        @Volatile private var quiet = false
        val isQuiet get() = quiet && !homeVisible
        private val MONEY = Regex("pay|ペイ|払い|銀行|バンク|bank|証券|カード|card|wallet|ウォレット", RegexOption.IGNORE_CASE)

        @SuppressLint("StaticFieldLeak") // 持つのは applicationContext だけ
        private var current: QuickDraw? = null

        fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)

        // 設定と許可に合わせて動かす・止める（メインスレッドから呼ぶ）
        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            if (homeVisible) quiet = false
            if (Prefs(app).quickDraw && allowed(app)) (current ?: QuickDraw(app).also { current = it }).refresh()
            else { current?.destroy(); current = null }
        }

        fun launched(a: AppEntry) {
            quiet = MONEY.containsMatchIn(a.label)
            current?.refresh()
        }
        val HEIGHTS = listOf("上" to 0.34f, "中" to 0.52f, "下" to 0.68f)
    }

    private val wm = svc.getSystemService(WindowManager::class.java)
    private val prefs = Prefs(svc)
    private val repo = AppRepository(svc)
    private val soundLazy = lazy { GunSound(svc) }
    private val sound by soundLazy
    private val scope = MainScope()
    private var tab: TabView? = null
    private var tabY = 0
    private var stage: StageView? = null
    private var locked = false
    private val dp = svc.resources.displayMetrics.density

    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            locked = when (i?.action) {
                Intent.ACTION_USER_PRESENT -> false
                // ロックがかかる前にすぐ点け直したとき
                Intent.ACTION_SCREEN_ON -> svc.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
                else -> true
            }
            if (locked) closeStage()
            refresh()
        }
    }

    private val turned = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) = refresh()
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {}
    }

    init {
        svc.registerComponentCallbacks(turned)
        Usage.init(svc)
        Progress.init(svc)
        locked = svc.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        svc.registerReceiver(screenEvents, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
    }

    fun destroy() {
        runCatching { svc.unregisterReceiver(screenEvents) }
        svc.unregisterComponentCallbacks(turned)
        closeStage()
        removeTab()
        scope.cancel()
        if (soundLazy.isInitialized()) sound.release()
    }

    // 出すべき状況かを見直す（設定・画面の向き・ロック・ホーム表示中）
    fun refresh() {
        val portrait = svc.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val want = prefs.quickDraw && !locked && portrait && !homeVisible && !quiet
        val y = (svc.resources.displayMetrics.heightPixels * HEIGHTS[prefs.quickHeight].second).toInt()
        if (!want || y != tabY) removeTab()
        if (!portrait) closeStage()
        if (want && tab == null) {
            tabY = y
            if (AppRepository.latest.isEmpty()) scope.launch { runCatching { repo.load() } }
            val v = TabView(svc)
            val ok = runCatching { wm.addView(v, tabParams(y)) }.isSuccess
            if (ok) tab = v
        }
    }

    private fun removeTab() {
        tab?.let { runCatching { wm.removeView(it) } }
        tab = null
    }

    private fun base(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun tabParams(y: Int) = base((22 * dp).toInt(), (116 * dp).toInt(), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL).apply {
        gravity = Gravity.TOP or Gravity.END
        this.y = y
    }

    private fun openStage(rawY: Float) {
        if (stage != null) return
        sound.soundOn = prefs.soundOn; sound.hapticOn = prefs.hapticOn; sound.loudShot = prefs.loudShot
        val v = StageView(svc, rawY)
        val ok = runCatching {
            wm.addView(v, base(-1, -1, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply { gravity = Gravity.TOP or Gravity.START })
        }.isSuccess
        if (ok) { stage = v; sound.play(GunSe.SWAP) }
    }

    private fun closeStage() {
        stage?.let { runCatching { wm.removeView(it) } }
        stage = null
    }

    // 右端のつまみ
    @SuppressLint("ViewConstructor")
    private inner class TabView(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var downX = 0f
        private var downY = 0f
        private var downAt = 0L
        private var moved = false
        private var sawBars = false
        private var away = false // 全画面の動画やゲームの間

        init {
            setOnApplyWindowInsetsListener { _, ins ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = ins.isVisible(WindowInsets.Type.statusBars())
                    if (bars) sawBars = true
                    setAway(sawBars && !bars)
                }
                ins
            }
        }

        private fun setAway(v: Boolean) {
            if (v == away) return
            away = v
            invalidate()
            val lp = layoutParams as? WindowManager.LayoutParams ?: return
            val f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            lp.flags = if (v) lp.flags or f else lp.flags and f.inv()
            post { runCatching { wm.updateViewLayout(this, lp) } }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            // 「戻る」ジェスチャーより先に受け取る
            if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
        }

        override fun onDraw(c: Canvas) {
            if (away) return
            val w = 6 * dp
            val r = RectF(width - w, 10 * dp, width + w, height - 10 * dp)
            p.style = Paint.Style.FILL
            p.color = Color.argb(150, 10, 12, 15)
            c.drawRoundRect(RectF(r.left - 2 * dp, r.top - 2 * dp, r.right, r.bottom + 2 * dp), 8 * dp, 8 * dp, p)
            p.color = Color.argb(225, 226, 190, 122)
            c.drawRoundRect(r, w, w, p)
            // 撃鉄のすべり止め
            p.color = Color.argb(170, 60, 40, 14)
            for (i in -3..3) {
                val y = height / 2f + i * 6 * dp
                c.drawRect(width - w + 1.5f * dp, y - 0.8f * dp, width.toFloat(), y + 0.8f * dp, p)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; downAt = SystemClock.uptimeMillis(); moved = false
                    openStage(e.rawY)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(e.rawX - downX, e.rawY - downY) > 24 * dp) moved = true
                    if (moved) stage?.aim(e.rawX, e.rawY)
                }
                MotionEvent.ACTION_UP -> {
                    val s = stage
                    if (s != null) {
                        if (moved) { s.aim(e.rawX, e.rawY); s.release() }
                        // ちょんと触っただけなら開いたままにして、タップで選べるようにする
                        else if (SystemClock.uptimeMillis() - downAt < 350L) s.latch()
                        else closeStage()
                    }
                }
                MotionEvent.ACTION_CANCEL -> closeStage()
            }
            return true
        }
    }

    // シリンダーを描く全画面の層
    @SuppressLint("ViewConstructor")
    private inner class StageView(c: Context, private val rawY: Float) : View(c) {
        private val groups = Loadout(c).loadGroups() ?: emptyList()
        private val byKey = AppRepository.latest.associateBy { it.key }
        private val badges = BadgeStore.counts.value
        private var group = groups.indices.firstOrNull { g -> groups[g].slots.any { it != null && it in byKey } } ?: 0
        private var apps = load()
        private val finish = FINISHES[Progress.state.value.finish]
        private val cyl: Bitmap = Art.cylinder(resources, finish.res).asAndroidBitmap()
        private val nums = listOf(
            R.drawable.num_1, R.drawable.num_2, R.drawable.num_3, R.drawable.num_4, R.drawable.num_5,
            R.drawable.num_6, R.drawable.num_7, R.drawable.num_8, R.drawable.num_9, R.drawable.num_10,
        ).map { Art.get(resources, it).asAndroidBitmap() }
        private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val numPaint = Paint(bmp).apply {
            if (finish.darkNumbers) colorFilter = PorterDuffColorFilter(0xFF2B1804.toInt(), PorterDuff.Mode.SRC_IN)
        }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = runCatching { resources.getFont(R.font.dela_gothic_one) }.getOrNull()
            textAlign = Paint.Align.CENTER
            setShadowLayer(10 * dp, 0f, 2 * dp, Color.BLACK)
        }
        private val openAt = SystemClock.uptimeMillis()
        private var spinAt = openAt
        private var sel = -1
        private var hubSince = 0L
        private var latched = false
        private var firedAt = 0L
        private val loc = IntArray(2)

        private val r get() = 165 * dp
        private val cx get() = width - r - 14 * dp
        private val cy get() = (rawY - loc[1]).coerceIn(r + 84 * dp, maxOf(r + 84 * dp, height - r - 56 * dp))

        private fun load(): List<AppEntry?> = groups.getOrNull(group)?.slots?.map { k -> k?.let { byKey[it] } } ?: List(CHAMBERS) { null }

        override fun onLayout(changed: Boolean, l: Int, t: Int, rr: Int, b: Int) {
            super.onLayout(changed, l, t, rr, b)
            getLocationOnScreen(loc)
        }

        fun aim(rawX: Float, rawYNow: Float) {
            if (firedAt > 0L || width == 0) return
            val x = rawX - loc[0]
            val dx = x - cx
            val dy = rawYNow - loc[1] - cy
            val d = hypot(dx, dy)
            val hub = d < r * 0.36f
            val now = SystemClock.uptimeMillis()
            if (hub) { if (hubSince == 0L) hubSince = now } else hubSince = 0L
            // 中心・外側・右端に戻したときは撃たない
            val n = if (hub || d > r * 1.18f || (!latched && x > width - 26 * dp)) -1
            else (((Math.toDegrees(atan2(dy, dx).toDouble()) + 90.0) / 36.0).roundToInt() % CHAMBERS + CHAMBERS) % CHAMBERS
            if (n != sel) {
                sel = n
                if (n >= 0) sound.play(GunSe.TICK)
            }
            invalidate()
        }

        private fun nextGroup() {
            val to = (1 until groups.size).map { (group + it) % groups.size }
                .firstOrNull { g -> groups[g].slots.any { it != null && it in byKey } } ?: return
            group = to
            apps = load()
            spinAt = SystemClock.uptimeMillis()
            sound.play(GunSe.SWAP)
            Progress.opened(to)
            invalidate()
        }

        fun latch() {
            latched = true
            hubSince = 0L
            val lp = layoutParams as? WindowManager.LayoutParams ?: return closeStage()
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            runCatching { wm.updateViewLayout(this, lp) }.onFailure { closeStage() }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (!latched || firedAt > 0L) return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> aim(e.rawX, e.rawY)
                MotionEvent.ACTION_UP -> {
                    val d = hypot(e.rawX - loc[0] - cx, e.rawY - loc[1] - cy)
                    if (sel < 0 && d < r * 0.36f) { hubSince = 0L; nextGroup() } else release()
                }
                MotionEvent.ACTION_CANCEL -> closeStage()
            }
            return true
        }

        fun release() {
            if (firedAt > 0L) return
            val a = apps.getOrNull(sel)
            if (a == null) {
                sound.play(if (sel >= 0) GunSe.DRY else GunSe.TAP)
                closeStage()
                return
            }
            firedAt = SystemClock.uptimeMillis()
            sound.play(GunSe.SHOT)
            invalidate()
            postDelayed({ repo.launch(a) }, 90L)
            postDelayed({ sound.play(GunSe.EJECT) }, 260L)
            postDelayed({ if (stage === this) closeStage() }, 320L)
        }

        private fun ease(t: Float): Float { val u = 1f - t.coerceIn(0f, 1f); return 1f - u * u * u }

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis()
            // 中心で止めていると次のシリンダーへ
            if (!latched && hubSince > 0L && now - hubSince > 480L) { hubSince = now + 260L; nextGroup() }
            val open = ease((now - openAt) / 190f)
            val spin = ease((now - spinAt) / 320f)
            val fire = if (firedAt > 0L) ((now - firedAt) / 300f).coerceIn(0f, 1f) else 0f
            c.drawColor(Color.argb((170 * open * (1f - fire)).toInt(), 4, 5, 7))
            val x = cx + (1f - open) * r * 1.5f + if (fire > 0f) sin(fire * Math.PI).toFloat() * 14 * dp else 0f
            val y = cy
            val k = r / 627f
            val turn = -(1f - spin) * 216f
            val alpha = (255 * (1f - fire * fire)).toInt()
            bmp.alpha = alpha; numPaint.alpha = alpha

            c.save()
            c.rotate(turn, x, y)
            c.drawBitmap(cyl, null, RectF(x - SRC_CX * k, y - SRC_CY * k, x + (SRC_SIZE - SRC_CX) * k, y + (SRC_SIZE - SRC_CY) * k), bmp)
            c.restore()

            fun at(i: Int, radius: Float): Pair<Float, Float> {
                val a = Math.toRadians(-90.0 + 36.0 * i + turn)
                return (x + radius * cos(a).toFloat()) to (y + radius * sin(a).toFloat())
            }
            nums.forEachIndexed { i, n ->
                val (px, py) = at(i, 484f * k)
                val h = 64f * k; val w = h * n.width / n.height
                c.drawBitmap(n, null, RectF(px - w / 2, py - h / 2, px + w / 2, py + h / 2), numPaint)
            }
            for (i in 0 until CHAMBERS) if (i != sel) chamber(c, i, at(i, 352f * k), k, 1f)
            // 選んでいる薬室は手前に大きく
            if (sel >= 0) {
                val pos = at(sel, 352f * k)
                val rad = 180f * k * 0.95f
                p.style = Paint.Style.FILL
                p.shader = RadialGradient(pos.first, pos.second, rad * (1f + 3f * fire), intArrayOf(Color.argb((210 * (1f - fire)).toInt(), 255, 220, 140), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                c.drawCircle(pos.first, pos.second, rad * (1f + 3f * fire), p)
                p.shader = null
                chamber(c, sel, pos, k, 1.32f + 1.6f * fire)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2.5f * dp
                p.color = Color.argb(alpha, 226, 190, 122)
                c.drawCircle(pos.first, pos.second, 90f * k * (1.36f + 1.8f * fire), p)
            }
            // 名前
            val a = apps.getOrNull(sel)
            val name = a?.label ?: if (sel >= 0) "空" else "${group + 1}  ${groups.getOrNull(group)?.name ?: ""}"
            text.color = if (a != null) Color.rgb(234, 220, 184) else Color.rgb(201, 161, 90)
            text.alpha = (255 * open * (1f - fire)).toInt()
            text.textSize = (if (a != null) 27 else 17) * dp
            val max = width - 32 * dp
            val tw = text.measureText(name)
            if (tw > max) text.textSize *= max / tw
            val half = text.measureText(name) / 2
            c.drawText(name, x.coerceIn(16 * dp + half, maxOf(16 * dp + half, width - 16 * dp - half)), y - r - 26 * dp, text)

            if (open < 1f || spin < 1f || (fire > 0f && fire < 1f) || (hubSince > 0L && !latched)) postInvalidateOnAnimation()
        }

        private fun chamber(c: Canvas, i: Int, pos: Pair<Float, Float>, k: Float, scale: Float) {
            val a = apps.getOrNull(i) ?: return
            val h = 90f * k * scale
            val (px, py) = pos
            c.drawBitmap(a.icon.asAndroidBitmap(), null, RectF(px - h, py - h, px + h, py + h), bmp)
            if (badges.of(a) > 0) {
                p.style = Paint.Style.FILL
                p.color = Color.rgb(20, 17, 11)
                c.drawCircle(px + h * 0.72f, py - h * 0.72f, 6.5f * dp, p)
                p.color = Color.rgb(226, 190, 122)
                c.drawCircle(px + h * 0.72f, py - h * 0.72f, 5 * dp, p)
            }
        }
    }
}
