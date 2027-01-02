package com.kanzakiaten.revolver

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// 射的場の入口。銃を選べる
@Composable
fun RangeScreen(sound: GunSound, prefs: Prefs, onBack: () -> Unit) {
    var auto by remember { mutableStateOf(prefs.rangeAuto) }
    val view = LocalView.current
    val pick: (Boolean) -> Unit = {
        if (it != auto) {
            auto = it; prefs.rangeAuto = it
            sound.play(GunSe.SWAP, view)
        }
    }
    if (auto) GatlingScreen(sound, { WeaponPick(true, pick) }, onBack)
    else PlayScreen(sound, { WeaponPick(false, pick) }, onBack)
}

@Composable
private fun WeaponPick(auto: Boolean, onPick: (Boolean) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Color(0xCC0A0C0F)).border(1.dp, Line, CircleShape)) {
        for ((name, v) in listOf("リボルバー" to false, "マシンガン" to true)) {
            val on = v == auto
            Text(
                name, color = if (on) Color(0xFF14110B) else Ivory, fontSize = 11.sp, fontFamily = DisplayFont, maxLines = 1, softWrap = false,
                modifier = Modifier.clip(CircleShape).background(if (on) BrassLight else Color.Transparent)
                    .clickable { onPick(v) }.padding(horizontal = 11.dp, vertical = 10.dp),
            )
        }
    }
}

private class Bit(val x: Float, val y: Float, val vx: Float, val vy: Float, val size: Float, val color: Color, val t0: Float, val life: Float)
private class Shell(val x: Float, val y: Float, val vx: Float, val vy: Float, val spin: Float, val t0: Float)
private class Pop(val x: Float, val y: Float, val text: String, val t0: Float, val big: Boolean)
private class Tracer(val x: Float, val y: Float, val t0: Float, val hit: Boolean)

private const val GRAVITY = 3600f

// 30秒のマシンガン。押している間だけ撃ち続ける
@Composable
private fun GatlingScreen(sound: GunSound, picker: @Composable () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    val ctx = LocalContext.current
    val wall = art(R.drawable.wallpaper)
    val cyl = cylinderArt()
    BoxWithConstraints(Modifier.fillMaxSize().background(Bg)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val u = w / 390f
        var game by remember(w, h) { mutableStateOf(GatlingGame(w, h)) }
        // 毎コマ増える数。これを読んだところだけ描き直す
        var frame by remember { mutableIntStateOf(0) }
        val fx = remember(game) { Effects() }
        var newBest by remember { mutableStateOf(false) }
        var gained by remember { mutableIntStateOf(0) }
        var best by remember { mutableIntStateOf(Progress.state.value.bestAuto) }

        val cylD = w * 1.05f
        val cylC = Offset(w / 2f, h + cylD * 0.08f)
        val muzzle = Offset(w / 2f, h * 0.742f)
        val round = remember(w) { roundBitmap((17 * u).roundToInt().coerceAtLeast(4), (54 * u).roundToInt().coerceAtLeast(8)) }
        val pen = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = runCatching { ctx.resources.getFont(R.font.dela_gothic_one) }.getOrNull()
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 2f, android.graphics.Color.BLACK)
            }
        }

        LaunchedEffect(game) {
            var prev = withFrameNanos { it }
            var wasFiring = false
            while (true) withFrameNanos { t ->
                val dt = ((t - prev) / 1_000_000_000f).coerceIn(0f, 0.05f)
                prev = t
                for (e in game.step(dt)) when (e) {
                    is GatlingGame.Shot -> {
                        sound.burst(GunSe.AUTO)
                        fx.shot(game, e, muzzle, u)
                    }
                    is GatlingGame.Break -> {
                        sound.burst(if (e.kind == GatlingGame.Kind.PLATE) GunSe.EJECT else GunSe.LOCK, buzz = false)
                        fx.broke(game.now, e, u)
                    }
                    GatlingGame.Overheat -> sound.play(GunSe.DRY, view)
                    GatlingGame.Cooled -> sound.play(GunSe.COCK, view)
                    GatlingGame.Finish -> {
                        newBest = game.score > Progress.state.value.bestAuto
                        gained = Progress.playedAuto(game.score)
                        best = Progress.state.value.bestAuto
                        sound.play(if (newBest) GunSe.SWAP else GunSe.LOCK, view)
                    }
                }
                // シリンダーは撃つと一気に回り、離すとゆっくり止まる
                val live = game.firing && !game.jammed && !game.over
                fx.spin += ((if (live) 514f else 0f) - fx.spin) * (dt * (if (live) 14f else 2.2f)).coerceAtMost(1f)
                fx.angle = (fx.angle - fx.spin * dt) % 360f
                fx.shake *= 1f - (dt * 16f).coerceAtMost(1f)
                if (wasFiring && !live) sound.play(GunSe.EJECT)
                wasFiring = live
                fx.clean(game)
                frame++
            }
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(game) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    // 照準は指の少し上。的が指で隠れないようにする
                    fun aim(p: Offset) { game.aimX = p.x.coerceIn(0f, w); game.aimY = (p.y - 64 * u).coerceIn(h * 0.08f, h * 0.7f) }
                    aim(d.position)
                    game.firing = true
                    try {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                            if (!c.pressed) break
                            aim(c.position)
                            c.consume()
                        }
                    } finally {
                        game.firing = false
                    }
                }
            }
        ) {
            frame
            val now = game.now
            drawImage(wall, dstSize = IntSize(w.roundToInt(), (w * wall.height / wall.width).roundToInt()), filterQuality = FilterQuality.Medium)
            drawRect(Color(0xCC07080A))
            translate(fx.shakeX(), fx.shakeY()) {
                fx.holes.forEach { p ->
                    drawCircle(Color(0xFF050505), 6f, p)
                    drawCircle(Color(0x55C9A15A), 9f, p, style = Stroke(2f))
                }
                game.mobs.forEach { mob(it, now) }
                // 曳光弾
                fx.tracers.forEach { tr ->
                    val k = 1f - (now - tr.t0) / 0.06f
                    if (k > 0f) {
                        val end = Offset(tr.x, tr.y)
                        drawLine(Color(0xFFFFE3A0).copy(alpha = 0.75f * k), muzzle + (end - muzzle) * (1f - k) * 0.6f, end, 5f * u * 0.6f, StrokeCap.Round)
                        drawCircle(
                            Brush.radialGradient(listOf(Color(0xFFFFF4D0).copy(alpha = k), Color.Transparent), end, (if (tr.hit) 30f else 18f) * u),
                            (if (tr.hit) 30f else 18f) * u, end,
                        )
                    }
                }
                fx.bits.forEach { b ->
                    val t = now - b.t0
                    val a = (1f - t / b.life).coerceIn(0f, 1f)
                    drawCircle(b.color.copy(alpha = a), b.size * (0.4f + 0.6f * a), Offset(b.x + b.vx * t, b.y + b.vy * t + 0.5f * GRAVITY * 0.5f * t * t))
                }
                belt(round, game, muzzle, u)
                // 銃口の火
                val since = now - game.lastShot
                if (since < 0.05f) {
                    val k = 1f - since / 0.05f
                    val rr = (54f + 26f * sin(game.shots * 2.4f)) * u
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6DA).copy(alpha = k), Color(0xFFFFA63D).copy(alpha = 0.6f * k), Color.Transparent), muzzle, rr), rr, muzzle)
                    for (i in 0..4) {
                        val a = Math.toRadians(-90.0 + (i - 2) * 27.0 + (game.shots % 3 - 1) * 7.0)
                        drawLine(Color(0xFFFFE9B0).copy(alpha = k), muzzle, muzzle + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr * (if (i == 2) 1.25f else 0.85f), 6f * u * k + 1f, StrokeCap.Round)
                    }
                }
                cylinder(cyl, cylC, cylD, fx.angle, game, u)
                fx.shells.forEach { s ->
                    val t = now - s.t0
                    val p = Offset(s.x + s.vx * t, s.y + s.vy * t + 0.5f * GRAVITY * t * t)
                    drawCasing(p, s.spin * t, 30f * u, 12f * u)
                }
                // 過熱の煙
                if (game.jammed) for (i in 0 until 14) {
                    val p = ((now * 0.9f + i * 0.37f) % 1f)
                    val x = muzzle.x + (sin(i * 2.1f) * 90f + sin(now * 2f + i) * 16f) * u
                    drawCircle(Color(0xFFC9CCD2).copy(alpha = 0.22f * (1f - p)), (16f + 40f * p) * u, Offset(x, muzzle.y + 30f * u - 190f * u * p))
                }
            }
            // 照準。熱くなるほど開いて散る
            if (!game.over) {
                val c = Offset(game.aimX, game.aimY)
                val r = (20f + 30f * game.heat) * u
                val col = if (game.jammed) Color(0xFFE0573E) else BrassLight
                drawCircle(Color.Black.copy(alpha = 0.5f), r, c, style = Stroke(4.5f * u))
                drawCircle(col, r, c, style = Stroke(2f * u))
                for (i in 0..3) {
                    val d = Offset(cos(i * Math.PI / 2).toFloat(), sin(i * Math.PI / 2).toFloat())
                    drawLine(col, c + d * (r - 6f * u), c + d * (r + 8f * u), 2.5f * u)
                }
                drawCircle(col, 2.5f * u, c)
            }
            fx.pops.forEach { p ->
                val t = (now - p.t0) / 0.7f
                pen.textSize = (if (p.big) 30f else 20f) * u
                pen.color = if (p.big) 0xFFFFE08A.toInt() else 0xFFEADCB8.toInt()
                pen.alpha = (255 * (1f - t)).toInt().coerceIn(0, 255)
                drawContext.canvas.nativeCanvas.drawText(p.text, p.x, p.y - 40f * u * t, pen)
            }
            if (game.combo >= 2 && !game.over) {
                val m = GatlingGame.multi(game.combo)
                pen.textSize = (16f + 4f * m) * u
                pen.color = if (m > 1) 0xFFE2BE7A.toInt() else 0xFFEADCB8.toInt()
                pen.alpha = 255
                drawContext.canvas.nativeCanvas.drawText(if (m > 1) "${game.combo} 連鎖  ×$m" else "${game.combo} 連鎖", w / 2f, h * 0.685f, pen)
            }
        }

        // 上の帯（毎コマ読むのはこの中だけ）
        Hud({ frame }, game, best, picker)
        ResultGate({ frame }, game) {
            RangeResult(newBest, game.score, best, "最大 ${game.maxCombo} 連鎖　${game.shots} 発", gained, {
                sound.play(GunSe.SWAP, view)
                newBest = false
                game = GatlingGame(w, h)
            }, { sound.play(GunSe.TAP, view); onBack() }, picker)
        }
    }
}

@Composable
private fun Hud(frame: () -> Int, game: GatlingGame, best: Int, picker: @Composable () -> Unit) {
    frame()
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            picker()
            Spacer(Modifier.weight(1f))
            Text("BEST $best", color = Muted, fontSize = 11.sp, fontFamily = DisplayFont, maxLines = 1, softWrap = false)
            Text("  ${game.score}", color = Ivory, fontSize = 26.sp, fontFamily = DisplayFont, maxLines = 1, softWrap = false)
        }
        Box(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 54.dp).height(5.dp).clip(CircleShape).background(Color(0xFF2A2417))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(game.left).background(if (game.left < 0.17f) Color(0xFFE0573E) else BrassLight))
        }
    }
}

@Composable
private fun ResultGate(frame: () -> Int, game: GatlingGame, content: @Composable () -> Unit) {
    val show by remember(game) { androidx.compose.runtime.derivedStateOf { frame() >= 0 && game.over && game.now - game.overAt > 0.6f } }
    if (show) content()
}

// 射的場の結果（リボルバーと共通）
@Composable
fun RangeResult(
    newBest: Boolean, score: Int, best: Int, detail: String, gained: Int,
    onAgain: () -> Unit, onHome: () -> Unit, picker: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Color(0xD907080A)).pointerInput(Unit) { detectTapGestures { } },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (newBest) "新記録" else "結果", color = if (newBest) BrassLight else Brass, fontSize = 18.sp, fontFamily = DisplayFont, letterSpacing = 6.sp)
        Text("$score", color = Ivory, fontSize = 76.sp, fontFamily = DisplayFont)
        Text("BEST $best", color = Muted, fontSize = 15.sp, fontFamily = DisplayFont)
        Text(
            detail + if (gained > 0) "　ランク +$gained" else "",
            color = Brass, fontSize = 15.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            "もう一度", color = Color(0xFF14110B), fontSize = 19.sp, fontFamily = DisplayFont,
            modifier = Modifier.padding(top = 34.dp, bottom = 18.dp).clip(CircleShape).background(BrassLight)
                .clickable(onClick = onAgain).padding(horizontal = 52.dp, vertical = 16.dp),
        )
        picker()
        Text(
            "ホーム", color = Muted, fontSize = 15.sp,
            modifier = Modifier.padding(top = 10.dp).clip(CircleShape).clickable(onClick = onHome).padding(horizontal = 28.dp, vertical = 12.dp),
        )
    }
}

// 見た目だけの飛び散り・揺れ
private class Effects {
    val bits = ArrayList<Bit>()
    val shells = ArrayList<Shell>()
    val tracers = ArrayList<Tracer>()
    val pops = ArrayList<Pop>()
    val holes = ArrayList<Offset>()
    var angle = 0f
    var spin = 0f
    var shake = 0f
    private val r = java.util.Random()
    private fun rnd(a: Float, b: Float) = a + r.nextFloat() * (b - a)
    fun shakeX() = if (shake < 0.3f) 0f else rnd(-shake, shake)
    fun shakeY() = if (shake < 0.3f) 0f else rnd(-shake, shake)

    fun shot(g: GatlingGame, e: GatlingGame.Shot, muzzle: Offset, u: Float) {
        shake = 5f * u
        tracers += Tracer(e.x, e.y, g.now, e.hit != null)
        shells += Shell(muzzle.x + 46f * u, muzzle.y + 26f * u, rnd(260f, 620f) * u, rnd(-620f, -330f) * u, rnd(500f, 1300f), g.now)
        if (shells.size > 22) shells.removeAt(0)
        if (e.hit == null) { holes += Offset(e.x, e.y); if (holes.size > 40) holes.removeAt(0) }
        else repeat(if (e.hit == GatlingGame.Kind.IRON) 5 else 2) {
            bits += Bit(e.x, e.y, rnd(-340f, 340f) * u, rnd(-420f, 120f) * u, rnd(1.4f, 2.8f) * u, Color(0xFFFFD27A), g.now, 0.32f)
        }
    }

    fun broke(now: Float, e: GatlingGame.Break, u: Float) {
        val cols = when (e.kind) {
            GatlingGame.Kind.PLATE -> listOf(Color(0xFFE8DCC0), Color(0xFF2B2E34), Color(0xFFC9A15A))
            GatlingGame.Kind.IRON -> listOf(Color(0xFF8B919B), Color(0xFF4A4F58), Color(0xFFFFB35A))
            GatlingGame.Kind.GOLD -> listOf(Color(0xFFFFE9A0), Color(0xFFFFD75A), Color(0xFFC98A12))
        }
        repeat(if (e.kind == GatlingGame.Kind.PLATE) 14 else 26) {
            bits += Bit(
                e.x + rnd(-e.r, e.r) * 0.6f, e.y + rnd(-e.r, e.r) * 0.6f, rnd(-420f, 420f) * u, rnd(-560f, 160f) * u,
                rnd(2f, 6.5f) * u, cols[r.nextInt(cols.size)], now, rnd(0.4f, 0.8f),
            )
        }
        while (bits.size > 260) bits.removeAt(0)
        shake = (if (e.kind == GatlingGame.Kind.PLATE) 6f else 12f) * u
        pops += Pop(e.x, e.y, "+${e.points}", now, e.kind != GatlingGame.Kind.PLATE)
    }

    fun clean(g: GatlingGame) {
        val now = g.now
        bits.removeAll { now - it.t0 > it.life }
        shells.removeAll { now - it.t0 > 1.3f }
        tracers.removeAll { now - it.t0 > 0.06f }
        pops.removeAll { now - it.t0 > 0.7f }
    }
}

private fun DrawScope.mob(m: GatlingGame.Mob, now: Float) {
    val c = Offset(m.x, m.y)
    val r = m.r
    val flash = (1f - (now - m.hitAt) / 0.09f).coerceIn(0f, 1f)
    when (m.kind) {
        GatlingGame.Kind.PLATE -> {
            for ((f, col) in listOf(1f to Color(0xFFE8DCC0), 0.76f to Color(0xFF1B1D21), 0.52f to Color(0xFFE8DCC0), 0.26f to BrassLight)) drawCircle(col, r * f, c)
            drawCircle(Color(0xFF6B4A1C), r, c, style = Stroke(r * 0.07f))
            if (m.hp < m.kind.hp) rotate(m.turn, c) {
                for (a in listOf(20f, 150f, 265f)) {
                    val d = Offset(cos(Math.toRadians(a.toDouble())).toFloat(), sin(Math.toRadians(a.toDouble())).toFloat())
                    drawLine(Color(0xFF050505), c + d * (r * 0.1f), c + d * (r * 0.96f), r * 0.07f)
                }
            }
        }
        GatlingGame.Kind.IRON -> {
            drawCircle(Brush.linearGradient(listOf(Color(0xFF9AA1AC), Color(0xFF3A3F47), Color(0xFF6C727C)), c - Offset(r, r), c + Offset(r, r)), r, c)
            drawCircle(Color(0xFF15171B), r, c, style = Stroke(r * 0.07f))
            drawCircle(Color(0xFF1B1D21), r * 0.62f, c, style = Stroke(r * 0.05f))
            for (i in 0..7) {
                val a = Math.toRadians(i * 45.0)
                drawCircle(Color(0xFF1B1D21), r * 0.06f, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 0.8f))
            }
            // 残りの硬さ
            drawArc(Brass, -90f, 360f * m.hp / m.kind.hp, false, c - Offset(r, r) * 0.44f, Size(r * 0.88f, r * 0.88f), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
        }
        GatlingGame.Kind.GOLD -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xAAFFD75A), Color.Transparent), c, r * 1.9f), r * 1.9f, c)
            for ((f, col) in listOf(1f to Color(0xFFFFE9A0), 0.74f to Color(0xFFC98A12), 0.46f to Color(0xFFFFD75A))) drawCircle(col, r * f, c)
            drawCircle(Color(0xFF7A4B06), r, c, style = Stroke(r * 0.08f))
        }
    }
    if (flash > 0f) drawCircle(Color.White.copy(alpha = 0.7f * flash), r, c)
}

// 左から給弾されるベルトと、受け口
private fun DrawScope.belt(round: ImageBitmap, g: GatlingGame, muzzle: Offset, u: Float) {
    val step = 20f * u
    val y = muzzle.y + 8f * u
    // 1発ごとに1つ分進む
    val move = (((g.now - g.lastShot) / GatlingGame.INTERVAL).coerceIn(0f, 1f) - 1f) * step
    var x = muzzle.x - 30f * u + move
    var i = 0
    while (x > -step) {
        val sag = sin(i * 0.42f + 0.5f) * 3f * u
        drawImage(round, Offset(x - round.width / 2f, y + sag), filterQuality = FilterQuality.Medium)
        drawRoundRect(Color(0xFF2A2E35), Offset(x - step * 0.55f, y + sag + round.height * 0.62f), Size(step * 1.1f, 7f * u), CornerRadius(3f * u))
        drawRoundRect(Color(0xFF6C727C), Offset(x - step * 0.55f, y + sag + round.height * 0.62f), Size(step * 1.1f, 1.6f * u), CornerRadius(1f * u))
        x -= step; i++
    }
    val bw = 92f * u
    val top = muzzle.y + 4f * u
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF555B66), Color(0xFF23262C), Color(0xFF14161A)), top, top + 72f * u),
        Offset(muzzle.x - bw / 2, top), Size(bw, 72f * u), CornerRadius(9f * u),
    )
    drawRoundRect(Brass.copy(alpha = 0.8f), Offset(muzzle.x - bw / 2, top), Size(bw, 72f * u), CornerRadius(9f * u), style = Stroke(1.6f * u))
    drawRoundRect(Color(0xFF0A0B0D), Offset(muzzle.x - 15f * u, top - 7f * u), Size(30f * u, 20f * u), CornerRadius(4f * u))
}

private fun DrawScope.cylinder(cyl: ImageBitmap, c: Offset, d: Float, angle: Float, g: GatlingGame, u: Float) {
    val k = d / SRC_SIZE
    val dst = (SRC_SIZE * k).roundToInt()
    rotate(angle, c) {
        drawImage(
            cyl, dstOffset = IntOffset((c.x - SRC_CX * k).roundToInt(), (c.y - SRC_CY * k).roundToInt()),
            dstSize = IntSize(dst, dst), filterQuality = FilterQuality.Medium,
        )
    }
    // 熱で赤くなる
    val rim = 540f * k
    if (g.heat > 0.15f) {
        val a = ((g.heat - 0.15f) / 0.85f) * 0.62f
        drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.45f to Color(0xFFD8340C).copy(alpha = a * 0.5f), 1f to Color(0xFFFF6A1F).copy(alpha = a), center = c, radius = rim), rim, c)
    }
    // 熱のゲージ
    val gr = rim + 15f * u
    val box = Offset(c.x - gr, c.y - gr)
    drawArc(Color(0xFF2A2417), 205f, 130f, false, box, Size(gr * 2, gr * 2), style = Stroke(7f * u, cap = StrokeCap.Round))
    val hot = if (g.jammed) Color(0xFFE0573E) else if (g.heat > 0.7f) Color(0xFFFF8A3D) else BrassLight
    if (g.heat > 0.01f) drawArc(hot, 205f, 130f * g.heat, false, box, Size(gr * 2, gr * 2), style = Stroke(7f * u, cap = StrokeCap.Round))
}

// ベルトに並ぶ実包（1枚だけ作って使い回す）
private fun roundBitmap(w: Int, h: Int): ImageBitmap {
    val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    fun metal(vararg cs: Long) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), 0f, IntArray(cs.size) { cs[it].toInt() }, null, android.graphics.Shader.TileMode.CLAMP)
    }
    val neck = h * 0.36f
    // 弾頭
    val tip = android.graphics.Path().apply {
        moveTo(w * 0.24f, neck + 1); cubicTo(w * 0.24f, neck * 0.45f, w * 0.4f, h * 0.06f, w * 0.5f, 0f)
        cubicTo(w * 0.6f, h * 0.06f, w * 0.76f, neck * 0.45f, w * 0.76f, neck + 1); close()
    }
    c.drawPath(tip, metal(0xFF5A2A12, 0xFFD98A55, 0xFFFFD0A6, 0xFF9A4F26, 0xFF431C0A))
    // 薬莢
    val body = metal(0xFF5E3F14, 0xFFD7AE62, 0xFFFBE9B8, 0xFFB98A3C, 0xFF4A3110)
    c.drawPath(
        android.graphics.Path().apply {
            moveTo(w * 0.2f, neck); lineTo(w * 0.8f, neck); lineTo(w * 0.94f, neck + h * 0.1f); lineTo(w * 0.94f, h * 0.93f)
            lineTo(w * 0.06f, h * 0.93f); lineTo(w * 0.06f, neck + h * 0.1f); close()
        }, body,
    )
    c.drawRect(0f, h * 0.94f, w.toFloat(), h.toFloat(), body)
    return b.asImageBitmap()
}
