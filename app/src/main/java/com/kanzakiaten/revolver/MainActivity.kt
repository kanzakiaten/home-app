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

enum class Screen { Home, All, Loadout, Settings, News, Play, PartAssign, GenreReview, GenreFix, WidgetPick, Widgets }

class MainActivity : ComponentActivity() {
    private lateinit var sound: GunSound
    private lateinit var repo: AppRepository
    private var callback: LauncherApps.Callback? = null
    private val screen = mutableStateOf(Screen.Home)
    private val reloadTick = mutableIntStateOf(0)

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
    // ウィジェットを追加する先のページ（追加画面を開いたページ）
    private var widgetTarget = WidgetPage.HOME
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
    }

    override fun onStop() {
        WidgetHub.stopListening()
        super.onStop()
    }

    companion object {
        private const val REQ_BIND = 7101
        private const val REQ_CONFIG = 7102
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
        val prefs = Prefs(this)
        sound = GunSound(this).apply {
            soundOn = prefs.soundOn
            hapticOn = prefs.hapticOn
            loudShot = prefs.loudShot
        }
        repo = AppRepository(this)
        val loadout = Loadout(this)
        val partStore = PartStore(this)
        Genres.load(this)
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
                    LaunchedEffect(tick) {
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
                                        Toast.makeText(this@MainActivity, "設定 →「ダブルタップで画面オフ」を有効にしてください", Toast.LENGTH_SHORT).show()
                                    }
                                    PartFn.NEWS -> screen.value = Screen.News
                                    PartFn.PLAY -> screen.value = Screen.Play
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

                    when (screen.value) {
                        Screen.Home -> {
                            BackHandler {
                                if (level.intValue == 1) setLevel(0)
                            }
                            val items: List<ChamberItem?> = if (lvl == 0) {
                                groups.mapIndexed { g, grp ->
                                    val badge = grp.slots.sumOf { k -> k?.let { byKey[it] }?.let { badges[it.packageName] ?: 0 } ?: 0 }
                                    ChamberItem(grp.name, groupIcons[g], badge)
                                }
                            } else {
                                groups[og].slots.map { k ->
                                    k?.let { byKey[it] }?.let { a -> ChamberItem(a.label, a.icon, badges[a.packageName] ?: 0) }
                                }
                            }
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                            HomeScreen(
                                items = items,
                                sound = sound,
                                onFire = { i, rect ->
                                    if (level.intValue == 0) {
                                        openGroup.intValue = i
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
                                    } else {
                                        loadoutGroup.intValue = openGroup.intValue; loadoutSlot.value = i
                                    }
                                    screen.value = Screen.Loadout
                                },
                                onSelChanged = { s ->
                                    if (level.intValue == 0) groupSel.intValue = s else appSel[openGroup.intValue] = s
                                },
                                onSwipeDown = { SystemActions.expandNotifications(this@MainActivity) },
                                onClock = { SystemActions.openAlarms(this@MainActivity) },
                                onDate = { SystemActions.openCalendar(this@MainActivity) },
                                onDoubleTapEmpty = {
                                    if (!LockService.lock()) {
                                        Toast.makeText(this@MainActivity, "設定 →「ダブルタップで画面オフ」を有効にしてください", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSwipeRight = { screen.value = Screen.News },
                                onSwipeLeft = { widgetEdit.value = false; screen.value = Screen.Widgets },
                                level = lvl,
                                title = if (lvl == 0) "シリンダー選択" else "No.${og + 1}  ${groups[og].name}",
                                hint = if (lvl == 0) "タップで開く ・ 長押しで編集" else "タップで起動 ・ 戻るでシリンダー選択",
                                initialSel = if (lvl == 0) groupSel.intValue else appSel[og],
                                spinToken = spinToken.intValue,
                                consumedToken = consumedToken.intValue,
                                onSpinConsumed = { consumedToken.intValue = it },
                                onBackLevel = { setLevel(0) },
                                shakeEnabled = prefs.shakeOn,
                                gunEnabled = prefs.gunOn,
                                assignedParts = parts.keys,
                                onPartTap = runPart,
                                onPartLong = { id -> editingPart.value = id; screen.value = Screen.PartAssign },
                                widgetLayer = {
                                    WidgetLayer(
                                        sound = sound,
                                        editing = widgetEdit.value,
                                        onEdit = { widgetEdit.value = it },
                                        onAdd = { widgetTarget = WidgetPage.HOME; screen.value = Screen.WidgetPick },
                                        onOpenMagazine = { magOpen.value = true },
                                    )
                                },
                            )
                            if (magOpen.value) MagazineSheet(sound = sound, onClose = { magOpen.value = false })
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
                            apps = apps,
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
                                groups = Loadout.defaults(apps, groups[0].slots)
                                loadout.saveGroups(groups)
                            },
                            sound = sound,
                            onBack = goHome,
                            initialGroup = loadoutGroup.intValue,
                            initialSlot = loadoutSlot.value,
                        )
                        Screen.Settings -> SettingsScreen(
                            prefs = prefs, sound = sound, onBack = goHome,
                            onGenreReview = { screen.value = Screen.GenreReview },
                            onWidgets = { widgetEdit.value = true; screen.value = Screen.Widgets },
                        )
                        Screen.GenreReview -> GenreReviewScreen(
                            apps = apps, sound = sound,
                            onFix = { screen.value = Screen.GenreFix },
                            onBack = { screen.value = Screen.Settings },
                        )
                        Screen.GenreFix -> GenreFixScreen(
                            apps = apps, sound = sound,
                            onApplyToCylinders = {
                                groups = Loadout.defaults(apps, groups[0].slots)
                                loadout.saveGroups(groups)
                                Toast.makeText(this@MainActivity, "シリンダーを振り分け直しました", Toast.LENGTH_SHORT).show()
                            },
                            onBack = { screen.value = Screen.GenreReview },
                        )
                        Screen.News -> NewsScreen(sound = sound, onBack = goHome)
                        Screen.Play -> PlayScreen(sound = sound, onBack = goHome)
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
            }
        }
    }

    // 構えているときは 音量＋ = 撃鉄を起こす、音量− = 撃つ
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val code = event.keyCode
        if (screen.value == Screen.Home && GunControl.active &&
            (code == android.view.KeyEvent.KEYCODE_VOLUME_UP || code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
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
        widgetEdit.value = false
        if (screen.value == Screen.Home) {
            if (level.intValue == 1) setLevel(0)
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
