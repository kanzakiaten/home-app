package com.kanzakiaten.revolver

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class Screen { Home, All, Loadout }

class MainActivity : ComponentActivity() {
    private lateinit var sound: GunSound
    private val screen = mutableStateOf(Screen.Home)
    private val reloadTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sound = GunSound(this)
        val repo = AppRepository(this)
        val loadout = Loadout(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Brass, background = Bg, surface = Bg)) {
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

                when (screen.value) {
                    Screen.Home -> {
                        BackHandler { }
                        HomeScreen(
                            byKey = byKey,
                            slots = slots,
                            sound = sound,
                            onLaunch = launch,
                            onOpenAll = { screen.value = Screen.All },
                            onOpenLoadout = { screen.value = Screen.Loadout },
                        )
                    }
                    Screen.All -> AllAppsScreen(
                        apps = apps,
                        sound = sound,
                        onLaunch = launch,
                        onBack = { screen.value = Screen.Home },
                        onLoadout = { screen.value = Screen.Loadout },
                    )
                    Screen.Loadout -> LoadoutScreen(
                        apps = apps,
                        byKey = byKey,
                        slots = slots,
                        onChange = setSlots,
                        sound = sound,
                        onBack = { screen.value = Screen.Home },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reloadTick.intValue = reloadTick.intValue + 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen.value = Screen.Home
    }

    override fun onDestroy() {
        sound.release()
        super.onDestroy()
    }
}
