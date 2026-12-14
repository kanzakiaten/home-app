package com.kanzakiaten.revolver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private data class Lane(val y: Float, val speed: Float, val phase: Float, val size: Float)

private val LANES = listOf(
    Lane(0.24f, 0.9f, 0.0f, 1.0f),
    Lane(0.40f, 1.35f, 2.1f, 0.8f),
    Lane(0.56f, 0.7f, 4.0f, 1.15f),
)

// ただ遊ぶだけの射的場。上の的を撃ち、下のシリンダーを回して弾を込める
@Composable
fun PlayScreen(sound: GunSound, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    val wall: ImageBitmap = ImageBitmap.imageResource(R.drawable.wallpaper)
    val cyl: ImageBitmap = ImageBitmap.imageResource(R.drawable.cylinder)

    var time by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var rounds by remember { mutableIntStateOf(10) }
    var cylRot by remember { mutableFloatStateOf(0f) }
    var flashAt by remember { mutableStateOf<Offset?>(null) }
    var flashTime by remember { mutableFloatStateOf(-10f) }
    var lastPoints by remember { mutableIntStateOf(0) }
    val downUntil = remember { mutableStateListOf(0f, 0f, 0f) }
    val holes = remember { mutableStateListOf<Offset>() }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time = (it - start) / 1_000_000_000f }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Bg)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val rangeBottom = h * 0.72f
        val baseR = w * 0.12f
        val cylD = w * 1.05f
        val cylC = Offset(w / 2f, h + cylD * 0.08f)

        fun targetPos(i: Int, t: Float): Offset {
            val l = LANES[i]
            return Offset(w / 2f + w * 0.32f * sin(t * l.speed + l.phase), h * l.y)
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(w, h) {
                    detectTapGestures(onTap = { p ->
                        if (p.y < rangeBottom) {
                            if (rounds <= 0) {
                                sound.play(GunSe.DRY, view)
                            } else {
                                rounds -= 1
                                sound.play(GunSe.SHOT, view)
                                view.postDelayed({ sound.play(GunSe.EJECT) }, 240L)
                                flashAt = p
                                flashTime = time
                                var hit = false
                                for (i in LANES.indices) {
                                    if (time < downUntil[i]) continue
                                    val c = targetPos(i, time)
                                    val r = baseR * LANES[i].size
                                    val d = (p - c).getDistance() / r
                                    if (d <= 1f) {
                                        val pts = when {
                                            d < 0.22f -> 10
                                            d < 0.55f -> 5
                                            else -> 2
                                        }
                                        score += pts
                                        if (score > best) best = score
                                        lastPoints = pts
                                        downUntil[i] = time + 1.1f
                                        hit = true
                                        break
                                    }
                                }
                                if (!hit) {
                                    lastPoints = 0
                                    holes.add(p)
                                    if (holes.size > 24) holes.removeAt(0)
                                }
                            }
                        }
                    })
                }
                .pointerInput(w, h) {
                    var active = false
                    var lastA = 0f
                    var acc = 0f
                    detectDragGestures(
                        onDragStart = { p ->
                            active = p.y >= rangeBottom
                            val v = p - cylC
                            lastA = Math.toDegrees(atan2(v.y, v.x).toDouble()).toFloat()
                            acc = 0f
                        },
                        onDragEnd = { active = false },
                        onDragCancel = { active = false },
                    ) { change, _ ->
                        if (active) {
                            change.consume()
                            val v = change.position - cylC
                            val a = Math.toDegrees(atan2(v.y, v.x).toDouble()).toFloat()
                            var d = a - lastA
                            if (d > 180f) d -= 360f
                            if (d < -180f) d += 360f
                            lastA = a
                            cylRot += d
                            acc += kotlin.math.abs(d)
                            while (acc >= 36f) {
                                acc -= 36f
                                if (rounds < 10) {
                                    rounds += 1
                                    sound.play(GunSe.LOAD, view)
                                } else {
                                    sound.play(GunSe.TICK, view)
                                }
                            }
                        }
                    }
                }
        ) {
            // 背景
            drawImage(
                wall,
                dstSize = IntSize(w.roundToInt(), (w * wall.height / wall.width).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
            drawRect(Color(0xCC07080A))
            // レーンのレール
            LANES.forEach { l ->
                val y = h * l.y + baseR * l.size + 10f
                drawRoundRect(Color(0xFF2A2E35), Offset(w * 0.06f, y), Size(w * 0.88f, 8f), CornerRadius(4f))
                drawRoundRect(Brass.copy(alpha = 0.5f), Offset(w * 0.06f, y), Size(w * 0.88f, 2f), CornerRadius(1f))
            }
            // 外れ弾の跡
            holes.forEach { hp ->
                drawCircle(Color(0xFF050505), radius = 7f, center = hp)
                drawCircle(Color(0x55C9A15A), radius = 10f, center = hp, style = Stroke(2f))
            }
            // 的
            LANES.forEachIndexed { i, l ->
                val c = targetPos(i, time)
                val r = baseR * l.size
                val down = time < downUntil[i]
                val squash = if (down) {
                    val k = ((downUntil[i] - time) / 1.1f).coerceIn(0f, 1f)
                    // 倒れて、起き上がる
                    if (k > 0.5f) (1f - (k - 0.5f) * 2f) else (1f - k * 2f)
                } else 1f
                val sy = (if (down) (1f - squash) else 1f).coerceIn(0.08f, 1f)
                drawLine(Color(0xFF5E636A), Offset(c.x, c.y + r * sy), Offset(c.x, c.y + r + 10f), strokeWidth = 6f)
                val rings = listOf(1f to Color(0xFFE8DCC0), 0.78f to Color(0xFF1B1D21), 0.55f to Color(0xFFE8DCC0), 0.38f to Color(0xFF1B1D21), 0.22f to BrassLight)
                rings.forEach { (f, col) ->
                    drawOval(col, Offset(c.x - r * f, c.y - r * f * sy), Size(r * 2f * f, r * 2f * f * sy))
                }
                drawOval(Color(0xFF6B4A1C), Offset(c.x - r, c.y - r * sy), Size(r * 2f, r * 2f * sy), style = Stroke(3f))
            }
            // 発射の閃光
            val fa = flashAt
            val ft = time - flashTime
            if (fa != null && ft < 0.16f) {
                val k = 1f - ft / 0.16f
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFFFF1C4).copy(alpha = k), Color.Transparent), fa, 90f * (1.2f - k * 0.4f)),
                    radius = 90f, center = fa,
                )
                drawCircle(Color.White.copy(alpha = 0.08f * k), radius = w * 2f, center = fa)
            }
            // 装填用シリンダー（下）
            val dst = cylD.roundToInt()
            rotate(cylRot, cylC) {
                drawImage(
                    cyl,
                    dstOffset = IntOffset((cylC.x - cylD / 2f).roundToInt(), (cylC.y - cylD / 2f).roundToInt()),
                    dstSize = IntSize(dst, dst),
                    filterQuality = FilterQuality.High,
                )
            }
            // 残弾
            val bw = w * 0.032f
            val bh = bw * 2.6f
            val startX = w * 0.06f
            val by = h * 0.11f
            for (i in 0 until 10) {
                val x = startX + i * (bw * 1.6f)
                val loaded = i < rounds
                val body = if (loaded) Brass else Color(0xFF2A2E35)
                drawRoundRect(body, Offset(x, by + bh * 0.3f), Size(bw, bh * 0.7f), CornerRadius(bw * 0.15f))
                drawOval(if (loaded) Color(0xFF8A8F96) else Color(0xFF22262C), Offset(x, by), Size(bw, bh * 0.6f))
            }
        }

        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("射的場", color = Brass, fontSize = 14.sp, fontFamily = DisplayFont, letterSpacing = 3.sp)
            Spacer(Modifier.weight(1f))
            Text("BEST $best", color = Muted, fontSize = 13.sp, fontFamily = DisplayFont)
            Text("  $score", color = Ivory, fontSize = 30.sp, fontFamily = DisplayFont)
        }
        val ft = time - flashTime
        if (ft < 0.6f && lastPoints > 0) {
            flashAt?.let { fa ->
                Box(Modifier.fillMaxSize()) {
                    Text(
                        "+$lastPoints",
                        color = BrassLight.copy(alpha = (1f - ft / 0.6f)),
                        fontSize = 26.sp, fontFamily = DisplayFont,
                        modifier = Modifier.padding(
                            start = with(androidx.compose.ui.platform.LocalDensity.current) { fa.x.toDp() },
                            top = with(androidx.compose.ui.platform.LocalDensity.current) { (fa.y - 80f - ft * 120f).coerceAtLeast(0f).toDp() },
                        ),
                    )
                }
            }
        }
        if (rounds == 0) {
            Text(
                "弾切れ ・ 下のシリンダーを回して装填",
                color = Ivory, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center).padding(top = 120.dp)
                    .background(Color(0xCC0A0C0F)).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Suppress("unused")
private fun dist(a: Offset, b: Offset) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
