package com.kanzakiaten.revolver

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.roundToInt

// 構えて撃つ用の弾倉。閉じている間は画面の右に隠れ、振ると出てきて回して込める
class GunState {
    val loaded = mutableStateListOf(*Array(CHAMBERS) { true })
    var top by mutableIntStateOf(0)
    val slide = Animatable(0f)
    val rot = Animatable(0f)
    var lastStep = 0
    val isOpen: Boolean get() = slide.targetValue > 0.5f

    fun topFromRot(): Int {
        val r = (-rot.value / 36f).roundToInt()
        return ((r % CHAMBERS) + CHAMBERS) % CHAMBERS
    }
}

@Composable
fun GunOverlay(g: GunState, sound: GunSound, view: View) {
    val s = g.slide.value
    if (s <= 0.001f) return
    val cyl: ImageBitmap = ImageBitmap.imageResource(R.drawable.cylinder)
    val live: ImageBitmap = ImageBitmap.imageResource(R.drawable.cartridge_live)
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val d = w * 0.96f
        val k = d / SRC_SIZE
        fun center() = Offset(w / 2f + (1f - g.slide.value) * w * 1.1f, h * 0.52f)
        fun angle(p: Offset): Float {
            val v = p - center()
            return Math.toDegrees(atan2(v.y, v.x).toDouble()).toFloat()
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { } }
                .pointerInput(Unit) {
                    var lastA = 0f
                    detectDragGestures(
                        onDragStart = { p -> lastA = angle(p) },
                        onDragEnd = {
                            scope.launch {
                                g.rot.animateTo((g.rot.value / 36f).roundToInt() * 36f, spring(dampingRatio = 0.5f, stiffness = 600f))
                                sound.play(GunSe.LOCK, view)
                            }
                        },
                    ) { change, _ ->
                        change.consume()
                        val a = angle(change.position)
                        var dd = a - lastA
                        if (dd > 180f) dd -= 360f
                        if (dd < -180f) dd += 360f
                        lastA = a
                        val nv = g.rot.value + dd
                        scope.launch { g.rot.snapTo(nv) }
                        val step = (-nv / 36f).roundToInt()
                        if (step != g.lastStep) {
                            g.lastStep = step
                            val top = ((step % CHAMBERS) + CHAMBERS) % CHAMBERS
                            if (!g.loaded[top]) {
                                g.loaded[top] = true
                                sound.play(GunSe.LOAD, view)
                            } else {
                                sound.play(GunSe.TICK, view)
                            }
                        }
                    }
                }
        ) {
            val c = center()
            drawRect(Color.Black.copy(alpha = 0.62f * s))
            val dst = (SRC_SIZE * k).roundToInt()
            rotate(g.rot.value, c) {
                drawImage(
                    cyl,
                    dstOffset = IntOffset((c.x - SRC_CX * k).roundToInt(), (c.y - SRC_CY * k).roundToInt()),
                    dstSize = IntSize(dst, dst),
                    filterQuality = FilterQuality.High,
                )
                HOLES.forEachIndexed { i, hp ->
                    if (g.loaded[i]) {
                        val p = c + (hp - Offset(SRC_CX, SRC_CY)) * k
                        val sz = (93f * k * 1.72f).roundToInt()
                        drawCircle(Color(0xAA000000), radius = 93f * k * 0.9f, center = p + Offset(0f, 4f))
                        drawImage(
                            live,
                            dstOffset = IntOffset((p.x - sz / 2f).roundToInt(), (p.y - sz / 2f).roundToInt()),
                            dstSize = IntSize(sz, sz),
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
            }
            val gy = c.y - 352f * k - 93f * k - 22f
            val tri = Path().apply {
                moveTo(c.x - 22f, gy - 20f); lineTo(c.x + 22f, gy - 20f); lineTo(c.x, gy + 10f); close()
            }
            drawPath(tri, BrassLight)
        }
    }
}
