package com.kanzakiaten.revolver

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class Screen { Home, All, Loadout, Settings }

class MainActivity : ComponentActivity() {
    private lateinit var sound: GunSound
    private lateinit var repo: AppRepository
    private var callback: LauncherApps.Callback? = null
    private val screen = mutableStateOf(Screen.Home)
    private val reloadTick = mutableIntStateOf(0)
    private val homeSel = mutableIntStateOf(0)
    private val loadoutSlot = mutableStateOf<Int?>(null)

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
        callback = repo.registerChanges { reloadTick.intValue = reloadTick.intValue + 1 }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Brass, background = Bg, surface = Bg)) {
            CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = BodyFont)) {
                var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
                var slots by remember { mutableStateOf<List<String?>>(List(CHAMBERS) { null }) }
                val tick = reloadTick.intValue
                LaunchedEffect(tick) {
                    val list = repo.load()
                    apps = list
                    val saved = loadout.load()
                    slots = saved ?: Loadout.defaults(list).also { loadout.save(it) }
                }
                val byKey = remember(apps) { apps.associateBy { it.key } }
                val launch: (AppEntry) -> Unit = { repo.launch(it) }
                val setSlots: (List<String?>) -> Unit = { slots = it; loadout.save(it) }
                val goHome = { screen.value = Screen.Home }

                when (screen.value) {
                    Screen.Home -> {
                        BackHandler { }
                        HomeScreen(
                            byKey = byKey,
                            slots = slots,
                            sound = sound,
                            onLaunch = launch,
                            onOpenAll = { screen.value = Screen.All },
                            onOpenLoadout = { loadoutSlot.value = null; screen.value = Screen.Loadout },
                            onOpenSettings = { screen.value = Screen.Settings },
                            onEditSlot = { loadoutSlot.value = it; screen.value = Screen.Loadout },
                            onSelChanged = { homeSel.intValue = it },
                            onSwipeDown = { SystemActions.expandNotifications(this@MainActivity) },
                            onClock = { SystemActions.openAlarms(this@MainActivity) },
                            onDate = { SystemActions.openCalendar(this@MainActivity) },
                        )
                    }
                    Screen.All -> AllAppsScreen(
                        apps = apps,
                        sound = sound,
                        onLaunch = launch,
                        onBack = goHome,
                        onLoadout = { loadoutSlot.value = null; screen.value = Screen.Loadout },
                        homeSel = homeSel.intValue,
                        onAssign = { a ->
                            val n = slots.toMutableList()
                            val at = n.indexOf(a.key)
                            if (at >= 0) n[at] = null
                            n[homeSel.intValue] = a.key
                            setSlots(n)
                        },
                        onInfo = { repo.showInfo(it) },
                        onUninstall = { SystemActions.uninstall(this@MainActivity, it.packageName) },
                    )
                    Screen.Loadout -> LoadoutScreen(
                        apps = apps,
                        byKey = byKey,
                        slots = slots,
                        onChange = setSlots,
                        sound = sound,
                        onBack = goHome,
                        initialSlot = loadoutSlot.value,
                    )
                    Screen.Settings -> SettingsScreen(prefs = prefs, sound = sound, onBack = goHome)
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen.value = Screen.Home
    }

    override fun onDestroy() {
        callback?.let { repo.unregister(it) }
        sound.release()
        super.onDestroy()
    }
}
