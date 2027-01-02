package com.kanzakiaten.revolver

import android.os.SystemClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.collectAsState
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
// 選択位置は左上(-135°)
private const val selOffset = -45f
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

data class FlyingIcon(val icon: ImageBitmap, val x0: Float, val y0: Float, val vx: Float, val vy: Float, val spin: Float, val t0: Float)

data class Spark(val x0: Float, val y0: Float, val vx: Float, val vy: Float, val t0: Float)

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
    initialSel: () -> Int = { 0 },
    spinToken: Int = 0,
    consumedToken: Int = 0,
    onSpinConsumed: (Int) -> Unit = {},
    onBackLevel: () -> Unit = {},
    shakeEnabled: Boolean = true,
    gunEnabled: Boolean = true,
    autoGun: Boolean = false,
    assignedParts: Set<String> = emptySet(),
    onPartTap: (String) -> Unit = {},
    onPartLong: (String) -> Unit = {},
    widgetLayer: @Composable () -> Unit = {},
    oneTap: Boolean = false,
    often: List<AppEntry> = emptyList(),
    onOften: (AppEntry) -> Unit = {},
    onOftenLong: (AppEntry) -> Unit = {},
    rewards: Boolean = true,
    nextUp: NextUp = NextUp(),
    onCycle: (Int) -> Unit = {},
    mediaIcon: (String) -> ImageBitmap? = { null },
    onOpenMedia: (String) -> Unit = {},
    gold: Int = -1,
    onGold: () -> Unit = {},
    onBigSpin: () -> Unit = {},
    onLocker: () -> Unit = {},
) {
    val partTap = rememberUpdatedState(onPartTap)
    val partLong = rememberUpdatedState(onPartLong)
    val partFlash = remember { Animatable(0f) }
    var flashPart by remember { mutableStateOf<Part?>(null) }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rot = remember { Animatable(rotFor(initialSel())) }
    val chamberPosHolder = remember { arrayOfNulls<(Int) -> Offset>(1) }
    val cyl: ImageBitmap = cylinderArt()
    val stats by Progress.state.collectAsState()
    // 金色系の仕上げでは番号を濃い刻印色にする
    val numTint = if (FINISHES[stats.finish].darkNumbers) androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF2B1804)) else null
    val numbers: List<ImageBitmap> = NUMS.map { art(it) }
    val itemsState = rememberUpdatedState(items)
    val levelState = rememberUpdatedState(level)
    val oneTapState = rememberUpdatedState(oneTap)
    val fireState = rememberUpdatedState(onFire)
    var fired by remember { mutableStateOf(false) }
    // 発射演出: 薬室からアイコンが画面いっぱいに飛び出す
    val burst = remember { Animatable(0f) }
    var burstAt by remember { mutableStateOf<Offset?>(null) }
    var burstIcon by remember { mutableStateOf<ImageBitmap?>(null) }

    // 回転中に毎コマ画面全体を作り直さないよう、選択が変わったときだけ反応させる
    val sel by remember { androidx.compose.runtime.derivedStateOf { selIndex(rot.value) } }
    val selItem = items.getOrNull(sel)
    // 振って遊ぶ: 空のシリンダー(アイコンが抜けた状態)と装填
    val shown = remember { mutableStateListOf(*Array(CHAMBERS) { true }) }
    val flying = remember { mutableStateListOf<FlyingIcon>() }
    val swing = remember { Animatable(0f) }
    var cylOpen by remember { mutableStateOf(false) }
    val openCylinderRef = remember { arrayOfNulls<() -> Unit>(1) }
    val closeCylinderRef = remember { arrayOfNulls<() -> Unit>(1) }
    var clock by remember { mutableFloatStateOf(0f) }
    // 勢いよく回したときに縁から散る火花
    val sparks = remember { mutableStateListOf<Spark>() }
    val moving by remember { androidx.compose.runtime.derivedStateOf { flying.isNotEmpty() || sparks.isNotEmpty() } }
    LaunchedEffect(moving) {
        if (moving) {
            val start = withFrameNanos { it }
            val base = clock
            while (flying.isNotEmpty() || sparks.isNotEmpty()) {
                withFrameNanos { clock = base + (it - start) / 1_000_000_000f }
                flying.removeAll { clock - it.t0 > 2.2f }
                sparks.removeAll { clock - it.t0 > 0.55f }
            }
        }
    }
    fun passChamber(idx: Int, quiet: Boolean) {
        if (idx in 0 until CHAMBERS && !shown[idx] && itemsState.value.getOrNull(idx) != null) {
            shown[idx] = true
            if (!quiet) sound.play(GunSe.LOAD, view)
            val full = (0 until CHAMBERS).all { shown[it] || itemsState.value.getOrNull(it) == null }
            if (full) view.postDelayed({ closeCylinderRef[0]?.invoke() }, 280L)
        } else if (!quiet) {
            sound.play(GunSe.TICK, view)
        }
    }
    // 金弾: 選択位置まで回してくると手に入る。隠れている薬室はときどき光る
    val glint = remember { Animatable(0f) }
    val goldNow = rememberUpdatedState(onGold)
    val bigSpin = rememberUpdatedState(onBigSpin)
    val goldFlash = remember { Animatable(0f) }
    LaunchedEffect(gold, level) {
        glint.snapTo(0f)
        while (gold >= 0) {
            delay(700)
            glint.animateTo(1f, tween(260))
            glint.animateTo(0f, tween(620))
            delay(1100)
        }
    }
    LaunchedEffect(sel, gold, level) {
        if (level == 1 && gold >= 0 && sel == gold) {
            delay(320)
            sound.play(GunSe.LOCK, view)
            goldNow.value()
            scope.launch { goldFlash.snapTo(1f); goldFlash.animateTo(0f, tween(700)) }
        }
    }
    val selChanged = rememberUpdatedState(onSelChanged)
    val editSlot = rememberUpdatedState(onEditSlot)
    val openAll = rememberUpdatedState(onOpenAll)
    val openSettings = rememberUpdatedState(onOpenSettings)
    val doubleTapEmpty = rememberUpdatedState(onDoubleTapEmpty)
    val swipeRight = rememberUpdatedState(onSwipeRight)
    val backLevel = rememberUpdatedState(onBackLevel)
    val cycle = rememberUpdatedState(onCycle)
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
    // シリンダーが入れ替わった直後の連打で、中のアプリを誤って撃たないようにする
    val tapGuard = remember { longArrayOf(0L) }
    LaunchedEffect(spinToken) {
        if (spinToken != consumedToken) {
            tapGuard[0] = SystemClock.uptimeMillis() + 350L
            onSpinConsumed(spinToken)
            sound.play(GunSe.SWAP, view)
            for (i in 0 until CHAMBERS) shown[i] = true
            cylOpen = false
            swing.snapTo(0f)
            val target = rotFor(initialSel())
            rot.snapTo(target + 216f)
            rot.animateTo(target, tween(480, easing = FastOutSlowInEasing))
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    var pivotForFx by remember { mutableStateOf(Offset.Zero) }
    // シリンダーを右へスライドさせて開く / 閉じる
    fun openCylinder() {
        if (cylOpen) return
        cylOpen = true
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
        view.postDelayed({ sound.play(GunSe.EJECT) }, 140L)
        view.postDelayed({ sound.play(GunSe.EJECT) }, 280L)
        scope.launch { swing.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 380f)) }
    }
    fun closeCylinder() {
        var any = false
        for (i in 0 until CHAMBERS) if (!shown[i]) { shown[i] = true; any = true }
        val wasOpen = cylOpen
        cylOpen = false
        if (any && !wasOpen) sound.play(GunSe.LOAD, view)
        scope.launch {
            swing.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 700f))
            sound.play(GunSe.LOCK, view)
        }
    }
    openCylinderRef[0] = ::openCylinder
    closeCylinderRef[0] = ::closeCylinder
    var kForFx by remember { mutableFloatStateOf(1f) }
    // 構えて撃つ: 銃口を跳ね上げる動き(ジャイロ)で撃つ。シリンダーが閉じていて弾があるときだけ
    val gunFlash = remember { Animatable(0f) }
    val recoil = remember { Animatable(0f) }
    val gun = remember { GunState() }
    var cocked by remember { mutableStateOf(false) }
    var aiming by remember { mutableStateOf(false) }
    fun gunCock() {
        if (gun.isOpen || gun.slide.value > 0.05f || cocked) return
        cocked = true
        sound.play(GunSe.COCK, view)
    }
    fun gunFire() {
        if (gun.isOpen || gun.slide.value > 0.05f) return
        cocked = false
        val t = gun.top
        if (gun.loaded[t]) {
            gun.loaded[t] = false
            sound.play(GunSe.SHOT, view)
            scope.launch { gunFlash.snapTo(1f); gunFlash.animateTo(0f, tween(160)) }
            scope.launch {
                recoil.animateTo(1f, tween(45))
                recoil.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 520f))
            }
        } else {
            sound.play(GunSe.DRY, view)
        }
        // 次の薬室へ
        gun.top = (t + 1) % CHAMBERS
        scope.launch { gun.rot.snapTo(gun.rot.value - 36f); gun.lastStep = (-gun.rot.value / 36f).roundToInt() }
    }
    fun gunOpen() {
        if (gun.isOpen) return
        sound.play(GunSe.SWAP, view)
        val spent = (0 until CHAMBERS).count { !gun.loaded[it] }
        if (spent > 0) {
            view.postDelayed({ sound.play(GunSe.EJECT) }, 160L)
            if (spent > 3) view.postDelayed({ sound.play(GunSe.EJECT) }, 300L)
        }
        gun.lastStep = (-gun.rot.value / 36f).roundToInt()
        scope.launch { gun.slide.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f)) }
    }
    fun gunClose() {
        if (!gun.isOpen) return
        gun.top = gun.topFromRot()
        scope.launch {
            gun.slide.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            sound.play(GunSe.LOCK, view)
        }
    }
    val gunFireRef = remember { arrayOfNulls<() -> Unit>(1) }
    gunFireRef[0] = ::gunFire
    GunControl.onFire = { if (!gun.isOpen) gunFire() }
    GunControl.onCock = { if (!gun.isOpen) gunCock() }
    // マシンガン: 音量下を押している間、シリンダーを回しながら撃ち続ける
    var autoFire by remember { mutableStateOf(false) }
    androidx.compose.runtime.SideEffect { GunControl.auto = autoGun }
    GunControl.onAuto = { down -> autoFire = down && !gun.isOpen && gun.slide.value < 0.05f }
    LaunchedEffect(autoFire) {
        if (!autoFire) return@LaunchedEffect
        // 回転の途中で押されても、薬室の位置がずれないようにそろえる
        val from = ((rot.value + 45f) / 36f).roundToInt() * 36f - 45f
        var n = 0
        try {
            while (autoFire && GunControl.active) {
                n++
                sound.burst(GunSe.AUTO)
                scope.launch { gunFlash.snapTo(0.55f + 0.35f * Math.random().toFloat()); gunFlash.animateTo(0f, tween(60)) }
                scope.launch { recoil.snapTo(0.25f + 0.3f * Math.random().toFloat()); recoil.animateTo(0f, tween(64)) }
                rot.animateTo(from - 36f * n, tween(70, easing = androidx.compose.animation.core.LinearEasing))
            }
        } finally {
            autoFire = false
            // 惰性でひと回りして、元の位置で止まる
            if (n > 0) scope.launch {
                sound.play(GunSe.EJECT)
                val turns = (n + 9) / 10 + 1
                rot.animateTo(from - 360f * turns, tween(700, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                sound.play(GunSe.LOCK)
            }
        }
    }
    val gunOpenRef = remember { arrayOfNulls<() -> Unit>(1) }
    val gunCloseRef = remember { arrayOfNulls<() -> Unit>(1) }
    gunOpenRef[0] = ::gunOpen
    gunCloseRef[0] = ::gunClose
    DisposableEffect(shakeEnabled, gunEnabled, lifecycle) {
        val sm = ctx.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        val gyro = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY)
        var last = 0L
        var lastShot = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val now = SystemClock.uptimeMillis()
                if (e.sensor.type == android.hardware.Sensor.TYPE_GRAVITY) {
                    // スマホを横に倒して持つ = 銃の構え
                    val sideways = gunEnabled && kotlin.math.abs(e.values[0]) > 6.5f
                    if (sideways != aiming) {
                        aiming = sideways
                        GunControl.active = sideways
                        if (sideways) sound.play(GunSe.TICK, view)
                    }
                    return
                }
                if (!shakeEnabled) return
                val x = e.values[0]
                val ax = kotlin.math.abs(x)
                if (ax < 11f || now - last < 800L || now - lastShot < 700L) return
                // 振ると弾倉が出てくる / 強く振ると右へ消えて撃てるようになる
                if (!gun.isOpen) {
                    last = now
                    gunOpenRef[0]?.invoke()
                } else if (ax > 16f) {
                    last = now
                    gunCloseRef[0]?.invoke()
                }
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        fun register() {
            if (shakeEnabled && sensor != null) sm?.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME)
            if (gunEnabled && gyro != null) sm?.registerListener(listener, gyro, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            when (ev) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> register()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { sm?.unregisterListener(listener); GunControl.active = false; aiming = false }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) register()
        onDispose {
            lifecycle.removeObserver(observer)
            sm?.unregisterListener(listener)
            GunControl.active = false
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Image(
            bitmap = art(R.drawable.wallpaper),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val pivot = Offset(wPx, hPx)
            val k = (wPx * 602f / 390f) / SRC_SIZE
            val outerR = 600f * k
            val iconPxG = ICON_SRC * k
            fun chamberLocal(i: Int): Offset = (HOLES[i] - Offset(SRC_CX, SRC_CY)) * k
            // 背景(ContentScale.Crop + TopCenter)と同じ変換でパーツの位置を出す
            val ws = kotlin.math.max(wPx / WALL_W, hPx / WALL_H)
            val wox = (wPx - WALL_W * ws) / 2f
            fun partRect(pt: Part) = androidx.compose.ui.geometry.Rect(
                pt.rect.left * ws + wox, pt.rect.top * ws, pt.rect.right * ws + wox, pt.rect.bottom * ws,
            )
            fun partAt(pos: Offset): Part? = PARTS.firstOrNull { partRect(it).contains(pos) }
            chamberPosHolder[0] = { i -> pivot + rotateVec(chamberLocal(i), rot.value) }
            pivotForFx = pivot
            kForFx = k
            val panelTop = maxHeight * 0.44f

            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(wPx, hPx) {
                        fun hitAt(pos: Offset): Int {
                            val v = pos - pivot
                            if (v.getDistance() > outerR) return -1
                            return (0 until CHAMBERS).indexOfFirst {
                                (pivot + rotateVec(chamberLocal(it), rot.value) - pos).getDistance() < iconPxG * 0.62f
                            }
                        }
                        fun fireAt(hit: Int) {
                            val item = itemsState.value.getOrNull(hit)?.takeIf { shown[hit] && !cylOpen }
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
                                    scope.launch {
                                        recoil.animateTo(1f, tween(45))
                                        recoil.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 520f))
                                    }
                                    burstAt = c
                                    burstIcon = item.icon
                                    scope.launch {
                                        burst.snapTo(0f)
                                        burst.animateTo(1f, tween(160, easing = FastOutLinearInEasing))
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
                        }
                        var lastEmptyTap = 0L
                        detectTapGestures(onLongPress = { pos ->
                            val hit = hitAt(pos)
                            if (hit >= 0) {
                                sound.play(GunSe.TAP, view)
                                editSlot.value(hit)
                            } else if ((pos - pivot).getDistance() > outerR) {
                                val pt = partAt(pos)
                                if (pt != null) {
                                    sound.play(GunSe.LOAD, view)
                                    partLong.value(pt.id)
                                } else {
                                    sound.play(GunSe.COCK, view)
                                    openSettings.value()
                                }
                            }
                        }, onTap = { pos ->
                            val v = pos - pivot
                            val tappedPart = if (v.getDistance() > outerR) partAt(pos) else null
                            if (tappedPart != null) {
                                flashPart = tappedPart
                                scope.launch {
                                    partFlash.snapTo(1f)
                                    partFlash.animateTo(0f, tween(450))
                                }
                                partTap.value(tappedPart.id)
                            } else if (v.getDistance() > outerR) {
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
                                // 中心の軸をタップ = シリンダー選択に戻る
                                if (hit < 0 && v.getDistance() < 235f * k && levelState.value == 1) backLevel.value()
                                if (hit >= 0 && SystemClock.uptimeMillis() > tapGuard[0]) {
                                    val cur = selIndex(rot.value)
                                    if (hit == cur) {
                                        fireAt(hit)
                                    } else {
                                        val curU = selFloat(rot.value).roundToInt()
                                        var d = ((hit - cur) % CHAMBERS + CHAMBERS) % CHAMBERS
                                        if (d > CHAMBERS / 2) d -= CHAMBERS
                                        scope.launch {
                                            // シリンダー選びは1回で開く。アプリは「ワンタップで起動」のときだけ続けて撃つ
                                            val go = levelState.value == 0 || oneTapState.value
                                            rot.animateTo(
                                                rotFor(curU + d),
                                                tween(if (go) 120 + 35 * abs(d) else 380, easing = FastOutSlowInEasing),
                                            )
                                            if (go && !gun.isOpen) fireAt(hit) else sound.play(GunSe.COCK, view)
                                        }
                                    }
                                }
                            }
                        })
                    }
                    .pointerInput(wPx, hPx) {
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
                                    if (abs(v) > 2200f) bigSpin.value()
                                    var lastPass = 0L
                                    val dir = if (v >= 0f) 1f else -1f
                                    scope.launch {
                                        spinOrSettle(rot, v, sound, view, onPass = { idx, quiet ->
                                            passChamber(idx, quiet)
                                            val now = SystemClock.uptimeMillis()
                                            val gap = now - lastPass
                                            lastPass = now
                                            // 1薬室を45ms以内で通り過ぎる速さのときだけ
                                            if (gap < 45L && sparks.size < 90) {
                                                val from = pivot + Offset(-0.7071f, -0.7071f) * (outerR * 0.985f)
                                                repeat(5) {
                                                    val sp = 700f + Math.random().toFloat() * 1500f
                                                    val spread = (Math.random().toFloat() - 0.5f) * 0.9f
                                                    // 回転方向（接線）へ飛ばす
                                                    val t = rotateVec(Offset(0.7071f, -0.7071f) * dir, spread * 57f)
                                                    sparks.add(Spark(from.x, from.y, t.x * sp, t.y * sp, clock))
                                                }
                                            }
                                        })
                                    }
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
                // パーツ: 割り当て済みの印と、タップしたときの光
                PARTS.forEach { pt ->
                    if (pt.id in assignedParts) {
                        val rr = partRect(pt)
                        val dot = Offset(rr.right - 10f, rr.top + 10f)
                        drawCircle(Color(0x66E2BE7A), radius = 13f, center = dot)
                        drawCircle(BrassLight, radius = 5f, center = dot)
                    }
                }
                val fp = flashPart
                val fa = partFlash.value
                if (fp != null && fa > 0f) {
                    val rr = partRect(fp)
                    drawRoundRect(
                        BrassLight.copy(alpha = 0.16f * fa), rr.topLeft, rr.size,
                        androidx.compose.ui.geometry.CornerRadius(24f),
                    )
                    drawRoundRect(
                        BrassLight.copy(alpha = 0.9f * fa), rr.topLeft, rr.size,
                        androidx.compose.ui.geometry.CornerRadius(24f), style = Stroke(4f),
                    )
                }
                val r = rot.value
                val dst = (SRC_SIZE * k).roundToInt()
                val sw = swing.value
                val kick = recoil.value
                val swingOff = Offset(sw * size.width * 0.18f, sw * size.width * 0.05f) +
                    Offset(-size.width * 0.035f * kick, -size.width * 0.06f * kick)
                run {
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
                    val p = pivot + swingOff + rotateVec(local, r)
                    val hgt = NUM_HEIGHT * k
                    val wid = hgt * img.width / img.height
                    drawImage(
                        image = img,
                        dstOffset = IntOffset((p.x - wid / 2f).roundToInt(), (p.y - hgt / 2f).roundToInt()),
                        dstSize = IntSize(wid.roundToInt(), hgt.roundToInt()),
                        filterQuality = FilterQuality.High,
                        colorFilter = numTint,
                    )
                }
                }
                val iconPx = iconPxG
                val iconSize = IntSize(iconPx.roundToInt(), iconPx.roundToInt())
                val curSel = selIndex(r)
                for (i in 0 until CHAMBERS) {
                    val p = pivot + swingOff + rotateVec(chamberLocal(i), r)
                    if (i == curSel) {
                        drawCircle(Color(0x55E2BE7A), radius = iconPx / 2f + 18f, center = p)
                        drawCircle(BrassLight, radius = iconPx / 2f + 2f, center = p, style = Stroke(width = 5f))
                    }
                    if (i == gold) {
                        val g = glint.value
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFFFFD75A).copy(alpha = 0.35f + 0.6f * g), Color.Transparent),
                                center = p, radius = iconPx * (0.62f + 0.3f * g),
                            ),
                            radius = iconPx * (0.62f + 0.3f * g), center = p,
                        )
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
                sparks.forEach { s ->
                    val t = clock - s.t0
                    if (t >= 0f) {
                        val life = (1f - t / 0.55f).coerceIn(0f, 1f)
                        val at = Offset(s.x0 + s.vx * t, s.y0 + s.vy * t + 0.5f * 2600f * t * t)
                        val tail = Offset(s.vx, s.vy + 2600f * t) * 0.016f
                        drawLine(Color(0xFFFFD27A).copy(alpha = life), at - tail, at, strokeWidth = 5f * life + 1f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                val gl = goldFlash.value
                if (gl > 0f) {
                    val c = pivot + Offset(-0.7071f, -0.7071f) * (352f * k)
                    drawCircle(Color(0xFFFFD75A).copy(alpha = gl), radius = iconPx * (0.6f + 1.6f * (1f - gl)), center = c, style = Stroke(10f * gl + 1f))
                    drawRect(Color(0xFFFFE08A).copy(alpha = 0.16f * gl))
                }
                val gf = gunFlash.value
                if (gf > 0f) {
                    drawRect(Color(0xFFFFF1C4).copy(alpha = 0.22f * gf))
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFFE6A8).copy(alpha = 0.85f * gf), Color.Transparent),
                            center = Offset(size.width / 2f, 0f), radius = size.width * 0.7f,
                        ),
                        radius = size.width * 0.7f, center = Offset(size.width / 2f, 0f),
                    )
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

            PlayerBar(sound, mediaIcon, onOpenMedia, Modifier.offset(x = 20.dp, y = panelTop - 64.dp))

            // 装填中パネル（アプリ選びのとき、左右になぞると隣のシリンダーへ）
            Column(
                Modifier
                    .offset(x = 20.dp, y = panelTop)
                    .width(216.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xC80A0C0F))
                    .border(1.dp, Line, RoundedCornerShape(14.dp))
                    .then(
                        if (level != 1) Modifier else Modifier.pointerInput(Unit) {
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = { if (abs(dx) > 48.dp.toPx()) cycle.value(if (dx < 0f) 1 else -1) },
                            ) { c, d -> c.consume(); dx += d }
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (level == 1) Chevron("‹") { onCycle(-1) }
                    Text(title, color = Brass, fontSize = 12.sp, fontFamily = DisplayFont, letterSpacing = 1.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        textAlign = if (level == 1) androidx.compose.ui.text.style.TextAlign.Center else null)
                    if (level == 1) {
                        Chevron("›") { onCycle(1) }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "戻る", color = Ivory, fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .clickable { onBackLevel() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    } else if (rewards) {
                        Text(
                            "Lv.${Progress.level(stats.xp)}", color = Color(0xFF14110B), fontSize = 12.sp, fontFamily = DisplayFont,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrassLight)
                                .clickable { sound.play(GunSe.COCK, view); onLocker() }
                                .padding(horizontal = 11.dp, vertical = 4.dp)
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
                if (rewards) {
                    XpBar(
                        stats.xp,
                        Modifier.padding(top = 10.dp, bottom = if (often.isEmpty()) 2.dp else 6.dp).fillMaxWidth().height(4.dp),
                    )
                } else if (often.isNotEmpty()) {
                    Box(Modifier.padding(top = 10.dp, bottom = 6.dp).fillMaxWidth().height(1.dp).background(Brass.copy(alpha = 0.3f)))
                }
                if (often.isNotEmpty()) OftenRow(often, badges, sound, onOften, onOftenLong)
            }
        }

        // 時計
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 20.dp, top = 28.dp)
        ) {
            Clock(onClock, onDate)
            Row(Modifier.padding(top = 8.dp).widthIn(max = 330.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                nextUp.alarm?.let { InfoChip("アラーム $it", onClock) }
                nextUp.event?.let { InfoChip(it, onDate) }
            }
        }

        // ホームに置いたウィジェット
        widgetLayer()

        // 左下ボタン
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(
                    start = 16.dp,
                    bottom = 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MetalButton(R.drawable.btn_apps, R.drawable.cap_apps, "アプリ一覧") { sound.play(GunSe.SWAP, view); onOpenAll() }
            MetalButton(
                R.drawable.btn_load, R.drawable.cap_load, "装填",
                onLongClick = { sound.play(GunSe.TAP, view); onOpenLoadout() },
            ) { if (gun.isOpen) gunClose() else gunOpen() }
        }

        if (aiming && !gun.isOpen) {
            Text(
                if (autoGun) "連射" else if (cocked) "撃鉄 ●" else "構え",
                color = if (cocked) BrassLight else Brass, fontSize = 13.sp, fontFamily = DisplayFont,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 12.dp, end = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC0A0C0F))
                    .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        // 弾倉（開いているときだけ見える）
        BackHandler(enabled = gun.isOpen) { gunClose() }
        GunOverlay(gun, sound, view)
    }
}

@Composable
private fun Chevron(mark: String, onClick: () -> Unit) {
    Box(Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(mark, color = BrassLight, fontSize = 20.sp)
    }
}

@Composable
private fun InfoChip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Ivory, fontSize = 12.sp, fontFamily = DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xC80A0C0F))
            .border(1.dp, Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

// よく使うアプリ（シリンダーを回さずにすぐ起動）
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun OftenRow(
    apps: List<AppEntry>, badges: Map<String, Int>, sound: GunSound,
    onTap: (AppEntry) -> Unit, onLong: (AppEntry) -> Unit,
) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth()) {
        apps.forEach { a ->
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = { sound.play(GunSe.SHOT, view); onTap(a) },
                        onLongClick = { sound.play(GunSe.TAP, view); onLong(a) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(bitmap = a.icon, contentDescription = a.label, modifier = Modifier.size(44.dp))
                if (badges.of(a) > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(3.dp).size(11.dp).clip(CircleShape)
                            .background(BrassLight).border(1.dp, Color(0xFF6B4A1C), CircleShape)
                    )
                }
            }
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun MetalButton(icon: Int, caption: Int, desc: String, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(art(icon), desc, Modifier.size(56.dp))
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
    val img = art(res)
    val ratio = img.width.toFloat() / img.height
    Image(img, null, Modifier.height(heightDp.dp).aspectRatio(ratio))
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
