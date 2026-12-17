package com.kanzakiaten.revolver

import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val Copper = Color(0xFFB8733A)
private val CopperLight = Color(0xFFE09A5C)
private val Danger = Color(0xFFD9483B)

data class BatteryState(val percent: Int, val charging: Boolean)

@Composable
fun rememberBattery(): BatteryState {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(BatteryState(100, false)) }
    DisposableEffect(Unit) {
        fun read(i: Intent?) {
            i ?: return
            val lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (lv >= 0 && sc > 0) {
                state = BatteryState(
                    (lv * 100f / sc).roundToInt(),
                    st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
                )
            }
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) = read(i)
        }
        read(ctx.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    return state
}

// 立てた弾1発分を描く。fill: 0=空の薬室 1=装填済み
private fun DrawScope.bullet(cx: Float, top: Float, w: Float, h: Float, fill: Float, tip: Color) {
    val left = cx - w / 2f
    val caseTop = top + h * 0.42f
    // 空の薬室の輪郭
    drawRoundRect(
        Color(0x33EADCB8), Offset(left - 1.5f, top + h * 0.12f), Size(w + 3f, h * 0.88f + 1.5f),
        CornerRadius(w / 2f), style = Stroke(1.5f),
    )
    if (fill <= 0f) return
    val a = fill.coerceIn(0f, 1f)
    // 薬莢
    drawRoundRect(
        Brush.horizontalGradient(listOf(Color(0xFF8A6A33), BrassLight, Brass, Color(0xFF7A5C2A)), left, left + w),
        Offset(left, caseTop), Size(w, h - (caseTop - top)), CornerRadius(w * 0.12f), alpha = a,
    )
    // リム
    drawRect(Color(0xFF6B4A1C), Offset(left - 1f, top + h - h * 0.07f), Size(w + 2f, h * 0.07f), alpha = a)
    // 弾頭
    drawRoundRect(
        Brush.horizontalGradient(listOf(tip.copy(alpha = 0.75f), tip, Color(0xFF6E3C17)), left, left + w),
        Offset(left + w * 0.06f, top), Size(w * 0.88f, h * 0.48f),
        CornerRadius(w * 0.44f, w * 0.6f), alpha = a,
    )
}

// 弾数ゲージ: 電池残量を10発の弾で表示。充電中は1発ずつリロードしていく
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AmmoGauge(sound: GunSound, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val bat = rememberBattery()
    val rounds = if (bat.percent <= 0) 0 else ceil(bat.percent / 10f).toInt().coerceIn(0, 10)
    val low = bat.percent <= 20 && !bat.charging
    val anim = rememberInfiniteTransition(label = "reload")
    val t by anim.animateFloat(
        0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val blink by anim.animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "blink",
    )
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xB30A0C0F))
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = {
                    sound.play(GunSe.LOAD, view)
                    SystemActions.open(ctx, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val slot = size.width / 10f
            val w = (slot * 0.5f).coerceAtMost(size.height * 0.32f)
            val h = size.height * 0.92f
            val top = (size.height - h) / 2f
            for (i in 0 until 10) {
                val cx = slot * i + slot / 2f
                val tip = if (low) Danger else Copper
                when {
                    i < rounds -> bullet(cx, top, w, h, if (low) blink else 1f, if (low) tip else tip)
                    bat.charging && i == rounds -> {
                        // 次の1発が上から差し込まれる
                        val drop = (1f - t) * h * 0.6f
                        bullet(cx, top - drop, w, h, t, CopperLight)
                    }
                    else -> bullet(cx, top, w, h, 0f, tip)
                }
            }
        }
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            Text(
                "${bat.percent}", color = if (low) Danger else Ivory, fontSize = 17.sp, fontFamily = DisplayFont,
                lineHeight = 18.sp,
            )
            Text(
                if (bat.charging) "装填中" else "残弾", color = if (bat.charging) BrassLight else Muted,
                fontSize = 9.sp, lineHeight = 10.sp,
            )
        }
    }
}

// マガジン: 未読の通知を弾倉に溜まった弾で表示。タップで中身を見る
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MagazineGauge(sound: GunSound, onOpen: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val rounds by BadgeStore.rounds.collectAsState()
    val connected by BadgeStore.connected.collectAsState()
    val n = rounds.size
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xB30A0C0F))
            .border(1.dp, if (n > 0) Brass.copy(alpha = 0.55f) else Line, RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = {
                    if (!connected) {
                        sound.play(GunSe.DRY, view)
                        SystemActions.open(ctx, Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                    } else {
                        sound.play(GunSe.LOAD, view)
                        onOpen()
                    }
                },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("弾倉", color = Brass, fontSize = 11.sp, fontFamily = DisplayFont, modifier = Modifier.padding(end = 8.dp))
        // 横に寝かせた弾が積み重なる（左から装填）
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val count = n.coerceAtMost(10)
            val step = size.width / 10f
            val bw = step * 0.86f
            val bh = (size.height * 0.36f).coerceAtMost(step * 0.42f)
            val cy = size.height / 2f
            // 弾倉の枠
            drawRoundRect(
                Color(0x22EADCB8), Offset(0f, cy - bh), Size(size.width, bh * 2f),
                CornerRadius(bh * 0.4f), style = Stroke(1.5f),
            )
            for (i in 0 until count) {
                val left = i * step + (step - bw) / 2f
                val caseW = bw * 0.62f
                drawRoundRect(
                    Brush.verticalGradient(listOf(BrassLight, Brass, Color(0xFF7A5C2A)), cy - bh / 2f, cy + bh / 2f),
                    Offset(left, cy - bh / 2f), Size(caseW, bh), CornerRadius(bh * 0.12f),
                )
                drawRoundRect(
                    Brush.verticalGradient(listOf(CopperLight, Copper, Color(0xFF6E3C17)), cy - bh / 2f, cy + bh / 2f),
                    Offset(left + caseW - bh * 0.1f, cy - bh * 0.44f), Size(bw - caseW + bh * 0.1f, bh * 0.88f),
                    CornerRadius(bh * 0.6f, bh * 0.44f),
                )
            }
        }
        Text(
            when {
                !connected -> "未接続"
                n == 0 -> "空"
                else -> "${n}発"
            },
            color = if (n > 0) Ivory else Muted, fontSize = 14.sp, fontFamily = DisplayFont,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private object AppInfoCache {
    private val labels = HashMap<String, String>()
    private val icons = HashMap<String, ImageBitmap?>()
    fun label(ctx: Context, pkg: String) = labels.getOrPut(pkg) {
        runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg)
    }
    fun icon(ctx: Context, pkg: String) = icons.getOrPut(pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
}

private fun openRound(ctx: Context, r: NotifRound) {
    val pi = r.contentIntent
    val ok = pi != null && runCatching {
        if (Build.VERSION.SDK_INT >= 34) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            pi.send(ctx, 0, null, null, null, null, opts.toBundle())
        } else {
            pi.send()
        }
    }.isSuccess
    if (!ok) ctx.packageManager.getLaunchIntentForPackage(r.pkg)?.let { SystemActions.open(ctx, it) }
}

// マガジンの中身。左右にスワイプで排莢（通知を消す）、タップで開く
@Composable
fun MagazineSheet(sound: GunSound, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val view = LocalView.current
    val rounds by BadgeStore.rounds.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xF00A0C0F))
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ ホーム", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sound.play(GunSe.TAP, view); onClose() }.padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            if (rounds.any { it.clearable }) {
                Text(
                    "全弾排出", color = Ivory, fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                        .clickable {
                            sound.play(GunSe.EJECT, view)
                            view.postDelayed({ sound.play(GunSe.EJECT) }, 90L)
                            view.postDelayed({ sound.play(GunSe.EJECT) }, 180L)
                            BadgeStore.ejectAll()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        Text("マガジン", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text(
            if (rounds.isEmpty()) "弾倉は空です" else "装填 ${rounds.size}発 ・ 左右にスワイプで排莢",
            color = Brass, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
        )
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(rounds, key = { it.key }) { r ->
                RoundRow(r, sound,
                    onOpen = { sound.play(GunSe.SHOT, view); openRound(ctx, r); onClose() },
                    onEject = { BadgeStore.eject(r.key) },
                )
            }
        }
    }
}

@Composable
private fun RoundRow(r: NotifRound, sound: GunSound, onOpen: () -> Unit, onEject: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val dx = remember(r.key) { Animatable(0f) }
    val label = remember(r.pkg) { AppInfoCache.label(ctx, r.pkg) }
    val icon = remember(r.pkg) { AppInfoCache.icon(ctx, r.pkg) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = constraints.maxWidth.toFloat()
        // 背景: 引き抜くと見える薬莢マーク
        Row(
            Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1408)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("排莢", color = BrassLight.copy(alpha = (abs(dx.value) / (widthPx * 0.35f)).coerceIn(0f, 1f)),
                fontSize = 13.sp, fontFamily = DisplayFont, modifier = Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.weight(1f))
            Text("排莢", color = BrassLight.copy(alpha = (abs(dx.value) / (widthPx * 0.35f)).coerceIn(0f, 1f)),
                fontSize = 13.sp, fontFamily = DisplayFont, modifier = Modifier.padding(horizontal = 18.dp))
        }
        Row(
            Modifier
                .offset { IntOffset(dx.value.roundToInt(), 0) }
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelBg)
                .border(1.dp, Line, RoundedCornerShape(14.dp))
                .pointerInput(r.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(dx.value) > widthPx * 0.35f && r.clearable) {
                                    sound.play(GunSe.EJECT, view)
                                    dx.animateTo(if (dx.value > 0) widthPx * 1.2f else -widthPx * 1.2f, tween(160))
                                    onEject()
                                } else {
                                    if (abs(dx.value) > widthPx * 0.35f) sound.play(GunSe.DRY, view)
                                    dx.animateTo(0f)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { dx.animateTo(0f) } },
                    ) { change, amount ->
                        change.consume()
                        scope.launch { dx.snapTo(dx.value + amount) }
                    }
                }
                .clickable(onClick = onOpen)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Image(icon, null, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
            else Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Line))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Brass, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                    Text(
                        DateUtils.getRelativeTimeSpanString(r.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        color = Muted, fontSize = 10.sp,
                    )
                }
                if (r.title.isNotEmpty()) Text(r.title, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.text.isNotEmpty()) Text(r.text, color = Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
