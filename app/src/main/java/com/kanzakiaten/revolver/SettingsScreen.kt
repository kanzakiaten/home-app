package com.kanzakiaten.revolver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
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
fun SettingsScreen(prefs: Prefs, sound: GunSound, onBack: () -> Unit, onGenreReview: () -> Unit = {}, onWidgets: () -> Unit = {}, onHidden: () -> Unit = {}, onRestored: () -> Unit = {}) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    var soundOn by remember { mutableStateOf(prefs.soundOn) }
    var hapticOn by remember { mutableStateOf(prefs.hapticOn) }
    var loud by remember { mutableStateOf(prefs.loudShot) }
    var shake by remember { mutableStateOf(prefs.shakeOn) }
    var startMain by remember { mutableStateOf(prefs.startMain) }
    // 端末側の設定がオンかどうか。設定画面から戻ってきたら調べ直す
    var badgeOn by remember { mutableStateOf(isBadgeOn(ctx)) }
    var comments by remember { mutableStateOf(prefs.comments) }
    var commentBody by remember { mutableStateOf(prefs.commentBody) }
    var commentSize by remember { mutableStateOf(prefs.commentSize) }
    var commentPlace by remember { mutableStateOf(prefs.commentPlace) }
    var popupList by remember { mutableStateOf(false) }
    var autoGun by remember { mutableStateOf(prefs.autoGun) }
    var askLock by remember { mutableStateOf(false) }
    var overlayOn by remember { mutableStateOf(QuickDraw.allowed(ctx)) }
    var lockOn by remember { mutableStateOf(isLockOn(ctx)) }
    var homeOn by remember { mutableStateOf(isHomeDefault(ctx)) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val ob = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                overlayOn = QuickDraw.allowed(ctx); QuickDraw.sync(ctx); badgeOn = isBadgeOn(ctx); lockOn = isLockOn(ctx); homeOn = isHomeDefault(ctx)
            }
        }
        lifecycle.addObserver(ob)
        onDispose { lifecycle.removeObserver(ob) }
    }
    var rewards by remember { mutableStateOf(prefs.rewards) }
    var quick by remember { mutableStateOf(prefs.quickDraw) }
    var quickH by remember { mutableStateOf(prefs.quickHeight) }
    var oneTap by remember { mutableStateOf(prefs.oneTap) }
    var gun by remember { mutableStateOf(prefs.gunOn) }
    val scope = rememberCoroutineScope()
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    var showEvent by remember { mutableStateOf(prefs.showEvent && NextUpLoader.canReadCalendar(ctx)) }
    val askCalendar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { ok -> showEvent = ok; prefs.showEvent = ok }
    val saveTo = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = Backup.write(ctx, uri)
            sound.play(if (ok) GunSe.LOAD else GunSe.DRY, view)
            toast(if (ok) "書き出しました" else "書き出せませんでした")
        }
    }
    val openFrom = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ok = Backup.read(ctx, uri)
            sound.play(if (ok) GunSe.SWAP else GunSe.DRY, view)
            toast(if (ok) "元に戻しました" else "このファイルは読み込めませんでした")
            if (ok) onRestored()
        }
    }
    var customCount by remember { mutableStateOf(sound.customCount()) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val done = sound.import(uris)
            customCount = sound.customCount()
            if (done.isNotEmpty()) sound.play(done.first(), view)
            toast(if (done.isEmpty()) "名前が合うファイルがありませんでした" else "${done.size}個の効果音を読み込みました")
        }
    }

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

        Section("クイックドロー")
        ToggleRow("どのアプリからでも撃つ", "", quick && overlayOn) {
            sound.play(if (it) GunSe.COCK else GunSe.TAP, view)
            quick = it; prefs.quickDraw = it
            QuickDraw.sync(ctx)
            if (it && !overlayOn) {
                SystemActions.open(
                    ctx,
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + ctx.packageName)),
                )
                toast("「リボルバー」をオンにしてください")
            }
        }
        if (quick && overlayOn) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickDraw.HEIGHTS.forEachIndexed { i, (name, _) ->
                    val on = quickH == i
                    Text(
                        "つまみ $name", color = if (on) Color(0xFF14110B) else Ivory, fontSize = 14.sp, fontFamily = DisplayFont,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Brass else PanelBg)
                            .border(1.dp, if (on) Brass else Line, RoundedCornerShape(14.dp))
                            .clickable { quickH = i; prefs.quickHeight = i; sound.play(GunSe.TICK, view); QuickDraw.sync(ctx) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        }

        Section("通知コメント")
        ToggleRow("通知を画面に流す", "", comments && overlayOn && badgeOn) {
            comments = it; prefs.comments = it
            sound.play(if (it) GunSe.LOAD else GunSe.EJECT, view)
            // 足りない許可があれば、その画面を開く
            if (it && !overlayOn) {
                SystemActions.open(
                    ctx,
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + ctx.packageName)),
                )
                toast("「リボルバー」をオンにしてください")
            } else if (it && !badgeOn) {
                SystemActions.open(ctx, android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                toast("「リボルバー」をオンにしてください")
            }
        }
        if (comments && overlayOn && badgeOn) {
            ToggleRow("本文も流す", "", commentBody) {
                commentBody = it; prefs.commentBody = it
                sound.play(GunSe.TICK, view)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Comments.SIZES.forEachIndexed { i, (name, _) ->
                    val on = commentSize == i
                    Text(
                        "文字 $name", color = if (on) Color(0xFF14110B) else Ivory, fontSize = 14.sp, fontFamily = DisplayFont,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Brass else PanelBg)
                            .border(1.dp, if (on) Brass else Line, RoundedCornerShape(14.dp))
                            .clickable { commentSize = i; prefs.commentSize = i; sound.play(GunSe.TICK, view) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Comments.PLACES.forEachIndexed { i, name ->
                    val on = commentPlace == i
                    Text(
                        "位置 $name", color = if (on) Color(0xFF14110B) else Ivory, fontSize = 14.sp, fontFamily = DisplayFont,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Brass else PanelBg)
                            .border(1.dp, if (on) Brass else Line, RoundedCornerShape(14.dp))
                            .clickable { commentPlace = i; prefs.commentPlace = i; sound.play(GunSe.TICK, view) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
            ActionRow("標準のポップアップを切る") { sound.play(GunSe.TAP, view); popupList = true }
            ActionRow("試し撃ち") {
                sound.play(GunSe.SHOT, view)
                val some = AppRepository.latest.filter { it.shortcut == null }.shuffled().take(5)
                val say = listOf("今どこ？", "了解！", "荷物をお届けしました", "8888888888", "明日の集合は10時に駅前でお願いします")
                some.forEachIndexed { i, a -> Comments.push(ctx, a.packageName, a.label, say[i], test = true) }
            }
        }

        if (popupList) {
            // 通知が来たアプリを選ぶと、そのアプリの通知設定が開く
            val list = remember { AppRepository.latest.filter { it.shortcut == null && it.packageName in prefs.commentApps }.distinctBy { it.packageName } }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { popupList = false },
                containerColor = PanelBg,
                title = { Text("アプリを選んで「ポップアップ」をオフ", color = Ivory, fontSize = 16.sp, fontFamily = DisplayFont) },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        if (list.isEmpty()) Text("通知が流れたアプリが、ここに並びます", color = Muted, fontSize = 14.sp)
                        list.forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    sound.play(GunSe.EJECT, view)
                                    SystemActions.open(
                                        ctx,
                                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.packageName),
                                    )
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.foundation.Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                                Text(a.label, color = Ivory, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { popupList = false }) { Text("閉じる", color = Brass) }
                },
            )
        }

        Section("操作")
        ToggleRow("ワンタップで起動", "", oneTap) {
            oneTap = it; prefs.oneTap = it
            sound.play(if (it) GunSe.SHOT else GunSe.TAP, view)
        }
        ToggleRow("メインから始める", "", startMain) {
            startMain = it; prefs.startMain = it
            sound.play(GunSe.SWAP, view)
        }
        ActionRow("ダブルタップで画面オフ", lockOn) {
            if (lockOn && LockService.instance != null) {
                sound.play(GunSe.EJECT, view)
                LockService.turnOff()
                lockOn = false
            } else askLock = true
        }
        if (askLock) androidx.compose.material3.AlertDialog(
            onDismissRequest = { askLock = false },
            containerColor = PanelBg,
            title = { Text("PayPayが使えなくなります", color = Ivory, fontSize = 18.sp, fontFamily = DisplayFont) },
            text = { Text("この機能は「ユーザー補助」を使います。オンの間は、PayPayなど一部の決済アプリが開けません。", color = Ivory, fontSize = 14.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    askLock = false
                    SystemActions.open(ctx, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    if (!lockOn) toast("「インストールされたアプリ」→「リボルバー」をオンにしてください")
                }) { Text("設定を開く", color = Brass) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { askLock = false }) { Text("やめる", color = BrassLight) }
            },
        )
        ToggleRow("振ってシリンダー操作", "", shake) {
            shake = it; prefs.shakeOn = it
            sound.play(GunSe.SWAP, view)
        }
        ToggleRow("構えて撃つ", "", gun) {
            gun = it; prefs.gunOn = it
            sound.play(if (it) GunSe.COCK else GunSe.DRY, view)
        }

        if (gun) ToggleRow("構えてマシンガン", "", autoGun) {
            autoGun = it; prefs.autoGun = it
            sound.play(if (it) GunSe.AUTO else GunSe.COCK, view)
        }
        ToggleRow("ランクとごほうび", "", rewards) {
            rewards = it; prefs.rewards = it; Progress.enabled = it
            sound.play(if (it) GunSe.LOAD else GunSe.EJECT, view)
        }

        Section("アプリ")
        ActionRow("アプリの振り分けチェック") { sound.play(GunSe.TAP, view); onGenreReview() }
        ActionRow("通知バッジ", badgeOn) {
            SystemActions.open(ctx, android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }
        ActionRow("ウィジェットを配置・移動") { sound.play(GunSe.COCK, view); onWidgets() }

        ActionRow("隠したアプリ") { sound.play(GunSe.TAP, view); onHidden() }
        ToggleRow("次の予定を表示", "", showEvent) {
            sound.play(GunSe.TAP, view)
            if (it && !NextUpLoader.canReadCalendar(ctx)) askCalendar.launch(android.Manifest.permission.READ_CALENDAR)
            else { showEvent = it; prefs.showEvent = it }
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
        ToggleRow("派手な発射音", "", loud) {
            loud = it; prefs.loudShot = it; sound.loudShot = it
            sound.play(GunSe.SHOT, view)
        }
        ActionRow(if (customCount > 0) "効果音を読み込む（${customCount}個使用中）" else "効果音を読み込む") {
            picker.launch(arrayOf("audio/*"))
        }
        if (customCount > 0) {
        ActionRow("効果音を元に戻す") {
                sound.resetAll(); customCount = 0
                sound.play(GunSe.TICK, view)
                toast("元の効果音に戻しました")
            }
        }
        ActionRow("着信音・通知音・アラーム音を追加") {
            scope.launch {
                val n = SoundInstaller.install(ctx)
                sound.play(GunSe.COCK, view)
                toast(if (n > 0) "「Revolver 着信／通知／アラーム」を追加しました。サウンド設定で選んでください" else "追加できませんでした")
                if (n > 0) SystemActions.open(ctx, android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
            }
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

        Section("バックアップ")
        ActionRow("配置と設定を書き出す") {
            saveTo.launch("revolver-backup-" + java.time.LocalDate.now() + ".json")
        }
        ActionRow("書き出したファイルから戻す") { openFrom.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }

        Section("その他")
        ActionRow("標準のホームアプリ", homeOn) { SystemActions.openHomeSettings(ctx) }
        Text(
            "時計の数字：廻想体 ネクストユーピー（もじワク研究）\n効果音：ニコニ・コモンズ nc258955 / nc281328 / nc109729、Pixabay（victorabdo）",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
        )
    }
}

private fun secureHas(ctx: android.content.Context, name: String): Boolean =
    (android.provider.Settings.Secure.getString(ctx.contentResolver, name) ?: "").split(':')
        .any { it.startsWith(ctx.packageName + "/") }
private fun isBadgeOn(ctx: android.content.Context) = secureHas(ctx, "enabled_notification_listeners")
private fun isLockOn(ctx: android.content.Context) = secureHas(ctx, "enabled_accessibility_services")
private fun isHomeDefault(ctx: android.content.Context): Boolean {
    val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
    return ctx.packageManager.resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName == ctx.packageName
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
private fun ActionRow(title: String, on: Boolean? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(PanelBg)
            .border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Ivory, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (on != null) {
            Text(
                if (on) "オン" else "オフ", color = if (on) BrassLight else Muted, fontSize = 13.sp,
                fontFamily = DisplayFont, modifier = Modifier.padding(end = 10.dp),
            )
        }
        Text("›", color = Brass, fontSize = 20.sp)
    }
    Spacer(Modifier.height(2.dp))
}
