package com.kanzakiaten.revolver

import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ホームに置いたウィジェットを描く。editing中はドラッグで移動、右下の角でサイズ変更、✕で外す
@Composable
fun WidgetLayer(
    sound: GunSound,
    page: Int = WidgetPage.HOME,
    editing: Boolean,
    onEdit: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onOpenMagazine: () -> Unit,
) {
    val all by WidgetStore.items.collectAsState()
    val items = all.filter { it.page == page }
    val view = LocalView.current
    val density = LocalDensity.current
    BackHandler(enabled = editing) { onEdit(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = maxWidth.value
        val maxH = maxHeight.value
        items.forEach { pw ->
            key(pw.id) {
                var x by remember(pw) { mutableStateOf(pw.x) }
                var y by remember(pw) { mutableStateOf(pw.y) }
                var w by remember(pw) { mutableStateOf(pw.w) }
                var h by remember(pw) { mutableStateOf(pw.h) }
                LaunchedEffect(pw.id, pw.w, pw.h) { WidgetHub.reportSize(pw.id, pw.w, pw.h) }
                val longPress = { sound.play(GunSe.COCK, view); onEdit(true) }
                Box(
                    Modifier
                        .offset(x.dp, y.dp)
                        .size(w.dp, h.dp)
                ) {
                    when (pw.id) {
                        BuiltinWidget.AMMO -> AmmoGauge(sound, onLongPress = longPress, modifier = Modifier.fillMaxSize())
                        BuiltinWidget.MAGAZINE -> MagazineGauge(sound, onOpen = onOpenMagazine, onLongPress = longPress, modifier = Modifier.fillMaxSize())
                        else -> AndroidView(
                            factory = { ctx ->
                                WidgetHub.viewFor(ctx, pw.id)?.also { it.onLongPress = { longPress() } }
                                    ?: android.widget.TextView(ctx).apply {
                                        text = "ウィジェットを読み込めません（長押しで外せます）"
                                        setTextColor(0xFF9AA0A8.toInt())
                                        setOnLongClickListener { longPress(); true }
                                    }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (editing) {
                        // 移動用の枠（中身のタップを止める）
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x33E2BE7A))
                                .border(2.dp, BrassLight, RoundedCornerShape(12.dp))
                                .pointerInput(pw.id) {
                                    detectDragGestures(
                                        onDragEnd = { WidgetStore.update(pw.copy(x = x, y = y, w = w, h = h)) },
                                    ) { change, d ->
                                        change.consume()
                                        x = (x + d.x / density.density).coerceIn(0f, (maxW - w).coerceAtLeast(0f))
                                        y = (y + d.y / density.density).coerceIn(0f, (maxH - h).coerceAtLeast(0f))
                                    }
                                }
                        )
                        // 外す
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(8.dp, (-8).dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2A1410))
                                .border(1.5.dp, Color(0xFFD9483B), CircleShape)
                                .clickable { sound.play(GunSe.EJECT, view); WidgetStore.remove(pw.id) },
                            contentAlignment = Alignment.Center,
                        ) { Text("✕", color = Ivory, fontSize = 13.sp) }
                        // サイズ変更
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .offset(8.dp, 8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Brass)
                                .pointerInput(pw.id) {
                                    detectDragGestures(
                                        onDragEnd = { WidgetStore.update(pw.copy(x = x, y = y, w = w, h = h)) },
                                    ) { change, d ->
                                        change.consume()
                                        w = (w + d.x / density.density).coerceIn(60f, maxW - x)
                                        h = (h + d.y / density.density).coerceIn(36f, maxH - y)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text("⤡", color = Color(0xFF14110B), fontSize = 15.sp) }
                    }
                }
            }
        }

        if (editing) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xF0151920))
                    .border(1.dp, Brass.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditChip("＋ ウィジェット") { sound.play(GunSe.TAP, view); onAdd() }
                EditChip("完了", primary = true) { sound.play(GunSe.LOCK, view); onEdit(false) }
            }
            Text(
                "ドラッグで移動 ・ 右下でサイズ変更",
                color = Ivory, fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE00A0C0F))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun EditChip(label: String, primary: Boolean = false, onClick: () -> Unit) {
    Text(
        label, color = if (primary) Color(0xFF14110B) else Ivory, fontSize = 14.sp, fontFamily = DisplayFont,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (primary) Brass else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    )
}

private class ProviderRow(val info: AppWidgetProviderInfo, val app: String, val label: String, val preview: ImageBitmap?, val wDp: Int, val hDp: Int)

// ウィジェットの選択画面
@Composable
fun WidgetPickerScreen(
    sound: GunSound,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onPickBuiltin: (Int) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    val placed by WidgetStore.items.collectAsState()
    val rows by produceState<List<ProviderRow>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val dens = ctx.resources.displayMetrics.densityDpi
            val d = ctx.resources.displayMetrics.density
            WidgetHub.providers().mapNotNull { info ->
                runCatching {
                    val app = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
                    }.getOrDefault(info.provider.packageName)
                    val dr = info.loadPreviewImage(ctx, dens) ?: info.loadIcon(ctx, dens)
                    val bmp = dr?.let {
                        val iw = it.intrinsicWidth.takeIf { v -> v > 0 } ?: 200
                        val ih = it.intrinsicHeight.takeIf { v -> v > 0 } ?: 200
                        val s = (360f / maxOf(iw, ih)).coerceAtMost(1f)
                        it.toBitmap((iw * s).toInt().coerceAtLeast(1), (ih * s).toInt().coerceAtLeast(1)).asImageBitmap()
                    }
                    ProviderRow(info, app, info.loadLabel(pm), bmp, (info.minWidth / d).toInt(), (info.minHeight / d).toInt())
                }.getOrNull()
            }.sortedWith(compareBy({ it.app }, { it.label }))
        }
    }
    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹ ホーム", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBack() }.padding(10.dp)
            )
        }
        Text("ウィジェット", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text("選ぶとホームに置かれます", color = Brass, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            val free = BuiltinWidget.ALL.filter { id -> placed.none { it.id == id } }
            if (free.isNotEmpty()) {
                item { Header("リボルバー") }
                items(free) { id ->
                    PickRow(BuiltinWidget.label(id), "内蔵", null) { sound.play(GunSe.LOAD, view); onPickBuiltin(id) }
                }
            }
            val list = rows
            if (list == null) {
                item { Text("読み込み中…", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
            } else {
                var last = ""
                list.forEach { r ->
                    if (r.app != last) {
                        last = r.app
                        item(key = "h_${r.app}") { Header(r.app) }
                    }
                    item(key = r.info.provider.flattenToString() + r.info.profile.hashCode()) {
                        PickRow(r.label, "${r.wDp}×${r.hDp}", r.preview) { sound.play(GunSe.LOAD, view); onPick(r.info) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(t: String) {
    Text(t, color = Brass, fontSize = 13.sp, letterSpacing = 1.sp, fontFamily = DisplayFont,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
private fun PickRow(title: String, sub: String, preview: ImageBitmap?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PanelBg)
            .border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(96.dp).heightIn(min = 48.dp, max = 72.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF0E1116)),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) Image(preview, null, contentScale = ContentScale.Fit, modifier = Modifier.padding(4.dp))
            else Text("◎", color = Brass, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = Ivory, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(4.dp))
        Text("›", color = Brass, fontSize = 20.sp)
    }
}

// ホームの右にあるウィジェット専用ページ。背景は無地
@Composable
fun WidgetPageScreen(
    sound: GunSound,
    editing: Boolean,
    onEdit: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onOpenMagazine: () -> Unit,
    onHome: () -> Unit,
    onNext: () -> Unit,
) {
    BackHandler(enabled = !editing, onBack = onHome)
    val view = LocalView.current
    val all by WidgetStore.items.collectAsState()
    val empty = all.none { it.page == WidgetPage.RIGHT }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101318))
            .pointerInput(editing) {
                if (editing) return@pointerInput
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        val min = 80.dp.toPx()
                        if (dx > min) { sound.play(GunSe.TAP, view); onHome() }
                        else if (dx < -min) { sound.play(GunSe.COCK, view); onNext() }
                    },
                ) { _, d -> dx += d }
            }
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "‹ ホーム", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sound.play(GunSe.TAP, view); onHome() }.padding(10.dp)
            )
            Spacer(Modifier.weight(1f))
            if (!editing) {
                Text(
                    "編集", color = Ivory, fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(22.dp))
                        .clickable { sound.play(GunSe.COCK, view); onEdit(true) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (empty && !editing) {
                Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("ウィジェット置き場", color = Ivory, fontSize = 22.sp, fontFamily = DisplayFont)
                    Text(
                        "天気やカレンダーなどを自由に並べられます",
                        color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
                    )
                    Text(
                        "＋ ウィジェットを追加", color = Color(0xFF14110B), fontSize = 15.sp, fontFamily = DisplayFont,
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brass)
                            .clickable { sound.play(GunSe.TAP, view); onAdd() }
                            .padding(horizontal = 22.dp, vertical = 12.dp)
                    )
                }
            }
            WidgetLayer(
                sound = sound,
                page = WidgetPage.RIGHT,
                editing = editing,
                onEdit = onEdit,
                onAdd = onAdd,
                onOpenMagazine = onOpenMagazine,
            )
        }
    }
}
