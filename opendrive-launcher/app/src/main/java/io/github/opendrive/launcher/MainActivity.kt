package io.github.opendrive.launcher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.opendrive.launcher.service.FloatingHomeService
import io.github.opendrive.launcher.ui.*

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()
    private var screen by mutableStateOf(Screen.HOME)

    enum class Screen { HOME, DRAWER, SETTINGS, DIAGNOSTICS }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FloatingHomeService.sync(this)
        C.theme = Themes.byId(vm.prefs.themeId)

        setContent {
            val light = C.theme.light
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            OpenDriveTheme {
                val car by vm.vehicle.state.collectAsStateWithLifecycle()
                val media by vm.media.state.collectAsStateWithLifecycle()
                val apps by vm.apps.apps.collectAsStateWithLifecycle()
                val pinnedKeys by vm.apps.pinned.collectAsStateWithLifecycle()
                val pinnedApps = remember(apps, pinnedKeys) {
                    val byKey = apps.associateBy { it.key }
                    pinnedKeys.mapNotNull { byKey[it] }
                }

                BackHandler(enabled = screen != Screen.HOME) {
                    screen = if (screen == Screen.DIAGNOSTICS) Screen.SETTINGS else Screen.HOME
                }

                when (screen) {
                    Screen.HOME -> HomeScreen(car, media, pinnedApps, homeActions())
                    Screen.DRAWER -> AppDrawer(
                        apps, pinnedKeys,
                        onBack = { screen = Screen.HOME },
                        onLaunch = { vm.apps.launch(it); screen = Screen.HOME },
                        onTogglePin = ::togglePin,
                    )
                    Screen.SETTINGS -> SettingsScreen(vm.prefs, { screen = Screen.HOME }, settingsActions())
                    Screen.DIAGNOSTICS -> DiagnosticsScreen { screen = Screen.SETTINGS }
                }
            }
        }
    }

    /** Pressing Home while already on the launcher returns to the main page. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN) {
            screen = Screen.HOME
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
        vm.reloadApps() // picks up newly installed apps
        FloatingHomeService.sync(this)
    }

    override fun onPause() {
        vm.onPause()
        super.onPause()
    }

    private fun togglePin(app: io.github.opendrive.launcher.apps.AppEntry) {
        val pinned = vm.apps.togglePin(app.key)
        Toast.makeText(
            this,
            "${app.label}: " + getString(if (pinned) R.string.pinned else R.string.unpinned),
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun homeActions() = HomeActions(
        openSettings = { screen = Screen.SETTINGS },
        openDrawer = { screen = Screen.DRAWER },
        launch = { vm.apps.launch(it) },
        togglePin = ::togglePin,
        media = MediaActions(
            playPause = vm.media::playPause,
            next = vm.media::next,
            previous = vm.media::previous,
            requestAccess = ::openMediaAccess,
            openPlayer = {
                vm.media.state.value.appPackage?.let { pkg ->
                    packageManager.getLaunchIntentForPackage(pkg)?.let { runCatching { startActivity(it) } }
                }
            },
        ),
        climate = ClimateActions(
            power = vm.vehicle::toggleClimate,
            temp = vm.vehicle::changeTemp,
            fan = vm.vehicle::changeFan,
            compressor = vm.vehicle::toggleCompressor,
            recirc = vm.vehicle::toggleRecirculation,
        ),
    )

    private fun settingsActions() = SettingsActions(
        setDataMode = vm::setDataMode,
        setFloating = { on ->
            vm.prefs.floatingButton = on
            if (on && !Settings.canDrawOverlays(this)) {
                safeStart(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
            FloatingHomeService.sync(this)
        },
        setAutostart = { vm.prefs.autostart = it },
        setTheme = { t -> C.theme = t; vm.prefs.themeId = t.id },
        openHomeSettings = {
            if (!safeStart(Intent(Settings.ACTION_HOME_SETTINGS))) safeStart(Intent(Settings.ACTION_SETTINGS))
        },
        openMediaAccess = ::openMediaAccess,
        openDiagnostics = { screen = Screen.DIAGNOSTICS },
    )

    private fun openMediaAccess() {
        if (!safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) safeStart(Intent(Settings.ACTION_SETTINGS))
    }

    private fun safeStart(i: Intent): Boolean = try {
        startActivity(i); true
    } catch (t: Throwable) {
        false
    }
}
