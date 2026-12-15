package com.kanzakiaten.revolver

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

// 背景画像(851x1847)の上のパーツの位置
const val WALL_W = 851f
const val WALL_H = 1847f

data class Part(val id: String, val rect: Rect)

val PARTS = listOf(
    Part("001", Rect(304f, 228f, 380f, 353f)),
    Part("003", Rect(422f, 195f, 527f, 362f)),
    Part("004", Rect(547f, 106f, 802f, 380f)),
    Part("005", Rect(81f, 429f, 240f, 620f)),
    Part("006", Rect(270f, 444f, 372f, 605f)),
    Part("007", Rect(388f, 419f, 562f, 617f)),
    Part("008", Rect(597f, 398f, 808f, 617f)),
    Part("009", Rect(29f, 643f, 248f, 897f)),
    Part("010", Rect(261f, 681f, 394f, 869f)),
    Part("011", Rect(427f, 678f, 653f, 860f)),
    Part("012", Rect(693f, 687f, 815f, 860f)),
    Part("013", Rect(47f, 909f, 239f, 1061f)),
    Part("014", Rect(270f, 933f, 403f, 1061f)),
    Part("015", Rect(450f, 906f, 650f, 1061f)),
    Part("016", Rect(693f, 957f, 810f, 1061f)),
    Part("017", Rect(33f, 1103f, 410f, 1185f)),
    Part("018", Rect(33f, 1188f, 410f, 1277f)),
    Part("019", Rect(46f, 1286f, 163f, 1453f)),
    Part("020", Rect(179f, 1313f, 304f, 1422f)),
)

enum class PartFn(val label: String) {
    TORCH("ライト"),
    NOTIFY("通知パネル"),
    LOCK("画面オフ"),
    NEWS("ニュース"),
    PLAY("射的場"),
    ALL("アプリ一覧"),
    LOADOUT("装填設定"),
    SETTINGS("ホーム設定"),
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    DEVICE_SETTINGS("端末の設定"),
}

class PartStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("parts", Context.MODE_PRIVATE)

    fun load(): Map<String, String> {
        val raw = p.getString("map", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getString(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun save(map: Map<String, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        p.edit().putString("map", o.toString()).apply()
    }
}

object Torch {
    private var on = false
    fun toggle(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            on = !on
            cm.setTorchMode(id, on)
            true
        } catch (_: Exception) {
            false
        }
    }
}

fun openSystem(ctx: Context, fn: PartFn) {
    val intent = when (fn) {
        PartFn.WIFI -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
        PartFn.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        PartFn.DEVICE_SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        else -> return
    }
    SystemActions.open(ctx, intent)
}

fun describeAssignment(value: String?, byKey: Map<String, AppEntry>): String = when {
    value == null -> "未設定"
    value.startsWith("fn:") -> runCatching { PartFn.valueOf(value.removePrefix("fn:")).label }.getOrDefault("未設定")
    value.startsWith("app:") -> byKey[value.removePrefix("app:")]?.label ?: "未設定"
    else -> "未設定"
}

@Composable
fun PartAssignScreen(
    partId: String,
    current: String?,
    apps: List<AppEntry>,
    byKey: Map<String, AppEntry>,
    sound: GunSound,
    onAssign: (String?) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    var q by remember { mutableStateOf("") }
    val filtered = remember(q, apps) {
        if (q.isBlank()) apps else apps.filter { it.label.contains(q.trim(), ignoreCase = true) }
    }
    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ ホーム", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            if (current != null) {
                Text(
                    "解除", color = Color(0xFFC8CCD2), fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(18.dp))
                        .clickable { sound.play(GunSe.EJECT, view); onAssign(null) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
        Text("No.$partId", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text(describeAssignment(current, byKey), color = Brass, fontSize = 14.sp, fontFamily = DisplayFont, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))

        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item { Text("機能", color = Brass, fontSize = 14.sp, fontFamily = DisplayFont, modifier = Modifier.padding(vertical = 6.dp)) }
            items(PartFn.entries.toList(), key = { "fn_" + it.name }) { fn ->
                val here = current == "fn:" + fn.name
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (here) Color(0xFF1E1A12) else PanelBg)
                        .border(1.dp, if (here) Brass else Line, RoundedCornerShape(14.dp))
                        .clickable { sound.play(GunSe.LOAD, view); onAssign("fn:" + fn.name) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(fn.label, color = Ivory, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (here) Text("●", color = Brass, fontSize = 12.sp)
                }
            }
            item {
                Column(Modifier.padding(top = 14.dp, bottom = 6.dp)) {
                    Text("アプリ", color = Brass, fontSize = 14.sp, fontFamily = DisplayFont, modifier = Modifier.padding(bottom = 8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = q, onValueChange = { q = it }, singleLine = true,
                        placeholder = { Text("名前で探す", color = Muted) },
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Brass, unfocusedBorderColor = Line, cursorColor = Brass,
                            focusedContainerColor = PanelBg, unfocusedContainerColor = PanelBg,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(filtered, key = { "app_" + it.key }) { a ->
                val here = current == "app:" + a.key
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (here) Color(0xFF1E1A12) else PanelBg)
                        .border(1.dp, if (here) Brass else Line, RoundedCornerShape(14.dp))
                        .clickable { sound.play(GunSe.LOAD, view); onAssign("app:" + a.key) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(
                        a.label, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    if (here) Text("●", color = Brass, fontSize = 12.sp)
                }
            }
        }
    }
}
