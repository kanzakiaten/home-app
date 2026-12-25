package com.kanzakiaten.revolver

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// ロック画面などでシリンダーが回り続けるライブ壁紙
class RevolverWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SpinEngine()

    inner class SpinEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var visible = false
        private var w = 0
        private var h = 0
        private var bgSrc: Bitmap? = null
        private var cylSrc: Bitmap? = null
        private var finish = 0
        private var numSrc: List<Bitmap> = emptyList()
        private var bg: Bitmap? = null
        private var cyl: Bitmap? = null
        private var k = 1f
        private val start = SystemClock.uptimeMillis()
        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, 33L)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            val o = BitmapFactory.Options().apply { inScaled = false }
            bgSrc = BitmapFactory.decodeResource(resources, R.drawable.lock_bg, o)
            finish = Progress.finishRes(this@RevolverWallpaperService)
            cylSrc = BitmapFactory.decodeResource(resources, finish, o)
            numSrc = listOf(
                R.drawable.num_1, R.drawable.num_2, R.drawable.num_3, R.drawable.num_4, R.drawable.num_5,
                R.drawable.num_6, R.drawable.num_7, R.drawable.num_8, R.drawable.num_9, R.drawable.num_10,
            ).map { BitmapFactory.decodeResource(resources, it, o) }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width
            h = height
            bgSrc?.let { b ->
                val s = max(w / b.width.toFloat(), h / b.height.toFloat())
                bg = Bitmap.createScaledBitmap(b, (b.width * s).roundToInt(), (b.height * s).roundToInt(), true)
            }
            k = (w * 0.907f) / 1254f
            cylSrc?.let { c ->
                val size = (1254f * k).roundToInt().coerceAtLeast(1)
                cyl = Bitmap.createScaledBitmap(c, size, size, true)
            }
            drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            // ホームで仕上げを替えたら、こちらも合わせる
            val now = Progress.finishRes(this@RevolverWallpaperService)
            if (v && now != finish) {
                finish = now
                val c = BitmapFactory.decodeResource(resources, now, BitmapFactory.Options().apply { inScaled = false })
                cylSrc = c
                if (w > 0) {
                    val size = (1254f * k).roundToInt().coerceAtLeast(1)
                    cyl = Bitmap.createScaledBitmap(c, size, size, true)
                }
            }
            handler.removeCallbacks(frame)
            if (v) handler.post(frame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        private fun drawFrame() {
            if (w == 0 || h == 0) return
            val holder = surfaceHolder
            val c: Canvas = try { holder.lockCanvas() } catch (_: Exception) { null } ?: return
            try {
                c.drawColor(Color.BLACK)
                bg?.let { b -> c.drawBitmap(b, (w - b.width) / 2f, 0f, paint) }
                val cb = cyl
                if (cb != null) {
                    val cx = w / 2f
                    val cy = h * 0.70f
                    val angle = ((SystemClock.uptimeMillis() - start) % 10000L) / 10000f * 360f
                    c.save()
                    c.rotate(angle, cx, cy)
                    c.drawBitmap(cb, cx - 621f * k, cy - 619f * k, paint)
                    c.restore()
                    numSrc.forEachIndexed { i, nb ->
                        val a = Math.toRadians(-90.0 + 36.0 * i + angle)
                        val px = cx + 484f * k * cos(a).toFloat()
                        val py = cy + 484f * k * sin(a).toFloat()
                        val nh = 64f * k
                        val nw = nh * nb.width / nb.height
                        c.drawBitmap(nb, null, RectF(px - nw / 2f, py - nh / 2f, px + nw / 2f, py + nh / 2f), paint)
                    }
                }
            } finally {
                holder.unlockCanvasAndPost(c)
            }
        }
    }
}
