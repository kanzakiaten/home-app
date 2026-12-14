package com.kanzakiaten.revolver

import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// シリンダー画像(1254px)上の座標
internal const val SRC_SIZE = 1254f
internal const val SRC_CX = 621f
internal const val SRC_CY = 619f
private const val ICON_SRC = 180f
internal val HOLES = listOf(
    Offset(622f, 272f), Offset(834f, 341f), Offset(963f, 522f), Offset(957f, 739f), Offset(820f, 907f),
    Offset(619f, 967f), Offset(418f, 905f), Offset(284f, 737f), Offset(278f, 521f), Offset(407f, 342f),
)

// 選択位置は左上(-135°)。薬室iの角度 = -90 + 36i + rot
// 選択位置: リボルバーは左上(-135°)、ホイールは真上(-90°)
private var selOffset = -45f
private fun selFloat(rot: Float) = (selOffset - rot) / 36f
private fun selIndex(rot: Float): Int {
    val r = selFloat(rot).roundToInt()
    return ((r % CHAMBERS) + CHAMBERS) % CHAMBERS
}
private fun rotFor(selUnwrapped: Int) = selOffset - 36f * selUnwrapped

private fun angleOf(v: Offset): Float = Math.toDegrees(atan2(v.y.toDouble(), v.x.toDouble())).toFloat()
private fun rotateVec(v: Offset, deg: Float): Offset {
    val r = Math.toRadians(deg.toDouble())
    val c = cos(r).toFloat()
    val s = sin(r).toFloat()
    return Offset(v.x * c - v.y * s, v.x * s + v.y * c)
}

private val NUMS = listOf(
    R.drawable.num_1, R.drawable.num_2, R.drawable.num_3, R.drawable.num_4, R.drawable.num_5,
    R.drawable.num_6, R.drawable.num_7, R.drawable.num_8, R.drawable.num_9, R.drawable.num_10,
)
private const val NUM_RADIUS = 484f
private const val NUM_HEIGHT = 64f

private val DIGITS = mapOf(
    '0' to R.drawable.digit_0, '1' to R.drawable.digit_1, '2' to R.drawable.digit_2,
    '3' to R.drawable.digit_3, '4' to R.drawable.digit_4, '5' to R.drawable.digit_5,
    '6' to R.drawable.digit_6, '7' to R.drawable.digit_7, '8' to R.drawable.digit_8,
    '9' to R.drawable.digit_9, ':' to R.drawable.digit_colon,
    '月' to R.drawable.glyph_getsu, '日' to R.drawable.glyph_nichi, '曜' to R.drawable.glyph_you,
    '火' to R.drawable.glyph_ka, '水' to R.drawable.glyph_sui, '木' to R.drawable.glyph_moku,
    '金' to R.drawable.glyph_kin, '土' to R.drawable.glyph_do,
)

// B案: 車のホイール
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWheel(c: Offset, rot: Float, w: Float) {
    val ro = w * 0.615f
    val ri = w * 0.446f
    drawCircle(Color(0xFF141517), ro, c)
    withTransform({ rotate(rot, c) }) {
        for (j in 0 until 72) {
            withTransform({ rotate(j * 5f, c) }) {
                drawRect(
                    if (j % 2 == 0) Color(0xFF2A2C31) else Color(0xFF0E0F11),
                    Offset(c.x - w * 0.013f, c.y - ro),
                    androidx.compose.ui.geometry.Size(w * 0.026f, w * 0.055f),
                )
            }
        }
    }
    drawCircle(Color(0xFF2E3035), ro - w * 0.058f, c, style = Stroke(w * 0.006f))
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF1C1E22), 0.78f to Color(0xFF34373C), 0.85f to Color(0xFFD9DDE2),
            0.92f to Color(0xFF8A9098), 1f to Color(0xFF2A2C30),
            center = c, radius = ri,
        ),
        ri, c,
    )
    withTransform({ rotate(rot, c) }) {
        for (j in 0 until 5) {
            withTransform({ rotate(36f + 72f * j, c) }) {
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF5E636A), Color(0xFFD2D6DB), Color(0xFF5E636A)),
                        startX = c.x - w * 0.032f, endX = c.x + w * 0.032f,
                    ),
                    Offset(c.x - w * 0.032f, c.y - ri * 0.9f),
                    androidx.compose.ui.geometry.Size(w * 0.064f, ri * 0.9f),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.032f),
                )
            }
        }
    }
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFE2E5E9), Color(0xFF6F757D)), center = c - Offset(w * 0.02f, w * 0.02f), radius = w * 0.11f),
        w * 0.09f, c,
    )
    drawCircle(Color(0xFFFF6B4A), w * 0.09f, c, style = Stroke(w * 0.009f))
    val top = c.y - ro - w * 0.012f
    val tri = androidx.compose.ui.graphics.Path().apply {
        moveTo(c.x - w * 0.032f, top - w * 0.048f); lineTo(c.x + w * 0.032f, top - w * 0.048f); lineTo(c.x, top); close()
    }
    drawPath(tri, Color(0xFFFF6B4A))
}

data class FlyingIcon(val icon: ImageBitmap, val x0: Float, val y0: Float, val vx: Float, val vy: Float, val spin: Float, val t0: Float)

data class ChamberItem(val label: String, val icon: ImageBitmap, val badge: Int)

@Composable
fun HomeScreen(
    items: List<ChamberItem?>,
    sound: GunSound,
    onFire: (Int, android.graphics.Rect?) -> Unit,
    onOpenAll: () -> Unit,
    onOpenLoadout: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onEditSlot: (Int) -> Unit = {},
    onSelChanged: (Int) -> Unit = {},
    onSwipeDown: () -> Unit = {},
    onClock: () -> Unit = {},
    onDate: () -> Unit = {},
    badges: Map<String, Int> = emptyMap(),
    onDoubleTapEmpty: () -> Unit = {},
    onSwipeRight: () -> Unit = {},
    onSwipeLeft: () -> Unit = {},
    level: Int = 1,
    title: String = "",
    hint: String = "",
    initialSel: Int = 0,
    spinToken: Int = 0,
    consumedToken: Int = 0,
    onSpinConsumed: (Int) -> Unit = {},
    onBackLevel: () -> Unit = {},
    shakeEnabled: Boolean = true,
    wheel: Boolean = false,
) {
    selOffset = if (wheel) 0f else -45f
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rot = remember(wheel) { Animatable(rotFor(initialSel)) }
    val chamberPosHolder = remember { arrayOfNulls<(Int) -> Offset>(1) }
    val cyl: ImageBitmap = ImageBitmap.imageResource(R.drawable.cylinder)
    val numbers: List<ImageBitmap> = NUMS.map { ImageBitmap.imageResource(it) }
    val itemsState = rememberUpdatedState(items)
    val levelState = rememberUpdatedState(level)
    val fireState = rememberUpdatedState(onFire)
    var fired by remember { mutableStateOf(false) }
    // 発射演出: 薬室からアイコンが画面いっぱいに飛び出す
    val burst = remember { Animatable(0f) }
    var burstAt by remember { mutableStateOf<Offset?>(null) }
    var burstIcon by remember { mutableStateOf<ImageBitmap?>(null) }

    val sel = selIndex(rot.value)
    val selItem = items.getOrNull(sel)
    // 振って遊ぶ: 空のシリンダー(アイコンが抜けた状態)と装填
    val shown = remember { mutableStateListOf(*Array(CHAMBERS) { true }) }
    val flying = remember { mutableStateListOf<FlyingIcon>() }
    val swing = remember { Animatable(0f) }
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(flying.size) {
        if (flying.isNotEmpty()) {
            val start = withFrameNanos { it }
            val base = clock
            while (flying.isNotEmpty()) {
                withFrameNanos { clock = base + (it - start) / 1_000_000_000f }
                flying.removeAll { clock - it.t0 > 2.2f }
            }
        }
    }
    fun passChamber(idx: Int, quiet: Boolean) {
        if (idx in 0 until CHAMBERS && !shown[idx] && itemsState.value.getOrNull(idx) != null) {
            shown[idx] = true
            if (!quiet) sound.play(GunSe.LOAD, view)
        } else if (!quiet) {
            sound.play(GunSe.TICK, view)
        }
    }
    val selChanged = rememberUpdatedState(onSelChanged)
    val editSlot = rememberUpdatedState(onEditSlot)
    val openAll = rememberUpdatedState(onOpenAll)
    val openSettings = rememberUpdatedState(onOpenSettings)
    val doubleTapEmpty = rememberUpdatedState(onDoubleTapEmpty)
    val swipeRight = rememberUpdatedState(onSwipeRight)
    val swipeLeft = rememberUpdatedState(onSwipeLeft)
    val badgePaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(20, 17, 11)
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }
    val swipeDown = rememberUpdatedState(onSwipeDown)
    LaunchedEffect(sel) { fired = false; selChanged.value(sel) }
    LaunchedEffect(spinToken) {
        if (spinToken != consumedToken) {
            onSpinConsumed(spinToken)
            sound.play(GunSe.SWAP, view)
            for (i in 0 until CHAMBERS) shown[i] = true
            val target = rotFor(initialSel)
            rot.snapTo(target + 252f)
            rot.animateTo(target, tween(650, easing = FastOutSlowInEasing))
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    var pivotForFx by remember { mutableStateOf(Offset.Zero) }
    var kForFx by remember { mutableFloatStateOf(1f) }
    val rotForFx = rememberUpdatedState(rot.value)
    DisposableEffect(shakeEnabled, lifecycle) {
        val sm = ctx.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var last = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val x = e.values[0]
                val now = SystemClock.uptimeMillis()
                if (kotlin.math.abs(x) < 14f || now - last < 900L) return
                last = now
                if (x < 0f) {
                    // 左に振る: シリンダーを振り出して中身を全部排出
                    if ((0 until CHAMBERS).none { shown[it] && itemsState.value.getOrNull(it) != null }) return
                    val rnd = java.util.Random()
                    var n = 0
                    for (i in 0 until CHAMBERS) {
                        val it0 = itemsState.value.getOrNull(i)
                        if (shown[i] && it0 != null) {
                            shown[i] = false
                            val pos = chamberPosHolder[0]?.invoke(i) ?: pivotForFx
                            flying.add(
                                FlyingIcon(
                                    it0.icon, pos.x, pos.y,
                                    vx = -(300f + rnd.nextFloat() * 700f), vy = -(900f + rnd.nextFloat() * 900f),
                                    spin = (rnd.nextFloat() - 0.5f) * 1400f, t0 = clock + n * 0.04f,
                                )
                            )
                            n++
                        }
                    }
                    sound.play(GunSe.SWAP, view)
                    view.postDelayed({ sound.play(GunSe.EJECT) }, 120L)
                    view.postDelayed({ sound.play(GunSe.EJECT) }, 260L)
                    scope.launch {
                        swing.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
                        swing.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f))
                    }
                } else {
                    // 右に振る: 全弾装填してシリンダーを閉じる
                    var any = false
                    for (i in 0 until CHAMBERS) if (!shown[i]) { shown[i] = true; any = true }
                    scope.launch {
                        swing.animateTo(0.6f, tween(90))
                        swing.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 700f))
                        sound.play(GunSe.LOCK, view)
                    }
                    sound.play(if (any) GunSe.LOAD else GunSe.COCK, view)
                }
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            when (ev) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME ->
                    if (shakeEnabled && sensor != null) sm?.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME)
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> sm?.unregisterListener(listener)
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        if (shakeEnabled && sensor != null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            sm?.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            lifecycle.removeObserver(observer)
            sm?.unregisterListener(listener)
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Image(
            painter = painterResource(R.drawable.wallpaper),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val pivot = if (wheel) Offset(wPx / 2f, hPx - 4f) else Offset(wPx, hPx)
            val k = (wPx * 602f / 390f) / SRC_SIZE
            val outerR = if (wheel) wPx * 0.615f else 600f * k
            val iconPxG = if (wheel) wPx * 0.15f else ICON_SRC * k
            fun chamberLocal(i: Int): Offset = if (wheel) {
                val a = Math.toRadians(-90.0 + 36.0 * i)
                Offset((wPx * 0.53f * cos(a)).toFloat(), (wPx * 0.53f * sin(a)).toFloat())
            } else {
                (HOLES[i] - Offset(SRC_CX, SRC_CY)) * k
            }
            chamberPosHolder[0] = { i -> pivot + rotateVec(chamberLocal(i), rot.value) }
            pivotForFx = pivot
            kForFx = k
            val panelTop = maxHeight * (if (wheel) 0.33f else 0.44f)

            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(wPx, hPx, wheel) {
                        fun hitAt(pos: Offset): Int {
                            val v = pos - pivot
                            if (v.getDistance() > outerR) return -1
                            return (0 until CHAMBERS).indexOfFirst {
                                (pivot + rotateVec(chamberLocal(it), rot.value) - pos).getDistance() < iconPxG * 0.62f
                            }
                        }
                        var lastEmptyTap = 0L
                        detectTapGestures(onLongPress = { pos ->
                            val hit = hitAt(pos)
                            if (hit >= 0) {
                                sound.play(GunSe.TAP, view)
                                editSlot.value(hit)
                            } else if ((pos - pivot).getDistance() > outerR) {
                                sound.play(GunSe.COCK, view)
                                openSettings.value()
                            }
                        }, onTap = { pos ->
                            val v = pos - pivot
                            if (v.getDistance() > outerR) {
                                val now = android.os.SystemClock.uptimeMillis()
                                if (now - lastEmptyTap < 350L) {
                                    lastEmptyTap = 0L
                                    doubleTapEmpty.value()
                                } else {
                                    lastEmptyTap = now
                                }
                            }
                            if (v.getDistance() <= outerR) {
                                val hit = hitAt(pos)
                                if (hit >= 0) {
                                    val cur = selIndex(rot.value)
                                    if (hit == cur) {
                                        val item = itemsState.value.getOrNull(hit)?.takeIf { shown[hit] }
                                        if (item != null) {
                                            fired = true
                                            val lvl = levelState.value
                                            val c = pivot + rotateVec(chamberLocal(hit), rot.value)
                                            val half = iconPxG / 2f
                                            val rect = android.graphics.Rect(
                                                (c.x - half).roundToInt(), (c.y - half).roundToInt(),
                                                (c.x + half).roundToInt(), (c.y + half).roundToInt(),
                                            )
                                            if (lvl == 1) {
                                                sound.play(GunSe.SHOT, view)
                                                burstAt = c
                                                burstIcon = item.icon
                                                scope.launch {
                                                    burst.snapTo(0f)
                                                    burst.animateTo(1f, tween(220, easing = FastOutLinearInEasing))
                                                    fireState.value(hit, rect)
                                                    delay(700)
                                                    burstAt = null
                                                    burst.snapTo(0f)
                                                }
                                            } else {
                                                fireState.value(hit, rect)
                                            }
                                        } else {
                                            sound.play(GunSe.DRY, view)
                                        }
                                    } else {
                                        val curU = selFloat(rot.value).roundToInt()
                                        var d = ((hit - cur) % CHAMBERS + CHAMBERS) % CHAMBERS
                                        if (d > CHAMBERS / 2) d -= CHAMBERS
                                        scope.launch {
                                            rot.animateTo(rotFor(curU + d), tween(380, easing = FastOutSlowInEasing))
                                            sound.play(GunSe.COCK, view)
                                        }
                                    }
                                }
                            }
                        })
                    }
                    .pointerInput(wPx, hPx, wheel) {
                        var active = false
                        var lastAngle = 0f
                        var lastIdx = 0
                        // 角速度を求めるための直近サンプル (時刻ms, 累積角度)
                        val samples = ArrayDeque<Pair<Long, Float>>()
                        var total = 0f
                        var swipe = false
                        var swipeDy = 0f
                        var swipeDx = 0f
                        val swipeMin = 72.dp.toPx()
                        detectDragGestures(
                            onDragStart = { p ->
                                active = (p - pivot).getDistance() < outerR
                                swipe = !active
                                swipeDy = 0f
                                swipeDx = 0f
                                lastAngle = angleOf(p - pivot)
                                lastIdx = selIndex(rot.value)
                                samples.clear()
                                total = 0f
                                if (active) scope.launch { rot.stop() }
                            },
                            onDragEnd = {
                                if (swipe) {
                                    swipe = false
                                    if (kotlin.math.abs(swipeDx) > kotlin.math.abs(swipeDy)) {
                                        if (swipeDx > swipeMin) { sound.play(GunSe.TAP, view); swipeRight.value() }
                                        else if (swipeDx < -swipeMin) { sound.play(GunSe.COCK, view); swipeLeft.value() }
                                    } else if (swipeDy > swipeMin) swipeDown.value()
                                    else if (swipeDy < -swipeMin) { sound.play(GunSe.SWAP, view); openAll.value() }
                                }
                                if (active) {
                                    active = false
                                    val v = angularVelocity(samples)
                                    scope.launch { spinOrSettle(rot, v, sound, view, onPass = { idx, quiet -> passChamber(idx, quiet) }) }
                                }
                            },
                            onDragCancel = {
                                if (active) {
                                    active = false
                                    scope.launch { rot.animateTo(rotFor(selFloat(rot.value).roundToInt())) }
                                }
                            },
                            onDrag = { change, amount ->
                                if (swipe) { swipeDy += amount.y; swipeDx += amount.x }
                                if (active) {
                                    change.consume()
                                    val a = angleOf(change.position - pivot)
                                    var d = a - lastAngle
                                    if (d > 180f) d -= 360f
                                    if (d < -180f) d += 360f
                                    lastAngle = a
                                    total += d
                                    samples.addLast(change.uptimeMillis to total)
                                    while (samples.size > 2 && change.uptimeMillis - samples.first().first > 100L) samples.removeFirst()
                                    val nv = rot.value + d
                                    scope.launch { rot.snapTo(nv) }
                                    val idx = selIndex(nv)
                                    if (idx != lastIdx) {
                                        lastIdx = idx
                                        passChamber(idx, false)
                                    }
                                }
                            },
                        )
                    }
            ) {
                val r = rot.value
                val dst = (SRC_SIZE * k).roundToInt()
                val sw = swing.value
                val swingOff = Offset(sw * size.width * 0.10f, sw * size.width * 0.07f)
                if (wheel) {
                    drawWheel(pivot + swingOff, r, size.width)
                } else {
                withTransform({ translate(swingOff.x, swingOff.y); rotate(r, pivot) }) {
                    drawImage(
                        image = cyl,
                        dstOffset = IntOffset((pivot.x - SRC_CX * k).roundToInt(), (pivot.y - SRC_CY * k).roundToInt()),
                        dstSize = IntSize(dst, dst),
                        filterQuality = FilterQuality.High,
                    )
                }
                // 薬室番号（回転しても常に正立）
                numbers.forEachIndexed { i, img ->
                    val a = Math.toRadians((-90.0 + 36.0 * i))
                    val local = Offset((NUM_RADIUS * cos(a)).toFloat(), (NUM_RADIUS * sin(a)).toFloat()) * k
                    val p = pivot + rotateVec(local, r)
                    val hgt = NUM_HEIGHT * k
                    val wid = hgt * img.width / img.height
                    drawImage(
                        image = img,
                        dstOffset = IntOffset((p.x - wid / 2f).roundToInt(), (p.y - hgt / 2f).roundToInt()),
                        dstSize = IntSize(wid.roundToInt(), hgt.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                }
                }
                val iconPx = iconPxG
                val iconSize = IntSize(iconPx.roundToInt(), iconPx.roundToInt())
                val curSel = selIndex(r)
                for (i in 0 until CHAMBERS) {
                    val p = pivot + swingOff + rotateVec(chamberLocal(i), r)
                    if (i == curSel) {
                        drawCircle(if (wheel) Color(0x66FF6B4A) else Color(0x55E2BE7A), radius = iconPx / 2f + 18f, center = p)
                        drawCircle(BrassLight, radius = iconPx / 2f + 2f, center = p, style = Stroke(width = 5f))
                    }
                    val item = items.getOrNull(i)?.takeIf { shown[i] }
                    if (item != null) {
                        drawImage(
                            image = item.icon,
                            dstOffset = IntOffset((p.x - iconPx / 2f).roundToInt(), (p.y - iconPx / 2f).roundToInt()),
                            dstSize = iconSize,
                            alpha = if (i == curSel) 1f else 0.85f,
                            filterQuality = FilterQuality.High,
                        )
                        val count = item.badge
                        if (count > 0) {
                            val br = iconPx * 0.17f
                            val bc = p + Offset(iconPx * 0.36f, -iconPx * 0.36f)
                            drawCircle(Color(0x99000000), radius = br + 6f, center = bc + Offset(0f, 3f))
                            drawCircle(BrassLight, radius = br, center = bc)
                            drawCircle(Color(0xFF6B4A1C), radius = br, center = bc, style = Stroke(width = 3f))
                            badgePaint.textSize = br * 1.15f
                            drawContext.canvas.nativeCanvas.drawText(
                                if (count > 99) "99" else count.toString(),
                                bc.x, bc.y + br * 0.4f, badgePaint,
                            )
                        }
                    }
                }
                flying.forEach { f ->
                    val t = clock - f.t0
                    if (t >= 0f) {
                        val x = f.x0 + f.vx * t
                        val y = f.y0 + f.vy * t + 0.5f * 4200f * t * t
                        val sz = iconPx * (0.9f - 0.15f * t).coerceAtLeast(0.4f)
                        withTransform({ rotate(f.spin * t, Offset(x, y)) }) {
                            drawImage(
                                image = f.icon,
                                dstOffset = IntOffset((x - sz / 2f).roundToInt(), (y - sz / 2f).roundToInt()),
                                dstSize = IntSize(sz.roundToInt(), sz.roundToInt()),
                                filterQuality = FilterQuality.Medium,
                            )
                        }
                    }
                }
                val bAt = burstAt
                val bIcon = burstIcon
                if (bAt != null && bIcon != null) {
                    val t = burst.value
                    drawRect(Color.Black.copy(alpha = 0.85f * t))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFE6A8).copy(alpha = 0.9f * (1f - t)), Color.Transparent),
                            center = bAt,
                            radius = iconPx * (1.2f + 2.5f * t),
                        ),
                        radius = iconPx * (1.2f + 2.5f * t),
                        center = bAt,
                    )
                    val screenC = Offset(size.width / 2f, size.height / 2f)
                    val cc = lerp(bAt, screenC, t)
                    val s2 = iconPx * (1f + 3.2f * t)
                    drawImage(
                        image = bIcon,
                        dstOffset = IntOffset((cc.x - s2 / 2f).roundToInt(), (cc.y - s2 / 2f).roundToInt()),
                        dstSize = IntSize(s2.roundToInt(), s2.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                }
            }

            // 装填中パネル
            Column(
                Modifier
                    .offset(x = 20.dp, y = panelTop)
                    .width(196.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xC80A0C0F))
                    .border(1.dp, Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Brass, fontSize = 12.sp, fontFamily = DisplayFont, letterSpacing = 1.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (level == 1) {
                        Text(
                            "戻る", color = Ivory, fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .clickable { onBackLevel() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = selItem?.label ?: "空",
                    color = Ivory,
                    fontSize = 24.sp,
                    fontFamily = DisplayFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        // 時計
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 20.dp, top = 28.dp)
        ) {
            Clock(onClock, onDate)
        }

        // 左下ボタン
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(
                    start = 16.dp,
                    bottom = if (wheel) (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.64f).dp else 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MetalButton(R.drawable.btn_apps, R.drawable.cap_apps, "アプリ一覧") { sound.play(GunSe.SWAP, view); onOpenAll() }
            MetalButton(R.drawable.btn_load, R.drawable.cap_load, "装填設定") { sound.play(GunSe.TAP, view); onOpenLoadout() }
        }
    }
}

// 直近100msの指の動きから角速度(度/秒)を出す
private fun angularVelocity(samples: ArrayDeque<Pair<Long, Float>>): Float {
    if (samples.size < 2) return 0f
    val (t0, a0) = samples.first()
    val (t1, a1) = samples.last()
    val dt = (t1 - t0).coerceAtLeast(1L) / 1000f
    return ((a1 - a0) / dt).coerceIn(-4000f, 4000f)
}

// 速く弾いたら慣性でぐるぐる回し、止まりかけたら一番近い薬室に吸い付かせる
private suspend fun spinOrSettle(
    rot: Animatable<Float, AnimationVector1D>, velocity: Float, sound: GunSound, view: View,
    onPass: (Int, Boolean) -> Unit = { _, quiet -> if (!quiet) sound.play(GunSe.TICK, view) },
) {
    if (abs(velocity) > 350f) {
        var lastIdx = selIndex(rot.value)
        var lastTick = 0L
        val decay = exponentialDecay<Float>(frictionMultiplier = 0.45f)
        val result = rot.animateDecay(velocity, decay) {
            val idx = selIndex(value)
            if (idx != lastIdx) {
                lastIdx = idx
                val now = SystemClock.uptimeMillis()
                val quiet = now - lastTick <= 28L
                if (!quiet) lastTick = now
                onPass(idx, quiet)
            }
        }
        if (result.endReason != AnimationEndReason.Finished) return
    }
    rot.animateTo(
        rotFor(selFloat(rot.value).roundToInt()),
        spring(dampingRatio = 0.55f, stiffness = 500f),
    )
    sound.play(GunSe.LOCK, view)
}

@Composable
private fun MetalButton(icon: Int, caption: Int, desc: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(icon), desc, Modifier.size(56.dp))
        FontImage(caption, 15)
    }
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color(0xE6151920))
            .border(1.dp, Brass.copy(alpha = 0.6f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ivory, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FontImage(res: Int, heightDp: Int) {
    val painter = painterResource(res)
    val ratio = painter.intrinsicSize.width / painter.intrinsicSize.height
    Image(painter, null, Modifier.height(heightDp.dp).aspectRatio(ratio))
}

@Composable
private fun Clock(onClock: () -> Unit, onDate: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val date = now.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.JAPAN))
    Row(
        horizontalArrangement = Arrangement.spacedBy((-14).dp),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClock),
    ) {
        time.forEach { ch -> DIGITS[ch]?.let { FontImage(it, 76) } }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy((-5).dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onDate)
            .padding(end = 8.dp),
    ) {
        date.forEach { ch ->
            val res = DIGITS[ch]
            if (res != null) FontImage(res, 30) else Spacer(Modifier.width(10.dp))
        }
    }
}
