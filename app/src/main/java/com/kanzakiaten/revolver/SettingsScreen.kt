package com.kanzakiaten.revolver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(prefs: Prefs, sound: GunSound, onBack: () -> Unit, onStyle: (String) -> Unit = {}) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    var soundOn by remember { mutableStateOf(prefs.soundOn) }
    var hapticOn by remember { mutableStateOf(prefs.hapticOn) }
    var loud by remember { mutableStateOf(prefs.loudShot) }
    var shake by remember { mutableStateOf(prefs.shakeOn) }
    var style by remember { mutableStateOf(prefs.homeStyle) }
    val scope = rememberCoroutineScope()
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "‹ ホーム", color = Brass, fontSize = 15.sp,
            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
        )
        Text("設定", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont, modifier = Modifier.padding(bottom = 8.dp))

        Section("ホームのスタイル")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("revolver" to "リボルバー", "wheel" to "ホイール").forEach { (key, label) ->
                val on = style == key
                Text(
                    label, color = if (on) Color(0xFF14110B) else Ivory, fontSize = 16.sp, fontFamily = DisplayFont,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) Brass else PanelBg)
                        .border(1.dp, if (on) Brass else Line, RoundedCornerShape(14.dp))
                        .clickable {
                            if (!on) {
                                style = key; prefs.homeStyle = key; onStyle(key)
                                sound.play(GunSe.SWAP, view)
                            }
                        }
                        .padding(vertical = 16.dp)
                )
            }
        }

        Section("音と振動")
        ToggleRow("効果音", "", soundOn) {
            soundOn = it; prefs.soundOn = it; sound.soundOn = it
            sound.play(GunSe.TAP, view)
        }
        ToggleRow("振動", "", hapticOn) {
            hapticOn = it; prefs.hapticOn = it; sound.hapticOn = it
            sound.play(GunSe.TAP, view)
        }
        ToggleRow("振ってシリンダー操作", "", shake) {
            shake = it; prefs.shakeOn = it
            sound.play(GunSe.SWAP, view)
        }
        ToggleRow("派手な発射音", "", loud) {
            loud = it; prefs.loudShot = it; sound.loudShot = it
            sound.play(GunSe.SHOT, view)
        }

        Section("壁紙と背景")
        ActionRow("ロック画面をくるくる回転にする") {
            sound.play(GunSe.SWAP, view)
            WallpaperActions.openLiveWallpaper(ctx)
        }
        ActionRow("ロック画面を静止画にする") {
            scope.launch {
                val ok = WallpaperActions.setLockStill(ctx)
                if (ok) sound.play(GunSe.LOAD, view)
                toast(if (ok) "ロック画面に設定しました" else "設定できませんでした")
            }
        }
        ActionRow("着信画面用の動画を保存") {
            scope.launch {
                val ok = WallpaperActions.saveCallVideo(ctx)
                if (ok) sound.play(GunSe.LOAD, view)
                toast(
                    if (ok) "動画/Revolver に保存しました。電話アプリ → 設定 → 発着信画面の背景 で選べます"
                    else "保存できませんでした"
                )
            }
        }

        Section("通知と音")
        ActionRow("通知バッジ") {
            SystemActions.open(ctx, android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }
        ActionRow("着信音・通知音・アラーム音を追加") {
            scope.launch {
                val n = SoundInstaller.install(ctx)
                sound.play(GunSe.COCK, view)
                toast(if (n > 0) "「Revolver 着信／通知／アラーム」を追加しました。サウンド設定で選んでください" else "追加できませんでした")
                if (n > 0) SystemActions.open(ctx, android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
            }
        }
        ActionRow("ダブルタップで画面オフ") {
            SystemActions.open(ctx, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            toast("「インストールされたアプリ」→「リボルバー」をオンにしてください")
        }

        Section("その他")
        ActionRow("標準のホームアプリ") { SystemActions.openHomeSettings(ctx) }
        Text(
            "時計の数字：廻想体 ネクストユーピー（もじワク研究）",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, color = Brass, fontSize = 14.sp, letterSpacing = 2.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PanelBg)
            .border(1.dp, Line, RoundedCornerShape(14.dp)).clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ivory, fontSize = 15.sp)
            if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF14110B), checkedTrackColor = Brass,
                uncheckedThumbColor = Muted, uncheckedTrackColor = Color(0xFF22262C),
            ),
        )
    }
}

@Composable
private fun Hint(title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(title, color = Ivory, fontSize = 14.sp, modifier = Modifier.weight(0.45f))
        Text(sub, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(0.55f))
    }
}

@Composable
private fun ActionRow(title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(PanelBg)
            .border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Ivory, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text("›", color = Brass, fontSize = 20.sp)
    }
    Spacer(Modifier.height(2.dp))
}
