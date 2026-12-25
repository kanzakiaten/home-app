package com.kanzakiaten.revolver

import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow

// 固定したショートカットをホーム側へ知らせる
object Pins {
    val tick = MutableStateFlow(0)
    // 装填先が決まっているもの（ショートカットのkey, シリンダー番号）
    val pending = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    fun added(key: String, group: Int) {
        if (group >= 0) pending.value = pending.value + (key to group)
        tick.value++
    }
}

// Chromeの「ホーム画面に追加」などを受け取る画面
class PinActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val la = getSystemService(LauncherApps::class.java)
        val req = runCatching { la.getPinItemRequest(intent) }.getOrNull()
        val info = req?.takeIf { it.isValid && it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (req == null || info == null) { finish(); return }
        val icon = runCatching { la.getShortcutIconDrawable(info, resources.displayMetrics.densityDpi)?.toBitmap(192, 192)?.asImageBitmap() }.getOrNull()
        val groups = Loadout(this).loadGroups() ?: emptyList()
        val accept: (Int) -> Unit = { g ->
            if (runCatching { req.accept() }.getOrDefault(false)) Pins.added(AppRepository.shortcutKey(this, info), g)
            finish()
        }
        setContent {
            CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = BodyFont)) {
                Box(Modifier.fillMaxSize().background(Color(0xB3000000)).clickable { finish() }, contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Bg)
                            .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(22.dp)).clickable(androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                            if (icon != null) Image(icon, null, Modifier.size(52.dp))
                            Text(
                                (info.longLabel ?: info.shortLabel ?: "").toString(), color = Ivory, fontSize = 18.sp, fontFamily = DisplayFont,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        Text("装填するシリンダー", color = Brass, fontSize = 13.sp, fontFamily = DisplayFont)
                        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            groups.forEachIndexed { g, grp ->
                                val n = grp.slots.count { it != null }
                                if (n < CHAMBERS) PinRow("${g + 1}  ${grp.name}", "$n/$CHAMBERS") { accept(g) }
                            }
                        }
                        PinRow("アプリ一覧だけに入れる", "") { accept(-1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinRow(a: String, b: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelBg).border(1.dp, Line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(a, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(b, color = Muted, fontSize = 12.sp, fontFamily = DisplayFont)
    }
}
