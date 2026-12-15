package com.kanzakiaten.revolver

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.roundToInt

// 振り分けチェックの進み具合（確認済み・要修正）
object ReviewStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("genre_review", Context.MODE_PRIVATE)
    private fun read(ctx: Context, name: String): Set<String> = try {
        val a = JSONArray(prefs(ctx).getString(name, "[]"))
        (0 until a.length()).map { a.getString(it) }.toSet()
    } catch (_: Exception) { emptySet() }
    private fun write(ctx: Context, name: String, v: Set<String>) {
        prefs(ctx).edit().putString(name, JSONArray(v.toList()).toString()).apply()
    }
    fun reviewed(ctx: Context) = read(ctx, "reviewed")
    fun wrong(ctx: Context) = read(ctx, "wrong")
    fun setReviewed(ctx: Context, v: Set<String>) = write(ctx, "reviewed", v)
    fun setWrong(ctx: Context, v: Set<String>) = write(ctx, "wrong", v)
}

private val Wrong = Color(0xFFE07A6A)

@Composable
fun GenreReviewScreen(
    apps: List<AppEntry>,
    sound: GunSound,
    onFix: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var reviewed by remember { mutableStateOf(ReviewStore.reviewed(ctx)) }
    var wrong by remember { mutableStateOf(ReviewStore.wrong(ctx)) }
    val queue = remember(apps, reviewed, wrong) {
        apps.filter { it.key !in reviewed && it.key !in wrong }.sortedBy { Genres.of(it) }
    }
    val total = apps.size
    val done = apps.count { it.key in reviewed || it.key in wrong }
    val dx = remember { Animatable(0f) }

    fun decide(a: AppEntry, ok: Boolean) {
        if (ok) {
            Genres.set(ctx, a.key, Genres.of(a))
            reviewed = reviewed + a.key
            ReviewStore.setReviewed(ctx, reviewed)
            sound.play(GunSe.LOAD, view)
        } else {
            wrong = wrong + a.key
            ReviewStore.setWrong(ctx, wrong)
            sound.play(GunSe.EJECT, view)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ 戻る", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "修正 ${wrong.size}", color = if (wrong.isEmpty()) Muted else Color(0xFF14110B), fontSize = 14.sp, fontFamily = DisplayFont,
                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (wrong.isEmpty()) PanelBg else Brass)
                    .clickable { if (wrong.isNotEmpty()) onFix() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
        Text("振り分けチェック", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text("$done / $total", color = Brass, fontSize = 13.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 2.dp))

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val a = queue.firstOrNull()
            if (a == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("全部チェックしました", color = Ivory, fontSize = 18.sp, fontFamily = DisplayFont)
                    if (wrong.isNotEmpty()) {
                        Text(
                            "修正へ", color = Color(0xFF14110B), fontSize = 15.sp, fontFamily = DisplayFont,
                            modifier = Modifier.padding(top = 16.dp).clip(RoundedCornerShape(22.dp)).background(Brass)
                                .clickable(onClick = onFix).padding(horizontal = 28.dp, vertical = 12.dp)
                        )
                    }
                    Text(
                        "最初からやり直す", color = Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 18.dp).clickable {
                            reviewed = emptySet(); wrong = emptySet()
                            ReviewStore.setReviewed(ctx, reviewed); ReviewStore.setWrong(ctx, wrong)
                        }.padding(8.dp)
                    )
                }
            } else {
                // 次のカード（後ろ）
                queue.getOrNull(1)?.let { b -> Card(b, Modifier.graphicsLayer { scaleX = 0.92f; scaleY = 0.92f; alpha = 0.5f }, 0f) }
                Card(
                    a,
                    Modifier
                        .offset { IntOffset(dx.value.roundToInt(), 0) }
                        .graphicsLayer { rotationZ = dx.value / 40f }
                        .pointerInput(a.key) {
                            val limit = size.width * 0.28f
                            detectDragGestures(
                                onDragEnd = {
                                    val x = dx.value
                                    scope.launch {
                                        if (abs(x) > limit) {
                                            dx.animateTo(if (x > 0) size.width * 1.6f else -size.width * 1.6f, tween(180))
                                            decide(a, x > 0)
                                            dx.snapTo(0f)
                                        } else {
                                            dx.animateTo(0f, spring(dampingRatio = 0.6f))
                                        }
                                    }
                                },
                            ) { change, drag ->
                                change.consume()
                                scope.launch { dx.snapTo(dx.value + drag.x) }
                            }
                        },
                    dx.value,
                )
            }
        }

        if (queue.isNotEmpty()) {
            val a = queue.first()
            Row(
                Modifier.fillMaxWidth().padding(bottom = 24.dp, top = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                RoundChoice("✕", Wrong) {
                    scope.launch { dx.animateTo(-1400f, tween(180)); decide(a, false); dx.snapTo(0f) }
                }
                RoundChoice("✓", Brass) {
                    scope.launch { dx.animateTo(1400f, tween(180)); decide(a, true); dx.snapTo(0f) }
                }
            }
        }
    }
}

@Composable
private fun Card(a: AppEntry, modifier: Modifier, dx: Float) {
    val tint = when {
        dx > 40f -> Brass.copy(alpha = (dx / 400f).coerceIn(0f, 0.9f))
        dx < -40f -> Wrong.copy(alpha = (-dx / 400f).coerceIn(0f, 0.9f))
        else -> Line
    }
    Column(
        modifier
            .fillMaxWidth(0.82f)
            .clip(RoundedCornerShape(24.dp))
            .background(PanelBg)
            .border(3.dp, tint, RoundedCornerShape(24.dp))
            .padding(vertical = 36.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(120.dp))
        Text(
            a.label, color = Ivory, fontSize = 22.sp, fontFamily = DisplayFont, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp),
        )
        Text(
            Genres.NAMES[Genres.of(a)], color = Color(0xFF14110B), fontSize = 16.sp, fontFamily = DisplayFont,
            modifier = Modifier.padding(top = 18.dp).clip(RoundedCornerShape(16.dp)).background(Brass)
                .padding(horizontal = 18.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun RoundChoice(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(CircleShape).background(PanelBg).border(2.dp, color, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 30.sp, fontFamily = DisplayFont)
    }
}

// 要修正のアプリをまとめてジャンル変更
@Composable
fun GenreFixScreen(
    apps: List<AppEntry>,
    sound: GunSound,
    onApplyToCylinders: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    var wrong by remember { mutableStateOf(ReviewStore.wrong(ctx)) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var fixedAny by remember { mutableStateOf(false) }
    val list = remember(apps, wrong) { apps.filter { it.key in wrong }.sortedBy { Genres.of(it) } }

    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ 戻る", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (selected.size == list.size && list.isNotEmpty()) "選択解除" else "全て選択", color = Ivory, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(18.dp))
                    .clickable { selected = if (selected.size == list.size) emptySet() else list.map { it.key }.toSet() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
        Text("まとめて修正", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text("${list.size}件 ・ ${selected.size}件選択中", color = Brass, fontSize = 13.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))

        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(list, key = { it.key }) { a ->
                val on = a.key in selected
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) Color(0xFF1E1A12) else PanelBg)
                        .border(1.dp, if (on) Brass else Line, RoundedCornerShape(14.dp))
                        .clickable { selected = if (on) selected - a.key else selected + a.key; sound.play(GunSe.TICK, view) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (on) Brass else Color.Transparent)
                            .border(2.dp, if (on) Brass else Color(0xFF5C636D), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Text("✓", color = Color(0xFF14110B), fontSize = 13.sp) }
                    Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.padding(start = 10.dp).size(40.dp))
                    Text(
                        a.label, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(Genres.NAMES[Genres.of(a)], color = Muted, fontSize = 11.sp)
                }
            }
        }

        // 選んだアプリをこのジャンルへ
        Text(
            if (selected.isEmpty()) "アプリを選んでジャンルをタップ" else "${selected.size}件をこのジャンルへ",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            items(Genres.NAMES.size) { gi ->
                Text(
                    Genres.NAMES[gi], color = if (selected.isEmpty()) Muted else Ivory, fontSize = 13.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PanelBg)
                        .border(1.dp, if (selected.isEmpty()) Line else Brass, RoundedCornerShape(16.dp))
                        .clickable {
                            if (selected.isNotEmpty()) {
                                selected.forEach { Genres.set(ctx, it, gi) }
                                val rev = ReviewStore.reviewed(ctx) + selected
                                ReviewStore.setReviewed(ctx, rev)
                                wrong = wrong - selected
                                ReviewStore.setWrong(ctx, wrong)
                                selected = emptySet()
                                fixedAny = true
                                sound.play(GunSe.LOAD, view)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        Text(
            "シリンダーに反映", color = if (fixedAny) Color(0xFF14110B) else Muted, fontSize = 15.sp, fontFamily = DisplayFont,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp).clip(RoundedCornerShape(16.dp))
                .background(if (fixedAny) Brass else PanelBg)
                .clickable { sound.play(GunSe.SWAP, view); onApplyToCylinders() }
                .padding(vertical = 14.dp)
        )
    }
}
