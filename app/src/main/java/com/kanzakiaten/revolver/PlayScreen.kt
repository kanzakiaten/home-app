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
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private data class Casing(val x0: Float, val y0: Float, val vx: Float, val vy: Float, val spin: Float, val a0: Float, val t0: Float)

// 横から見た薬莢を描く
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCasing(center: Offset, angle: Float, len: Float, wid: Float) {
    rotate(angle, center) {
        val left = center.x - len / 2f
        val top = center.y - wid / 2f
        val brass = Brush.verticalGradient(
            listOf(Color(0xFFFBE9B8), Color(0xFFD7AE62), Color(0xFF9A6E2E), Color(0xFF6B4A1C)),
            startY = top, endY = top + wid,
        )
        drawRoundRect(brass, Offset(left + len * 0.09f, top), Size(len * 0.91f, wid), CornerRadius(wid * 0.14f))
        drawRoundRect(brass, Offset(left, top - wid * 0.07f), Size(len * 0.09f, wid * 1.14f), CornerRadius(wid * 0.1f))
        drawRect(Color(0xFF4A3212), Offset(left + len * 0.09f, top + wid * 0.04f), Size(len * 0.035f, wid * 0.92f))
        drawOval(Color(0xFF241806), Offset(left + len * 0.955f, top + wid * 0.1f), Size(len * 0.07f, wid * 0.8f))
        drawRect(Color.White.copy(alpha = 0.35f), Offset(left + len * 0.15f, top + wid * 0.16f), Size(len * 0.76f, wid * 0.08f))
    }
}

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
    // 薬室ごとの装填状態（上の位置で撃つ・込める）
    // 0 = 空, 1 = 実包
    val loaded = remember { mutableStateListOf(*Array(10) { 1 }) }
    val liveImg: ImageBitmap = ImageBitmap.imageResource(R.drawable.cartridge_live)
    val casings = remember { mutableStateListOf<Casing>() }
    val cylRot = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var flashAt by remember { mutableStateOf<Offset?>(null) }
    var flashTime by remember { mutableFloatStateOf(-10f) }
    var lastPoints by remember { mutableIntStateOf(0) }
    val downUntil = remember { mutableStateListOf(0f, 0f, 0f) }
    val holes = remember { mutableStateListOf<Offset>() }
    var lastChamber by remember { mutableIntStateOf(0) }
    // 真上にある薬室の番号
    fun topIndex(angle: Float): Int {
        val r = (-angle / 36f).roundToInt()
        return ((r % 10) + 10) % 10
    }
    var lastPassSound by remember { mutableStateOf(0L) }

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

        fun onChamberPass(angle: Float) {
            val step = (-angle / 36f).roundToInt()
            if (step != lastChamber) {
                lastChamber = step
                val top = topIndex(angle)
                val now = android.os.SystemClock.uptimeMillis()
                val quiet = now - lastPassSound <= 30L
                if (!quiet) lastPassSound = now
                if (loaded[top] == 0) {
                    loaded[top] = 1
                    if (!quiet) sound.play(GunSe.LOAD, view)
                } else if (!quiet) {
                    sound.play(GunSe.TICK, view)
                }
            }
        }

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
                            // 撃鉄を起こすとシリンダーが1つ進み、上に来た薬室を撃つ
                            val cur = cylRot.value
                            val base = (cur / 36f).roundToInt() * 36f
                            val next = base - 36f
                            val top = topIndex(next)
                            lastChamber = (-next / 36f).roundToInt()
                            scope.launch { cylRot.animateTo(next, tween(90, easing = FastOutSlowInEasing)) }
                            if (loaded[top] != 1) {
                                sound.play(GunSe.DRY, view)
                            } else {
                                loaded[top] = 0
                                sound.play(GunSe.SHOT, view)
                                // 排莢: 薬莢が上の薬室から飛び出す
                                val kk = cylD / SRC_SIZE
                                val gx = cylC.x
                                val gy = cylC.y - 352f * kk
                                val rnd = java.util.Random()
                                casings.add(
                                    Casing(
                                        gx, gy,
                                        vx = (500f + rnd.nextFloat() * 500f) * (if (rnd.nextBoolean()) 1f else -1f),
                                        vy = -(1500f + rnd.nextFloat() * 500f),
                                        spin = (700f + rnd.nextFloat() * 700f) * (if (rnd.nextBoolean()) 1f else -1f),
                                        a0 = -90f, t0 = time,
                                    )
                                )
                                if (casings.size > 8) casings.removeAt(0)
                                view.postDelayed({ sound.play(GunSe.EJECT) }, 60L)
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
                    val samples = ArrayDeque<Pair<Long, Float>>()
                    var total = 0f
                    detectDragGestures(
                        onDragStart = { p ->
                            active = p.y >= rangeBottom - 40f
                            val v = p - cylC
                            lastA = Math.toDegrees(atan2(v.y, v.x).toDouble()).toFloat()
                            samples.clear(); total = 0f
                            if (active) scope.launch { cylRot.stop() }
                        },
                        onDragEnd = {
                            if (active) {
                                active = false
                                val v = if (samples.size < 2) 0f else {
                                    val (t0, a0) = samples.first(); val (t1, a1) = samples.last()
                                    ((a1 - a0) / ((t1 - t0).coerceAtLeast(1L) / 1000f)).coerceIn(-4000f, 4000f)
                                }
                                scope.launch {
                                    if (kotlin.math.abs(v) > 300f) {
                                        cylRot.animateDecay(v, exponentialDecay(frictionMultiplier = 0.5f)) {
                                            onChamberPass(value)
                                        }
                                    }
                                    val target = (cylRot.value / 36f).roundToInt() * 36f
                                    cylRot.animateTo(target, spring(dampingRatio = 0.5f, stiffness = 600f))
                                    sound.play(GunSe.LOCK, view)
                                }
                            }
                        },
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
                            total += d
                            samples.addLast(change.uptimeMillis to total)
                            while (samples.size > 2 && change.uptimeMillis - samples.first().first > 100L) samples.removeFirst()
                            val nv = cylRot.value + d
                            scope.launch { cylRot.snapTo(nv) }
                            onChamberPass(nv)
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
            // 装填用シリンダー（下）: 込めた弾が薬室に見える
            val k = cylD / SRC_SIZE
            val dst = (SRC_SIZE * k).roundToInt()
            val r = cylRot.value
            rotate(r, cylC) {
                drawImage(
                    cyl,
                    dstOffset = IntOffset((cylC.x - SRC_CX * k).roundToInt(), (cylC.y - SRC_CY * k).roundToInt()),
                    dstSize = IntSize(dst, dst),
                    filterQuality = FilterQuality.High,
                )
                HOLES.forEachIndexed { i, hp ->
                    val st = loaded[i]
                    if (st != 0) {
                        val c = cylC + (hp - Offset(SRC_CX, SRC_CY)) * k
                        val hr = 93f * k
                        val img = liveImg
                        val sz = (hr * 1.72f).roundToInt()
                        drawCircle(Color(0xAA000000), radius = hr * 0.9f, center = c + Offset(0f, 4f))
                        drawImage(
                            img,
                            dstOffset = IntOffset((c.x - sz / 2f).roundToInt(), (c.y - sz / 2f).roundToInt()),
                            dstSize = IntSize(sz, sz),
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
            }
            // 飛んでいく薬莢
            val kk2 = cylD / SRC_SIZE
            casings.forEach { cs ->
                val t = time - cs.t0
                if (t in 0f..2.0f) {
                    val x = cs.x0 + cs.vx * t
                    val y = cs.y0 + cs.vy * t + 0.5f * 4200f * t * t
                    val pop = (0.55f + t / 0.08f * 0.45f).coerceAtMost(1f)
                    drawCasing(Offset(x, y), cs.a0 + cs.spin * t, 230f * kk2 * pop, 100f * kk2 * pop)
                }
            }
            // 装填・発射位置の目印（真上）
            val gate = cylC + Offset(0f, -352f * k - 93f * k - 18f)
            val tri = androidx.compose.ui.graphics.Path().apply {
                moveTo(gate.x - 16f, gate.y - 14f); lineTo(gate.x + 16f, gate.y - 14f); lineTo(gate.x, gate.y + 8f); close()
            }
            drawPath(tri, BrassLight)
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
    }
}

@Suppress("unused")
private fun dist(a: Offset, b: Offset) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
