package com.kanzakiaten.revolver

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer

enum class Screen { Home, All, Loadout, Settings, News, Play, PartAssign, GenreReview, GenreFix, WidgetPick, Widgets, Locker, HiddenApps }

// 左右のページは横からすべり込ませる。前の画面は残さず、すぐ消す
private fun pageX(s: Screen): Int? = when (s) {
    Screen.News -> -1
    Screen.Home -> 0
    Screen.Widgets -> 1
    Screen.Play -> 2
    else -> null
}

@androidx.compose.runtime.Composable
private fun PageSlide(s: Screen, content: @androidx.compose.runtime.Composable () -> Unit) {
    val prev = remember { arrayOf(s) }
    val anim = remember(s) {
        val a = pageX(prev[0])
        val b = pageX(s)
        val from = when {
            prev[0] == s -> 0f to 0f
            a != null && b != null -> (if (b > a) 1f else -1f) to 0f
            b == null -> 0f to 0.06f // 一覧・設定は下から少し浮き上がる
            else -> 0f to 0f
        }
        prev[0] = s
        from to androidx.compose.animation.core.Animatable(if (from == 0f to 0f) 0f else 1f)
    }
    LaunchedEffect(anim) {
        anim.second.animateTo(0f, androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer {
            translationX = size.width * anim.first.first * anim.second.value
            translationY = size.height * anim.first.second * anim.second.value
        }
    ) { content() }
}

class MainActivity : ComponentActivity() {
    private lateinit var sound: GunSound
    private lateinit var prefs: Prefs
    private lateinit var repo: AppRepository
    private var callback: LauncherApps.Callback? = null
    private val screen = mutableStateOf(Screen.Home)
    private val reloadTick = mutableIntStateOf(0)
    private val resumeTick = mutableIntStateOf(0)

    // 0 = シリンダー選択(グループ), 1 = グループの中のアプリ
    private val level = mutableIntStateOf(0)
    private val openGroup = mutableIntStateOf(0)
    private val groupSel = mutableIntStateOf(0)
    private val appSel = mutableStateListOf(*Array(GROUPS) { 0 })
    private val spinToken = mutableIntStateOf(0)
    private val consumedToken = mutableIntStateOf(0)
    private val loadoutGroup = mutableIntStateOf(0)
    private val loadoutSlot = mutableStateOf<Int?>(null)
    private val editingPart = mutableStateOf("001")
    private val widgetEdit = mutableStateOf(false)
    private val magOpen = mutableStateOf(false)
    private data class SheetTarget(val app: AppEntry, val group: Int, val slot: Int)
    private val sheet = mutableStateOf<SheetTarget?>(null)
    // ウィジェットを追加する先のページ（追加画面を開いたページ）
    private var widgetTarget = WidgetPage.RIGHT
    private fun pageScreen(page: Int) = if (page == WidgetPage.RIGHT) Screen.Widgets else Screen.Home
    private var pendingWidget: Pair<Int, android.appwidget.AppWidgetProviderInfo>? = null

    // ウィジェットを置く: ID確保 → 許可 → 設定画面(あれば) → ホームに配置
    private fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        val id = WidgetHub.host().allocateAppWidgetId()
        pendingWidget = id to info
        val allowed = runCatching {
            WidgetHub.manager().bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        }.getOrDefault(false)
        if (allowed) {
            configureOrPlace()
        } else {
            val i = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            @Suppress("DEPRECATION")
            runCatching { startActivityForResult(i, REQ_BIND) }.onFailure { cancelPending() }
        }
    }

    private fun configureOrPlace() {
        val (id, info) = pendingWidget ?: return
        val optional = android.os.Build.VERSION.SDK_INT >= 31 &&
            (info.widgetFeatures and android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (info.configure != null && !optional) {
            val ok = runCatching {
                WidgetHub.host().startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null)
            }.isSuccess
            if (ok) return
        }
        placePending()
    }

    private fun placePending() {
        val (id, info) = pendingWidget ?: return
        pendingWidget = null
        val d = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels / d
        val w = (info.minWidth / d).coerceIn(110f, screenW - 32f)
        val h = (info.minHeight / d).coerceIn(48f, 360f)
        val page = widgetTarget
        WidgetStore.add(PlacedWidget(id, 16f, WidgetStore.nextY(page, if (page == WidgetPage.HOME) 300f else 16f), w, h, page))
        screen.value = pageScreen(page)
        widgetEdit.value = true
    }

    private fun cancelPending() {
        pendingWidget?.let { (id, _) -> WidgetHub.delete(id) }
        pendingWidget = null
        Toast.makeText(this, "ウィジェットを置けませんでした", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_BIND -> if (resultCode == RESULT_OK) configureOrPlace() else cancelPending()
            REQ_CONFIG -> if (resultCode == RESULT_OK) placePending() else cancelPending()
        }
    }

    override fun onStart() {
        super.onStart()
        WidgetHub.startListening()
        NowPlaying.start(this)
        QuickDraw.homeVisible = true
        QuickDraw.sync(this)
    }

    override fun onResume() {
        super.onResume()
        Usage.refresh()
        resumeTick.intValue++
        Progress.flush()
    }

    override fun onStop() {
        WidgetHub.stopListening()
        NowPlaying.stop()
        QuickDraw.homeVisible = false
        QuickDraw.sync(this)
        super.onStop()
    }

    companion object {
        private const val REQ_BIND = 7101
        private const val REQ_CONFIG = 7102
    }

    // ホームボタンで戻る場所。「メインから始める」がオンならメインのシリンダー、オフならシリンダー選択
    private fun goStart() {
        if (prefs.startMain) {
            if (level.intValue == 1 && openGroup.intValue == 0) return
            openGroup.intValue = 0
            groupSel.intValue = 0
            level.intValue = 1
            spinToken.intValue = spinToken.intValue + 1
        } else setLevel(0)
    }

    private fun setLevel(l: Int) {
        if (level.intValue != l) {
            level.intValue = l
            spinToken.intValue = spinToken.intValue + 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = Prefs(this)
        if (prefs.startMain) level.intValue = 1
        sound = GunSound(this).apply {
            soundOn = prefs.soundOn
            hapticOn = prefs.hapticOn
            loudShot = prefs.loudShot
        }
        repo = AppRepository(this)
        val loadout = Loadout(this)
        val partStore = PartStore(this)
        Genres.load(this)
        Usage.init(this)
        Hidden.init(this)
        Progress.init(this)
        Progress.enabled = prefs.rewards
        WidgetStore.init(this)
        WidgetHub.init(this)
        WidgetHub.cleanup(WidgetStore.items.value.map { it.id }.filter { it > 0 }.toSet())
        callback = repo.registerChanges { reloadTick.intValue = reloadTick.intValue + 1 }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Brass, background = Bg, surface = Bg)) {
                CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = BodyFont)) {
                    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
                    var groups by remember { mutableStateOf(List(GROUPS) { g -> Group(Loadout.DEFAULT_NAMES[g], List(CHAMBERS) { null }) }) }
                    val tick = reloadTick.intValue
                    val pinTick by Pins.tick.collectAsState()
                    LaunchedEffect(tick, pinTick) {
                        val list = repo.load()
                        apps = list
                        val saved = loadout.loadGroups()
                        groups = when {
                            saved == null -> Loadout.defaults(list, loadout.legacySlots()).also { loadout.saveGroups(it); loadout.markRegrouped() }
                            loadout.needsRegroup() -> Loadout.defaults(list, saved[0].slots).also { loadout.saveGroups(it); loadout.markRegrouped() }
                            else -> saved
                        }
                    }
                    val byKey = remember(apps) { apps.associateBy { it.key } }
                    var parts by remember { mutableStateOf(partStore.load()) }
                    val runPart: (String) -> Unit = { id ->
                        val v = parts[id]
                        when {
                            v == null -> sound.play(GunSe.TICK, window.decorView)
                            v.startsWith("app:") -> byKey[v.removePrefix("app:")]?.let { a ->
                                sound.play(GunSe.SHOT, window.decorView)
                                window.decorView.postDelayed({ sound.play(GunSe.EJECT) }, 260L)
                                repo.launch(a)
                            } ?: sound.play(GunSe.DRY, window.decorView)
                            v.startsWith("fn:") -> {
                                val fn = runCatching { PartFn.valueOf(v.removePrefix("fn:")) }.getOrNull()
                                sound.play(GunSe.COCK, window.decorView)
                                when (fn) {
                                    PartFn.TORCH -> Torch.toggle(this@MainActivity)
                                    PartFn.NOTIFY -> SystemActions.expandNotifications(this@MainActivity)
                                    PartFn.LOCK -> if (!LockService.lock()) {
                                        Toast.makeText(this@MainActivity, "設定の「ダブルタップで画面オフ」がオフです", Toast.LENGTH_SHORT).show()
                                    }
                                    PartFn.NEWS -> screen.value = Screen.News
                                    PartFn.PLAY -> screen.value = Screen.Play
                                    PartFn.LOCKER -> screen.value = Screen.Locker
                                    PartFn.ALL -> screen.value = Screen.All
                                    PartFn.LOADOUT -> { loadoutSlot.value = null; screen.value = Screen.Loadout }
                                    PartFn.SETTINGS -> screen.value = Screen.Settings
                                    PartFn.WIFI, PartFn.BLUETOOTH, PartFn.DEVICE_SETTINGS -> openSystem(this@MainActivity, fn)
                                    null -> {}
                                }
                            }
                        }
                    }
                    val badges by BadgeStore.counts.collectAsState()
                    val groupIcons = remember(groups, byKey) {
                        groups.map { g -> repo.groupIcon(g.slots.mapNotNull { k -> k?.let { byKey[it] } }) }
                    }
                    val updateGroup: (Int, List<String?>) -> Unit = { g, slots ->
                        groups = groups.toMutableList().also { it[g] = it[g].copy(slots = slots) }
                        loadout.saveGroups(groups)
                    }
                    val renameGroup: (Int, String) -> Unit = { g, name ->
                        if (name.isNotBlank()) {
                            groups = groups.toMutableList().also { it[g] = it[g].copy(name = name) }
                            loadout.saveGroups(groups)
                        }
                    }
                    val goHome = { screen.value = Screen.Home }
                    val lvl = level.intValue
                    val og = openGroup.intValue

                    val scores by Usage.scores.collectAsState()
                    val nowScores by Usage.nowScores.collectAsState()
                    val hidden by Hidden.keys.collectAsState()
                    val visible = remember(apps, hidden) { apps.filter { it.key !in hidden } }
                    // 固定したショートカットを、選んだシリンダーの空き薬室へ入れる
                    val pins by Pins.pending.collectAsState()
                    LaunchedEffect(pins, byKey) {
                        val ready = pins.filter { it.first in byKey }
                        if (ready.isNotEmpty()) {
                            Pins.pending.value = pins - ready.toSet()
                            for ((key, g) in ready) {
                                val slots = groups[g].slots
                                val at = slots.indexOfFirst { it == null }
                                if (key !in slots && at >= 0) updateGroup(g, slots.toMutableList().also { it[at] = key })
                            }
                        }
                    }
                    var nextUp by remember { mutableStateOf(NextUp()) }
                    val rt = resumeTick.intValue
                    LaunchedEffect(rt, screen.value == Screen.Home) {
                        if (screen.value == Screen.Home) while (true) {
                            nextUp = NextUpLoader.load(this@MainActivity, prefs.showEvent)
                            kotlinx.coroutines.delay(60_000L)
                        }
                    }
                    // メインのシリンダーを開かなくても使えるように、よく使う4つをホームに出す
                    val often = remember(nowScores, byKey, hidden) {
                        nowScores.entries.filter { it.key !in hidden }.filter { it.value > 0.2f }.sortedByDescending { it.value }
                            .mapNotNull { byKey[it.key] }.take(4)
                    }
                    // 金弾を隠す。拾ったら次の場所へ
                    val stats by Progress.state.collectAsState()
                    LaunchedEffect(groups, byKey, stats.day, stats.goldToday) {
                        if (byKey.isNotEmpty()) Progress.placeGold(groups) { it in byKey }
                    }
                    PageSlide(screen.value) {
                    when (screen.value) {
                        Screen.Home -> {
                            BackHandler {
                                if (level.intValue == 1) setLevel(0)
                            }
                            val items: List<ChamberItem?> = if (lvl == 0) {
                                groups.mapIndexed { g, grp ->
                                    val badge = grp.slots.sumOf { k -> k?.let { byKey[it] }?.let { badges.of(it) } ?: 0 }
                                    ChamberItem(grp.name, groupIcons[g], badge)
                                }
                            } else {
                                groups[og].slots.map { k ->
                                    k?.let { byKey[it] }?.let { a -> ChamberItem(a.label, a.icon, badges.of(a)) }
                                }
                            }
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                            HomeScreen(
                                items = items,
                                sound = sound,
                                onFire = { i, rect ->
                                    if (level.intValue == 0) {
                                        groupSel.intValue = i
                                        openGroup.intValue = i
                                        Progress.opened(i)
                                        setLevel(1)
                                    } else {
                                        groups[openGroup.intValue].slots.getOrNull(i)?.let { byKey[it] }?.let { a ->
                                            window.decorView.postDelayed({ sound.play(GunSe.EJECT) }, 260L)
                                            repo.launch(a, window.decorView, rect)
                                        }
                                    }
                                },
                                onOpenAll = { screen.value = Screen.All },
                                onOpenLoadout = {
                                    loadoutGroup.intValue = if (level.intValue == 1) openGroup.intValue else groupSel.intValue
                                    loadoutSlot.value = null
                                    screen.value = Screen.Loadout
                                },
                                onOpenSettings = { screen.value = Screen.Settings },
                                onEditSlot = { i ->
                                    if (level.intValue == 0) {
                                        loadoutGroup.intValue = i; loadoutSlot.value = null
                                        screen.value = Screen.Loadout
                                    } else {
                                        val a = groups[openGroup.intValue].slots.getOrNull(i)?.let { byKey[it] }
                                        if (a != null) sheet.value = SheetTarget(a, openGroup.intValue, i)
                                        else {
                                            loadoutGroup.intValue = openGroup.intValue; loadoutSlot.value = i
                                            screen.value = Screen.Loadout
                                        }
                                    }
                                },
                                onSelChanged = { s ->
                                    if (level.intValue == 0) groupSel.intValue = s else appSel[openGroup.intValue] = s
                                },
                                onSwipeDown = { SystemActions.expandNotifications(this@MainActivity) },
                                onClock = { SystemActions.openAlarms(this@MainActivity) },
                                onDate = { SystemActions.openCalendar(this@MainActivity) },
                                onDoubleTapEmpty = { LockService.lock() },
                                onSwipeRight = { screen.value = Screen.News },
                                onSwipeLeft = { widgetEdit.value = false; screen.value = Screen.Widgets },
                                level = lvl,
                                title = if (lvl == 0) "シリンダー選択" else "${og + 1} ${groups[og].name}",
                                hint = if (lvl == 0) "タップで開く ・ 長押しで編集" else "タップで起動 ・ 戻るでシリンダー選択",
                                initialSel = { if (level.intValue == 0) groupSel.intValue else appSel[openGroup.intValue] },
                                spinToken = spinToken.intValue,
                                consumedToken = consumedToken.intValue,
                                onSpinConsumed = { consumedToken.intValue = it },
                                onBackLevel = { setLevel(0) },
                                oneTap = prefs.oneTap,
                                rewards = prefs.rewards,
                                nextUp = nextUp,
                                onCycle = { d ->
                                    // 空のシリンダーは飛ばして隣へ
                                    val to = (1 until GROUPS).map { ((openGroup.intValue + d * it) % GROUPS + GROUPS) % GROUPS }
                                        .firstOrNull { g -> groups[g].slots.any { it != null } }
                                    if (to != null) {
                                        openGroup.intValue = to
                                        groupSel.intValue = to
                                        Progress.opened(to)
                                        spinToken.intValue++
                                    }
                                },
                                mediaIcon = { p -> apps.firstOrNull { it.packageName == p && it.shortcut == null }?.icon },
                                onOpenMedia = { p -> apps.firstOrNull { it.packageName == p && it.shortcut == null }?.let { repo.launch(it) } },
                                gold = when {
                                    !prefs.rewards || stats.goldKey.isEmpty() || stats.goldToday >= Progress.GOLD_PER_DAY -> -1
                                    lvl == 0 -> stats.goldGroup
                                    og == stats.goldGroup -> groups[og].slots.indexOf(stats.goldKey)
                                    else -> -1
                                },
                                onGold = { Progress.takeGold() },
                                onBigSpin = { Progress.bump("spin") },
                                onLocker = { screen.value = Screen.Locker },
                                often = often,
                                onOften = { a ->
                                    window.decorView.postDelayed({ sound.play(GunSe.EJECT) }, 260L)
                                    repo.launch(a)
                                },
                                onOftenLong = { a ->
                                    val g = groups.indexOfFirst { a.key in it.slots }
                                    sheet.value = SheetTarget(a, g, if (g >= 0) groups[g].slots.indexOf(a.key) else -1)
                                },
                                badges = badges,
                                shakeEnabled = prefs.shakeOn,
                                gunEnabled = prefs.gunOn,
                                autoGun = prefs.autoGun,
                                assignedParts = parts.keys,
                                onPartTap = runPart,
                                onPartLong = { id -> editingPart.value = id; screen.value = Screen.PartAssign },
                            )
                            if (magOpen.value) MagazineSheet(sound = sound, onClose = { magOpen.value = false })
                            sheet.value?.let { t ->
                                AppSheet(
                                    app = t.app,
                                    sound = sound,
                                    shortcuts = remember(t) {
                                        repo.shortcuts(t.app).map { s -> (s.shortLabel?.toString() ?: "") to { repo.startShortcut(s) } }
                                    },
                                    onPin = { i ->
                                        // 今のシリンダーに空きがなければ、空いている別のシリンダーへ
                                        val first = if (t.group >= 0) t.group else openGroup.intValue
                                        val g = (listOf(first) + groups.indices).firstOrNull { x -> groups[x].slots.any { it == null } } ?: -1
                                        val key = repo.shortcuts(t.app).getOrNull(i)?.let { repo.pin(it) }
                                        if (key != null) {
                                            Pins.added(key, g)
                                            Toast.makeText(this@MainActivity, if (g >= 0) "「${groups[g].name}」に装填しました" else "アプリ一覧に入れました", Toast.LENGTH_SHORT).show()
                                        } else Toast.makeText(this@MainActivity, "装填できませんでした", Toast.LENGTH_SHORT).show()
                                    },
                                    placed = t.slot >= 0,
                                    onSwap = {
                                        loadoutGroup.intValue = t.group; loadoutSlot.value = t.slot
                                        screen.value = Screen.Loadout
                                    },
                                    onClear = { updateGroup(t.group, groups[t.group].slots.toMutableList().also { it[t.slot] = null }) },
                                    onInfo = { repo.showInfo(t.app) },
                                    onClose = { sheet.value = null },
                                )
                            }
                            }
                        }
                        Screen.Widgets -> androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                            WidgetPageScreen(
                                sound = sound,
                                editing = widgetEdit.value,
                                onEdit = { widgetEdit.value = it },
                                onAdd = { widgetTarget = WidgetPage.RIGHT; screen.value = Screen.WidgetPick },
                                onOpenMagazine = { magOpen.value = true },
                                onHome = { widgetEdit.value = false; screen.value = Screen.Home },
                                onNext = { widgetEdit.value = false; screen.value = Screen.Play },
                            )
                            if (magOpen.value) MagazineSheet(sound = sound, onClose = { magOpen.value = false })
                        }
                        Screen.WidgetPick -> WidgetPickerScreen(
                            sound = sound,
                            onPick = { info -> addWidget(info) },
                            onPickBuiltin = { id ->
                                val (w, h) = BuiltinWidget.defaultSize(id)
                                val page = widgetTarget
                                WidgetStore.add(PlacedWidget(id, 20f, WidgetStore.nextY(page, if (page == WidgetPage.HOME) 300f else 16f), w, h, page))
                                widgetEdit.value = true
                                screen.value = pageScreen(page)
                            },
                            onBack = { screen.value = pageScreen(widgetTarget) },
                        )
                        Screen.All -> AllAppsScreen(
                            apps = visible,
                            sound = sound,
                            onLaunch = { repo.launch(it) },
                            onBack = goHome,
                            onLoadout = { loadoutSlot.value = null; screen.value = Screen.Loadout },
                            homeSel = appSel[og],
                            onAssign = { a ->
                                val g = og
                                val n = groups[g].slots.toMutableList()
                                val at = n.indexOf(a.key)
                                if (at >= 0) n[at] = null
                                n[appSel[g]] = a.key
                                updateGroup(g, n)
                            },
                            scores = scores,
                            groups = groups,
                            onPut = { a, g ->
                                val at = groups[g].slots.indexOfFirst { it == null }
                                if (at >= 0) updateGroup(g, groups[g].slots.toMutableList().also { it[at] = a.key })
                            },
                            onHide = { Hidden.set(this@MainActivity, it.key, true) },
                            onUnpin = { repo.unpin(it); Pins.tick.value++ },
                            onInfo = { repo.showInfo(it) },
                            onUninstall = { SystemActions.uninstall(this@MainActivity, it.packageName) },
                            badges = badges,
                            onGenre = { a, g -> Genres.set(this@MainActivity, a.key, g); apps = apps.toList() },
                            shortcutsFor = { a -> repo.shortcuts(a).map { s -> (s.shortLabel?.toString() ?: "") to { repo.startShortcut(s) } } },
                        )
                        Screen.Loadout -> LoadoutScreen(
                            apps = apps,
                            byKey = byKey,
                            groups = groups,
                            onChange = updateGroup,
                            onRename = renameGroup,
                            onAutoSort = {
                                groups = Loadout.resort(apps, groups)
                                loadout.saveGroups(groups)
                            },
                            onRestore = { groups = it; loadout.saveGroups(it) },
                            sound = sound,
                            onBack = goHome,
                            initialGroup = loadoutGroup.intValue,
                            initialSlot = loadoutSlot.value,
                        )
                        Screen.Settings -> SettingsScreen(
                            prefs = prefs, sound = sound, onBack = goHome,
                            onGenreReview = { screen.value = Screen.GenreReview },
                            onHidden = { screen.value = Screen.HiddenApps },
                            onRestored = { recreate() },
                            onWidgets = { widgetEdit.value = true; screen.value = Screen.Widgets },
                        )
                        Screen.HiddenApps -> HiddenScreen(
                            apps = apps.filter { it.key in hidden }, sound = sound,
                            onShow = { Hidden.set(this@MainActivity, it.key, false) },
                            onBack = { screen.value = Screen.Settings },
                        )
                        Screen.GenreReview -> GenreReviewScreen(
                            apps = visible.filter { it.shortcut == null }, sound = sound,
                            onFix = { screen.value = Screen.GenreFix },
                            onBack = { screen.value = Screen.Settings },
                        )
                        Screen.GenreFix -> GenreFixScreen(
                            apps = visible.filter { it.shortcut == null }, sound = sound,
                            onApplyToCylinders = {
                                groups = Loadout.resort(apps, groups)
                                loadout.saveGroups(groups)
                                Toast.makeText(this@MainActivity, "シリンダーを振り分け直しました", Toast.LENGTH_SHORT).show()
                            },
                            onBack = { screen.value = Screen.GenreReview },
                        )
                        Screen.News -> NewsScreen(sound = sound, onBack = goHome)
                        Screen.Play -> RangeScreen(sound = sound, prefs = prefs, onBack = goHome)
                        Screen.Locker -> LockerScreen(sound = sound, onPlay = { screen.value = Screen.Play }, onBack = goHome)
                        Screen.PartAssign -> PartAssignScreen(
                            partId = editingPart.value,
                            current = parts[editingPart.value],
                            apps = apps,
                            byKey = byKey,
                            sound = sound,
                            onAssign = { v ->
                                parts = parts.toMutableMap().also { m -> if (v == null) m.remove(editingPart.value) else m[editingPart.value] = v }
                                partStore.save(parts)
                                goHome()
                            },
                            onBack = goHome,
                        )
                    }
                    }
                    if (screen.value == Screen.Home || screen.value == Screen.Locker) RewardLayer(sound)
                }
            }
        }
    }

    // 構えているときは 音量＋ = 撃鉄を起こす、音量− = 撃つ
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val code = event.keyCode
        if (screen.value == Screen.Home && GunControl.active &&
            (code == android.view.KeyEvent.KEYCODE_VOLUME_UP || code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (GunControl.auto && code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
                if (event.action == android.view.KeyEvent.ACTION_UP) GunControl.onAuto?.invoke(false)
                else if (event.repeatCount == 0) GunControl.onAuto?.invoke(true)
                return true
            }
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP) GunControl.onCock?.invoke() else GunControl.onFire?.invoke()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        magOpen.value = false
        sheet.value = null
        widgetEdit.value = false
        if (screen.value == Screen.Home) {
            goStart()
        } else {
            screen.value = Screen.Home
        }
    }

    override fun onDestroy() {
        callback?.let { repo.unregister(it) }
        sound.release()
        super.onDestroy()
    }
}
