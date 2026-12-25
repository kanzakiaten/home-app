package com.kanzakiaten.revolver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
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

private const val RUN_SEC = 30f
private val GOLD_TIMES = listOf(6f, 15f, 24f)
// 5連続ごとに倍率が上がる（最大4倍）
private fun multi(combo: Int) = (1 + combo / 5).coerceAtMost(4)

// 30秒の射的場。上の的を撃ち、下のシリンダーを回して弾を込める
@Composable
fun PlayScreen(sound: GunSound, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    val wall: ImageBitmap = art(R.drawable.wallpaper)
    val cyl: ImageBitmap = cylinderArt()

    var time by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(Progress.state.value.best) }
    // 1回30秒。最初の1発で時計が動き出す
    var startAt by remember { mutableFloatStateOf(-1f) }
    var over by remember { mutableStateOf(false) }
    var overAt by remember { mutableFloatStateOf(0f) }
    var combo by remember { mutableIntStateOf(0) }
    var maxCombo by remember { mutableIntStateOf(0) }
    var newBest by remember { mutableStateOf(false) }
    var gained by remember { mutableIntStateOf(0) }
    // 的の動き。終盤ほど速くなる
    var sway by remember { mutableFloatStateOf(0f) }
    // ときどき横切る金の的
    var goldAt by remember { mutableFloatStateOf(-1f) }
    var goldDir by remember { mutableFloatStateOf(1f) }
    var goldHit by remember { mutableStateOf(false) }
    // 薬室ごとの装填状態（上の位置で撃つ・込める）
    // 0 = 空, 1 = 実包
    val loaded = remember { mutableStateListOf(*Array(10) { 1 }) }
    val liveImg: ImageBitmap = art(R.drawable.cartridge_live)
    fun restart() {
        score = 0; combo = 0; maxCombo = 0; startAt = -1f; over = false; newBest = false; goldAt = -1f
        for (i in 0 until 10) loaded[i] = 1
    }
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
            withFrameNanos {
                val t = (it - start) / 1_000_000_000f
                val dt = (t - time).coerceIn(0f, 0.1f)
                time = t
                val run = if (startAt >= 0f && !over) ((t - startAt) / RUN_SEC).coerceIn(0f, 1f) else 0f
                sway += dt * (1f + 0.9f * run)
                if (startAt >= 0f && !over) {
                    // 金の的は 6, 15, 24 秒に出る
                    val e = t - startAt
                    for (g in GOLD_TIMES) if (e >= g && e < g + 0.1f && (goldAt < 0f || t - goldAt > 3f)) {
                        goldAt = t; goldHit = false; goldDir = -goldDir
                        sound.play(GunSe.LOCK)
                    }
                    if (e >= RUN_SEC) {
                        over = true
                        overAt = t
                        newBest = score > Progress.state.value.best
                        gained = Progress.played(score, maxCombo)
                        best = Progress.state.value.best
                        sound.play(if (newBest) GunSe.SWAP else GunSe.LOCK)
                    }
                }
            }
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
            return Offset(w / 2f + w * 0.32f * sin(sway * l.speed + l.phase), h * l.y)
        }

        val goldR = w * 0.075f
        fun goldPos(t: Float): Offset? {
            if (goldAt < 0f || goldHit || over) return null
            val u = (t - goldAt) / 2.3f
            if (u !in 0f..1f) return null
            val x = -goldR + (w + goldR * 2f) * u
            return Offset(if (goldDir > 0f) x else w - x, h * 0.145f + goldR * 0.35f * sin(u * 14f))
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(w, h) {
                    // 指を離すのを待たず、触れた瞬間に撃つ
                    detectTapGestures(onPress = { p ->
                        if (p.y < rangeBottom && !over) {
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
                                if (startAt < 0f) startAt = time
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
                                val gp = goldPos(time)
                                if (gp != null && (p - gp).getDistance() <= goldR * 1.15f) {
                                    goldHit = true
                                    hit = true
                                    combo++
                                    lastPoints = 30 * multi(combo)
                                    score += lastPoints
                                    sound.play(GunSe.COCK, view)
                                }
                                if (!hit) for (i in LANES.indices) {
                                    if (time < downUntil[i]) continue
                                    val c = targetPos(i, time)
                                    val r = baseR * LANES[i].size
                                    val d = (p - c).getDistance() / r
                                    if (d <= 1f) {
                                        combo++
                                        val pts = multi(combo) * when {
                                            d < 0.22f -> 10
                                            d < 0.55f -> 5
                                            else -> 2
                                        }
                                        score += pts
                                        lastPoints = pts
                                        downUntil[i] = time + 1.1f
                                        hit = true
                                        break
                                    }
                                }
                                if (combo > maxCombo) maxCombo = combo
                                if (!hit) {
                                    combo = 0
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
            // 金の的
            goldPos(time)?.let { c ->
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xAAFFD75A), Color.Transparent), c, goldR * 1.9f),
                    radius = goldR * 1.9f, center = c,
                )
                drawCircle(Color(0xFFFFE9A0), goldR, c)
                drawCircle(Color(0xFFC98A12), goldR * 0.74f, c)
                drawCircle(Color(0xFFFFD75A), goldR * 0.46f, c)
                drawCircle(Color(0xFF7A4B06), goldR, c, style = Stroke(4f))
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
        // 残り時間（細い帯）と連続命中
        val left = if (startAt < 0f) 1f else (1f - (time - startAt) / RUN_SEC).coerceIn(0f, 1f)
        val hot = left < 0.17f
        Box(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 20.dp, end = 20.dp, top = 54.dp)
                .height(5.dp).clip(CircleShape).background(Color(0xFF2A2417))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(left).background(if (hot) Color(0xFFE0573E) else BrassLight))
        }
        if (combo >= 2 && !over) {
            Text(
                if (multi(combo) > 1) "$combo 連続  ×${multi(combo)}" else "$combo 連続",
                color = if (multi(combo) > 1) BrassLight else Ivory, fontSize = (15 + 3 * multi(combo)).sp, fontFamily = DisplayFont,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { (h * 0.655f).toDp() }),
            )
        }
        // 直後の連打で誤って押さないよう、少し待ってから結果を出す
        if (over && time - overAt > 0.45f) {
            Column(
                Modifier.fillMaxSize().background(Color(0xD907080A)).pointerInput(Unit) { detectTapGestures { } },
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (newBest) "新記録" else "結果", color = if (newBest) BrassLight else Brass, fontSize = 18.sp, fontFamily = DisplayFont, letterSpacing = 6.sp)
                Text("$score", color = Ivory, fontSize = 76.sp, fontFamily = DisplayFont)
                Text("BEST $best", color = Muted, fontSize = 15.sp, fontFamily = DisplayFont)
                Text(
                    "最大 $maxCombo 連続" + if (gained > 0) "　ランク +$gained" else "",
                    color = Brass, fontSize = 15.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    "もう一度", color = Color(0xFF14110B), fontSize = 19.sp, fontFamily = DisplayFont,
                    modifier = Modifier.padding(top = 34.dp).clip(CircleShape).background(BrassLight)
                        .clickable { sound.play(GunSe.SWAP, view); restart() }.padding(horizontal = 52.dp, vertical = 16.dp),
                )
                Text(
                    "ホーム", color = Muted, fontSize = 15.sp,
                    modifier = Modifier.padding(top = 10.dp).clip(CircleShape)
                        .clickable { sound.play(GunSe.TAP, view); onBack() }.padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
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
