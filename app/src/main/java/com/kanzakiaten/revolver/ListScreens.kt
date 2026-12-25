package com.kanzakiaten.revolver

import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun TopBar(left: String, onLeft: () -> Unit, right: String?, onRight: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "‹ $left", color = Brass, fontSize = 15.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onLeft).padding(10.dp)
        )
        Spacer(Modifier.weight(1f))
        if (right != null) {
            Text(
                right, color = Ivory, fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(22.dp))
                    .clickable(onClick = onRight)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun SearchField(q: String, onGo: () -> Unit = {}, onQ: (String) -> Unit) {
    OutlinedTextField(
        value = q,
        onValueChange = onQ,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        placeholder = { Text("名前で探す", color = Muted) },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Ivory,
            unfocusedTextColor = Ivory,
            focusedBorderColor = Brass,
            unfocusedBorderColor = Line,
            cursorColor = Brass,
            focusedContainerColor = PanelBg,
            unfocusedContainerColor = PanelBg,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val SEC_OFTEN = -3
private const val SEC_NEW = -2
private const val SEC_PIN = -4
private fun sectionName(g: Int) = when (g) {
    SEC_OFTEN -> "よく使う"
    SEC_NEW -> "新しく入れた"
    SEC_PIN -> "ショートカット"
    else -> Genres.NAMES[g]
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllAppsScreen(
    apps: List<AppEntry>,
    sound: GunSound,
    onLaunch: (AppEntry) -> Unit,
    onBack: () -> Unit,
    onLoadout: () -> Unit,
    badges: Map<String, Int> = emptyMap(),
    onGenre: (AppEntry, Int) -> Unit = { _, _ -> },
    shortcutsFor: (AppEntry) -> List<Pair<String, () -> Unit>> = { emptyList() },
    homeSel: Int = 0,
    onAssign: (AppEntry) -> Unit = {},
    onInfo: (AppEntry) -> Unit = {},
    onUninstall: (AppEntry) -> Unit = {},
    scores: Map<String, Float> = emptyMap(),
    groups: List<Group> = emptyList(),
    onPut: (AppEntry, Int) -> Unit = { _, _ -> },
    onHide: (AppEntry) -> Unit = {},
    onUnpin: (AppEntry) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    var putFor by remember { mutableStateOf<String?>(null) }
    val pullPx = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var genreFor by remember { mutableStateOf<String?>(null) }
    var genreTick by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    var q by remember { mutableStateOf("") }
    val filtered = remember(q, apps) {
        AppSearch.search(apps, q, { it.label }, { scores[it.key] ?: 0f })
    }
    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)).padding(horizontal = 16.dp)
    ) {
        TopBar("ホーム", onBack, "装填設定", onLoadout)
        Text("シリンダー交換", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Text("全アプリ ・ ${apps.size}本", color = Brass, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
        // ジャンルごとのまとまり（検索中は1つにまとめる）
        val sections = remember(filtered, q, genreTick) {
            if (q.isNotBlank()) listOf(-1 to filtered)
            else buildList<Pair<Int, List<AppEntry>>> {
                val often = apps.filter { (scores[it.key] ?: 0f) > 0.2f }.sortedByDescending { scores[it.key] ?: 0f }.take(8)
                if (often.isNotEmpty()) add(SEC_OFTEN to often)
                val since = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000
                val fresh = apps.filter { it.installedAt > since }.sortedByDescending { it.installedAt }.take(8)
                if (fresh.isNotEmpty()) add(SEC_NEW to fresh)
                val pins = apps.filter { it.shortcut != null }
                if (pins.isNotEmpty()) add(SEC_PIN to pins)
                filtered.filter { it.shortcut == null }.groupBy { Genres.of(it) }.toSortedMap().forEach { (g, l) -> add(g to l) }
            }
        }
        val headerIndex = remember(sections) {
            var idx = 0
            sections.associate { (g, list) -> val h = idx; idx += (if (g != -1) 1 else 0) + list.size; g to h }
        }
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        androidx.compose.runtime.LaunchedEffect(q) { gridState.scrollToItem(0) }
        // 一番上でさらに下へ引くとホームに戻る
        val blank = androidx.compose.runtime.rememberUpdatedState(q.isBlank())
        val closeNow = androidx.compose.runtime.rememberUpdatedState(onBack)
        val pull = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                var acc = 0f
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (available.y < 0f) acc = 0f
                    return androidx.compose.ui.geometry.Offset.Zero
                }
                override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                        // 一覧を流している途中のドラッグでは閉じない
                        if (consumed.y != 0f) acc = 0f else if (available.y > 0f) acc += available.y
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }
                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    val go = acc > pullPx && blank.value
                    acc = 0f
                    if (go) { sound.play(GunSe.TAP, view); closeNow.value() }
                    return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }
        LazyVerticalGrid(
            state = gridState,
            // 検索中は一番近い候補を指のすぐ上に出す
            reverseLayout = q.isNotBlank(),
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f).nestedScroll(pull),
        ) {
            sections.forEach { (g, list) ->
            if (g != -1) {
                item(key = "genre_$g", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text(sectionName(g), color = Brass, fontSize = 15.sp, fontFamily = DisplayFont)
                        Box(Modifier.padding(start = 10.dp).weight(1f).height(1.dp).background(Brass.copy(alpha = 0.35f)))
                        Text("${list.size}", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            items(list, key = { "$g:" + it.key }) { a ->
                val cell = "$g:" + a.key
                Box {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = { sound.play(GunSe.SHOT, view); view.postDelayed({ sound.play(GunSe.EJECT) }, 260L); onLaunch(a) },
                            onLongClick = { sound.play(GunSe.TAP, view); menuFor = cell },
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        Image(bitmap = a.icon, contentDescription = a.label, modifier = Modifier.size(60.dp))
                        val count = badges.of(a)
                        if (count > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(BrassLight)
                                    .border(1.dp, Color(0xFF6B4A1C), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(if (count > 99) "99" else "$count", color = Color(0xFF14110B), fontSize = 10.sp, fontFamily = DisplayFont)
                            }
                        }
                    }
                    Text(
                        a.label, color = Color(0xFFC8CCD2), fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuFor == cell,
                    onDismissRequest = { menuFor = null },
                    modifier = Modifier.background(PanelBg),
                ) {
                    if (menuFor == cell) {
                        shortcutsFor(a).forEach { (label, run) ->
                            DropdownMenuItem(
                                text = { Text(label, color = BrassLight) },
                                onClick = { menuFor = null; sound.play(GunSe.SHOT, view); run() },
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = { Text("開いているシリンダーの${homeSel + 1}番に装填", color = Ivory) },
                        onClick = { menuFor = null; sound.play(GunSe.LOAD, view); onAssign(a) },
                    )
                    DropdownMenuItem(
                        text = { Text("ほかのシリンダーに装填", color = Ivory) },
                        onClick = { menuFor = null; putFor = cell },
                    )
                    DropdownMenuItem(
                        text = { Text("ジャンルを変更", color = Ivory) },
                        onClick = { menuFor = null; genreFor = cell },
                    )
                    DropdownMenuItem(
                        text = { Text("アプリ情報", color = Ivory) },
                        onClick = { menuFor = null; onInfo(a) },
                    )
                    if (a.shortcut != null) DropdownMenuItem(
                        text = { Text("ショートカットを外す", color = Color(0xFFE07A6A)) },
                        onClick = { menuFor = null; sound.play(GunSe.EJECT, view); onUnpin(a) },
                    ) else {
                        DropdownMenuItem(
                            text = { Text("一覧から隠す", color = Ivory) },
                            onClick = { menuFor = null; sound.play(GunSe.SWAP, view); onHide(a) },
                        )
                        DropdownMenuItem(
                            text = { Text("アンインストール", color = Color(0xFFE07A6A)) },
                            onClick = { menuFor = null; onUninstall(a) },
                        )
                    }
                }
                DropdownMenu(
                    expanded = putFor == cell,
                    onDismissRequest = { putFor = null },
                    modifier = Modifier.background(PanelBg),
                ) {
                    groups.forEachIndexed { gi, grp ->
                        val n = grp.slots.count { it != null }
                        val inside = a.key in grp.slots
                        DropdownMenuItem(
                            enabled = !inside && n < CHAMBERS,
                            text = {
                                Text(
                                    "${gi + 1}  ${grp.name}  ${if (inside) "装填済み" else "$n/$CHAMBERS"}",
                                    color = if (inside || n >= CHAMBERS) Muted else Ivory,
                                )
                            },
                            onClick = { putFor = null; sound.play(GunSe.LOAD, view); onPut(a, gi) },
                        )
                    }
                }
                DropdownMenu(
                    expanded = genreFor == cell,
                    onDismissRequest = { genreFor = null },
                    modifier = Modifier.background(PanelBg),
                ) {
                    val cur = Genres.of(a)
                    Genres.NAMES.forEachIndexed { gi, name ->
                        DropdownMenuItem(
                            text = { Text(name, color = if (gi == cur) BrassLight else Ivory) },
                            onClick = {
                                genreFor = null
                                sound.play(GunSe.LOAD, view)
                                onGenre(a, gi)
                                genreTick++
                            },
                        )
                    }
                }
                }
            }
            }
        }
        if (q.isBlank()) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                items(sections.size) { si ->
                    val g = sections[si].first
                    Text(
                        sectionName(g), color = Ivory, fontSize = 12.sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PanelBg)
                            .border(1.dp, Line, RoundedCornerShape(16.dp))
                            .clickable {
                                sound.play(GunSe.TICK, view)
                                scope.launch { gridState.animateScrollToItem(headerIndex[g] ?: 0) }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        if (q.isNotBlank()) {
            // 式なら答え、アプリ以外はWebとPlayストアへ
            val answer = remember(q) { Calc.eval(q) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (answer != null) SearchAction("= $answer", true, Modifier.weight(1.4f)) {
                    sound.play(GunSe.LOAD, view)
                    ctx.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("計算", answer.replace(",", "")))
                    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(ctx, "コピーしました", android.widget.Toast.LENGTH_SHORT).show()
                }
                SearchAction("Webで検索", false, Modifier.weight(1f)) { sound.play(GunSe.SHOT, view); SystemActions.webSearch(ctx, q) }
                SearchAction("Playストア", false, Modifier.weight(1f)) { sound.play(GunSe.SHOT, view); SystemActions.storeSearch(ctx, q) }
            }
        }
        Spacer(Modifier.height(8.dp))
        SearchField(q, onGo = {
            if (q.isNotBlank()) {
                sound.play(GunSe.SHOT, view)
                filtered.firstOrNull()?.let { onLaunch(it) } ?: SystemActions.webSearch(ctx, q)
            }
        }) { q = it }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SearchAction(label: String, strong: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (strong) Brass else PanelBg)
            .border(1.dp, if (strong) Brass else Line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (strong) Color(0xFF14110B) else Ivory, fontSize = if (strong) 16.sp else 13.sp,
            fontFamily = if (strong) DisplayFont else BodyFont, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// 隠したアプリ。タップで一覧に戻す
@Composable
fun HiddenScreen(apps: List<AppEntry>, sound: GunSound, onShow: (AppEntry) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp)) {
        TopBar("設定", onBack, null) {}
        Text("隠したアプリ", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont, modifier = Modifier.padding(bottom = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (apps.isEmpty()) item { Text("なし", color = Muted, fontSize = 15.sp) }
            items(apps, key = { it.key }) { a ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PanelBg).border(1.dp, Line, RoundedCornerShape(14.dp))
                        .clickable { sound.play(GunSe.LOAD, view); onShow(a) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(a.label, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                    Text("一覧に戻す", color = Brass, fontSize = 12.sp, fontFamily = DisplayFont)
                }
            }
        }
    }
}

@Composable
fun LoadoutScreen(
    apps: List<AppEntry>,
    byKey: Map<String, AppEntry>,
    groups: List<Group>,
    onChange: (Int, List<String?>) -> Unit,
    onRename: (Int, String) -> Unit,
    onAutoSort: () -> Unit = {},
    onRestore: (List<Group>) -> Unit = {},
    sound: GunSound,
    onBack: () -> Unit,
    initialGroup: Int = 0,
    initialSlot: Int? = null,
) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    var group by remember { mutableIntStateOf(initialGroup) }
    val slots = groups.getOrNull(group)?.slots ?: List(CHAMBERS) { null }
    var selSlot by remember {
        mutableIntStateOf(initialSlot ?: slots.indexOfFirst { it == null }.let { if (it < 0) 0 else it })
    }
    // 直前の並びを覚えておき、間違えても戻せるようにする
    val history = remember { androidx.compose.runtime.mutableStateListOf<List<Group>>() }
    fun remember1() { history.add(groups); if (history.size > 20) history.removeAt(0) }
    fun change(g: Int, n: List<String?>) { remember1(); onChange(g, n) }
    var renaming by remember { mutableStateOf(false) }
    var nameDraft by remember(group) { mutableStateOf(groups.getOrNull(group)?.name ?: "") }
    var q by remember { mutableStateOf("") }
    val filtered = remember(q, apps) {
        AppSearch.search(apps, q, { it.label })
    }
    Column(
        Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)).padding(horizontal = 16.dp)
    ) {
        TopBar("戻る", onBack, "完了", onBack)
        Text("装填設定", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Spacer(Modifier.height(10.dp))

        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        ) {
            items(groups.size) { g ->
                val on = g == group
                Text(
                    "${g + 1} ${groups[g].name}", color = if (on) Color(0xFF14110B) else Ivory, fontSize = 12.sp,
                    fontFamily = DisplayFont,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp))
                        .background(if (on) Brass else PanelBg)
                        .border(1.dp, if (on) Brass else Line, RoundedCornerShape(16.dp))
                        .clickable { if (!on) { group = g; selSlot = 0; renaming = false; sound.play(GunSe.SWAP, view) } }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
        if (renaming) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Box(Modifier.weight(1f)) {
                    SearchField(nameDraft, onGo = { onRename(group, nameDraft.trim()); renaming = false }) { nameDraft = it.take(12) }
                }
                Text(
                    "決定", color = Color(0xFF14110B), fontSize = 13.sp, fontFamily = DisplayFont,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(12.dp)).background(Brass)
                        .clickable { onRename(group, nameDraft.trim()); renaming = false }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "名前変更", color = Brass, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { nameDraft = groups.getOrNull(group)?.name ?: ""; renaming = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                )
                Text(
                    "自動振り分け", color = Brass, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { sound.play(GunSe.SWAP, view); remember1(); onAutoSort() }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                )
                // シリンダーの並び順
                for ((label, d) in listOf("前へ" to -1, "後ろへ" to 1)) {
                    val to = group + d
                    if (to in groups.indices) Text(
                        label, color = Brass, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable {
                                sound.play(GunSe.TICK, view)
                                remember1()
                                onRestore(groups.toMutableList().also { val t = it[to]; it[to] = it[group]; it[group] = t })
                                group = to
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    Text(
                        "元に戻す", color = Color(0xFF14110B), fontSize = 12.sp, fontFamily = DisplayFont,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Brass)
                            .clickable { sound.play(GunSe.EJECT, view); onRestore(history.removeAt(history.size - 1)) }
                            .padding(vertical = 5.dp, horizontal = 12.dp)
                    )
                }
            }
        }

        // 長押ししてそのまま動かすと場所を入れ替えられる
        var dragFrom by remember(group) { mutableIntStateOf(-1) }
        var dragPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        val slotsNow = androidx.compose.runtime.rememberUpdatedState(slots)
        val changeNow = androidx.compose.runtime.rememberUpdatedState { n: List<String?> -> change(group, n) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        Box(
            Modifier.pointerInput(group) {
                fun at(p: androidx.compose.ui.geometry.Offset): Int {
                    val c = (p.x / (size.width / 5f)).toInt().coerceIn(0, 4)
                    val r = (p.y / (size.height / 2f)).toInt().coerceIn(0, 1)
                    return r * 5 + c
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { p ->
                        val i = at(p)
                        if (slotsNow.value.getOrNull(i) != null) {
                            dragFrom = i; dragPos = p
                            sound.play(GunSe.COCK, view)
                        }
                    },
                    onDragCancel = { dragFrom = -1 },
                    onDragEnd = {
                        val from = dragFrom
                        val to = at(dragPos)
                        dragFrom = -1
                        if (from >= 0 && to != from) {
                            val n = slotsNow.value.toMutableList()
                            val t = n[to]; n[to] = n[from]; n[from] = t
                            changeNow.value(n)
                            selSlot = to
                            sound.play(GunSe.LOAD, view)
                        }
                    },
                ) { c, d -> c.consume(); dragPos += d }
            }
        ) {
        Column {
        for (row in 0..1) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (c in 0..4) {
                    val i = row * 5 + c
                    val app = slots.getOrNull(i)?.let { byKey[it] }
                    val on = i == selSlot
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0D10))
                            .border(if (on) 3.dp else 1.dp, if (on) BrassLight else Color(0xFF3A3F47), CircleShape)
                            .clickable { selSlot = i; sound.play(GunSe.TAP, view) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (app != null && i != dragFrom) {
                            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.fillMaxSize())
                        } else {
                            Text("${i + 1}", color = Muted, fontSize = 16.sp, fontFamily = DisplayFont)
                        }
                    }
                }
            }
        }
        }
        val held = slots.getOrNull(dragFrom)?.let { byKey[it] }
        if (held != null) {
            val half = with(density) { 35.dp.toPx() }
            Image(
                bitmap = held.icon, contentDescription = null,
                modifier = Modifier.size(70.dp).graphicsLayer {
                    translationX = dragPos.x - half
                    translationY = dragPos.y - half
                },
            )
        }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cur = slots.getOrNull(selSlot)?.let { byKey[it] }
            Text(
                "${selSlot + 1}番 薬室：${cur?.label ?: "空"}", color = Ivory, fontSize = 15.sp, fontFamily = DisplayFont,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                "空にする", color = Color(0xFFC8CCD2), fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(18.dp))
                    .clickable {
                        val n = slots.toMutableList(); n[selSlot] = null; change(group, n)
                        sound.play(GunSe.EJECT, view)
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        SearchField(q) { q = it }

        LazyColumn(
            Modifier.weight(1f).padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(filtered, key = { it.key }) { a ->
                val at = slots.indexOf(a.key)
                val elsewhere = if (at < 0) groups.indexOfFirst { a.key in it.slots } else -1
                val here = at == selSlot
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (here) Color(0xFF1E1A12) else PanelBg)
                        .border(1.dp, if (here) Brass else Line, RoundedCornerShape(14.dp))
                        .clickable {
                            val n = slots.toMutableList()
                            if (at >= 0) n[at] = null
                            n[selSlot] = a.key
                            change(group, n)
                            sound.play(GunSe.LOAD, view)
                            val next = (1..CHAMBERS).map { (selSlot + it) % CHAMBERS }.firstOrNull { n[it] == null }
                            if (next != null) selSlot = next
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(
                        a.label, color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(
                        if (at >= 0) "${at + 1}番" else if (elsewhere >= 0) "No.${elsewhere + 1}" else "装填",
                        color = if (at >= 0) Color(0xFF14110B) else Brass,
                        fontSize = 12.sp, fontFamily = DisplayFont,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (at >= 0) Brass else Color.Transparent)
                            .border(1.dp, Brass, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
