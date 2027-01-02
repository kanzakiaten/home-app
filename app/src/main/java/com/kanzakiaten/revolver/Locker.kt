package com.kanzakiaten.revolver

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ランクの進み具合。発射や金弾でたまる
@Composable
fun XpBar(xp: Int, modifier: Modifier = Modifier) {
    val (_, have, need) = Progress.split(xp)
    val f by animateFloatAsState(have / need.toFloat(), tween(700, easing = FastOutSlowInEasing), label = "xp")
    Box(modifier.clip(CircleShape).background(Color(0xFF2A2417))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).background(BrassLight))
    }
}

private val DARK = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(0.16f, 0.16f, 0.17f, 1f) })

// ガンロッカー: ランク・今日の任務・シリンダーの仕上げ・記録
@Composable
fun LockerScreen(sound: GunSound, onPlay: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s by Progress.state.collectAsState()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val res = LocalContext.current.resources
    // 一覧用は小さく読み込む
    val thumbs = remember {
        FINISHES.map {
            BitmapFactory.decodeResource(res, it.res, BitmapFactory.Options().apply { inScaled = false; inSampleSize = 4 }).asImageBitmap()
        }
    }
    val spin = remember { Animatable(0f) }
    val (lv, have, need) = Progress.split(s.xp)
    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ ホーム", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "射的場", color = Ivory, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(22.dp)).border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(22.dp))
                    .clickable { sound.play(GunSe.COCK, view); onPlay() }.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Image(
                bitmap = thumbs[s.finish], contentDescription = FINISHES[s.finish].name,
                modifier = Modifier.size(132.dp).graphicsLayer { rotationZ = spin.value }
                    .clip(CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        sound.play(GunSe.SWAP, view)
                        scope.launch { spin.snapTo(spin.value % 360f); spin.animateTo(spin.value + 756f, tween(1100, easing = FastOutSlowInEasing)); sound.play(GunSe.LOCK, view) }
                    },
            )
            Column(Modifier.padding(start = 18.dp).weight(1f)) {
                Text(Progress.title(lv), color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
                Text("Lv.$lv", color = Brass, fontSize = 18.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                XpBar(s.xp, Modifier.fillMaxWidth().height(8.dp))
                Text("$have / $need", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }

        Head("今日の任務")
        Progress.missions(s.day).forEach { m ->
            val v = (s.prog[m.id] ?: 0).coerceAtMost(m.goal)
            val done = m.id in s.done
            Column(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (done) Color(0xFF1E1A12) else PanelBg)
                    .border(1.dp, if (done) Brass else Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.label, color = Ivory, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(if (done) "完了" else "$v / ${m.goal}", color = if (done) BrassLight else Muted, fontSize = 13.sp, fontFamily = DisplayFont)
                }
                if (!done) {
                    Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF2A2417))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(v / m.goal.toFloat()).background(Brass))
                    }
                }
            }
        }

        Head("シリンダーの仕上げ")
        for (row in 0..1) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0..4) {
                    val i = row * 5 + c
                    val f = FINISHES[i]
                    val open = Progress.unlocked(f, s)
                    val on = s.finish == i
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color(0xFF1E1A12) else Color.Transparent)
                            .border(1.dp, if (on) Brass else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable {
                                if (open) {
                                    sound.play(GunSe.SWAP, view)
                                    Progress.equip(i)
                                    scope.launch { spin.snapTo(0f); spin.animateTo(360f, tween(520, easing = FastOutSlowInEasing)) }
                                } else sound.play(GunSe.DRY, view)
                            }
                            .padding(vertical = 6.dp, horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = thumbs[i], contentDescription = f.name, modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                            colorFilter = if (open) null else DARK,
                        )
                        Text(
                            when {
                                open -> f.name
                                f.level > 0 -> "Lv.${f.level}"
                                f.gold > 0 -> "金弾 ${s.gold}/${f.gold}"
                                else -> "射的 ${f.score}点"
                            },
                            color = if (on) BrassLight else if (open) Ivory else Muted, fontSize = 10.sp, maxLines = 1, softWrap = false,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        Head("記録")
        Row(Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("発射" to s.shots, "金弾" to s.gold, "射的場" to s.best, "連射" to s.bestAuto, "日数" to s.days).forEach { (n, v) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(PanelBg)
                        .border(1.dp, Line, RoundedCornerShape(14.dp)).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("$v", color = Ivory, fontSize = 17.sp, fontFamily = DisplayFont, maxLines = 1)
                    Text(n, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun Head(t: String) {
    Text(t, color = Brass, fontSize = 14.sp, letterSpacing = 2.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
}

// ごほうびの表示。帯は自動で消え、新しい仕上げは大きく見せる
@Composable
fun RewardLayer(sound: GunSound) {
    val list by Progress.rewards.collectAsState()
    val r = list.firstOrNull() ?: return
    // 同じ内容が続いても1つずつ出し直す
    androidx.compose.runtime.key(System.identityHashCode(r)) {
        when (r) {
            is Reward.Banner -> BannerView(r, sound)
            is Reward.Unlock -> UnlockView(r.finish, sound)
        }
    }
}

@Composable
private fun BannerView(r: Reward.Banner, sound: GunSound) {
    val y = remember { Animatable(-1f) }
    LaunchedEffect(Unit) {
        sound.play(GunSe.LOAD)
        y.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))
        delay(1300)
        y.animateTo(-1f, tween(180))
        Progress.consumeReward()
    }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .padding(top = 8.dp)
                .graphicsLayer { translationY = y.value * (size.height + 120f) }
                .clip(CircleShape)
                .background(Color(0xF20C0E12))
                .border(1.5.dp, BrassLight, CircleShape)
                .padding(horizontal = 20.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(r.text, color = Ivory, fontSize = 15.sp, fontFamily = DisplayFont, maxLines = 1)
            Text(r.sub, color = BrassLight, fontSize = 13.sp, fontFamily = DisplayFont, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun UnlockView(i: Int, sound: GunSound) {
    val f = FINISHES[i]
    val res = LocalContext.current.resources
    val img = remember(i) {
        BitmapFactory.decodeResource(res, f.res, BitmapFactory.Options().apply { inScaled = false; inSampleSize = 2 }).asImageBitmap()
    }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        sound.play(GunSe.SWAP)
        t.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        sound.play(GunSe.LOCK)
    }
    BackHandler { Progress.consumeReward() }
    Column(
        Modifier.fillMaxSize().background(Color(0xE607080A))
            .clickable(remember { MutableInteractionSource() }, null) {},
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("新しい仕上げ", color = Brass, fontSize = 15.sp, letterSpacing = 4.sp, fontFamily = DisplayFont)
        Image(
            img, f.name,
            Modifier.padding(vertical = 24.dp).size(300.dp).graphicsLayer {
                val v = t.value
                rotationZ = (1f - v) * -900f
                scaleX = 0.4f + 0.6f * v; scaleY = scaleX
                alpha = (v * 3f).coerceAtMost(1f)
            },
        )
        Text(f.name, color = Ivory, fontSize = 34.sp, fontFamily = DisplayFont)
        Text(
            "装着する", color = Color(0xFF14110B), fontSize = 17.sp, fontFamily = DisplayFont,
            modifier = Modifier.padding(top = 26.dp).clip(CircleShape).background(BrassLight)
                .clickable { sound.play(GunSe.COCK); Progress.equip(i); Progress.consumeReward() }
                .padding(horizontal = 44.dp, vertical = 14.dp)
        )
        Text(
            "あとで", color = Muted, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp).clip(CircleShape)
                .clickable { sound.play(GunSe.TAP); Progress.consumeReward() }.padding(horizontal = 24.dp, vertical = 12.dp)
        )
    }
}
