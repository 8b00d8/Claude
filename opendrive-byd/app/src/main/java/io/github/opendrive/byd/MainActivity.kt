package io.github.opendrive.byd

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.runtime.*
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.byd.Byd
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.phone.NoticeHub
import io.github.opendrive.byd.service.HomeGuardService
import io.github.opendrive.byd.service.HubService
import io.github.opendrive.byd.ui.*
import io.github.opendrive.byd.vehicle.Ctl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity(), Actions {

    private val vm: LauncherViewModel by viewModels()
    private var page by mutableStateOf(Page.HOME)
    private var setup by mutableStateOf(Setup())
    private var targets by mutableStateOf<Map<BydTarget, String?>>(emptyMap())
    /** Which picker is open: a shortcut, a home tile, or adding to the side bar. */
    private sealed interface Picking {
        data class Target(val t: BydTarget) : Picking
        data class Tile(val index: Int) : Picking
        data object Dock : Picking
    }
    private var picking by mutableStateOf<Picking?>(null)
    private var tileKeys by mutableStateOf<List<String>>(emptyList())
    private var update by mutableStateOf<Updater.State>(Updater.State.Idle)
    private var updateFile: java.io.File? = null

    /** Door alert: shown while true; [dismissedAt] remembers what was open when it was closed by hand. */
    private var doorsShown by mutableStateOf(false)
    private var dismissedAt by mutableStateOf<Set<Ctl>?>(null)
    /** "Try it": pretend openings, in place of the car's. */
    private var trial by mutableStateOf<Map<Ctl, Boolean>?>(null)

    private val askBt = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tileKeys = vm.prefs.homeTiles
        // quietly look for a newer version once per start; Launcher settings shows "Install" if there is one
        lifecycleScope.launch { Updater.check(this@MainActivity).let { if (it is Updater.State.Available) update = it } }
        Od.Accent = Od.Accents[vm.prefs.accent.coerceIn(0, Od.Accents.lastIndex)].second
        handle(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            askBt.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }

        setContent {
            val car by vm.vehicle.state.collectAsStateWithLifecycle()
            val media by vm.media.state.collectAsStateWithLifecycle()
            val apps by vm.apps.apps.collectAsStateWithLifecycle()
            val pinned by vm.apps.pinned.collectAsStateWithLifecycle()
            val notices by NoticeHub.all.collectAsStateWithLifecycle()
            val banner by NoticeHub.banner.collectAsStateWithLifecycle()
            val phone by vm.phoneName.collectAsStateWithLifecycle()
            val doorArt by vm.doorArt.collectAsStateWithLifecycle()
            val byKey = remember(apps) { apps.associateBy { it.key } }
            val dock = remember(byKey, pinned) { pinned.mapNotNull { Pin.of(it, byKey) } }
            val tiles = remember(byKey, tileKeys) { tileKeys.map { Pin.of(it, byKey) } }
            val doors = trial ?: Ctl.openings.associateWith { (car[it] ?: 0) > 0 }
            val openNow = remember(doors) { doors.filterValues { it }.keys }

            // a new opening brings the alert up; once everything is shut it shows "All closed" briefly and goes
            LaunchedEffect(openNow) {
                val allowed = trial != null || (setup.doorAlert && car.parked && car.gear != "R")
                if (openNow.isNotEmpty() && allowed && !(dismissedAt?.containsAll(openNow) ?: false)) doorsShown = true
                if (openNow.isEmpty()) {
                    dismissedAt = null
                    if (doorsShown) { delay(1800); doorsShown = false }
                }
            }
            BackHandler(enabled = page != Page.HOME || doorsShown) {
                if (doorsShown) dismissDoors() else page = Page.HOME
            }
            Root(
                page,
                Ui(
                    car = car, media = media, apps = apps, dock = dock, tiles = tiles, pinned = pinned, notices = notices,
                    phone = phone, doorArt = doorArt, doors = if (doorsShown) doors else null,
                    setup = setup, targets = targets, dataMode = vm.prefs.dataMode, update = update,
                ),
                banner, this,
            )
            when (val pk = picking) {
                is Picking.Target -> PinPicker(
                    "${pk.t.title} opens…", "Pick the car's app for this button", apps,
                    noneLabel = "Automatic", noneIcon = Icons.Outlined.AutoAwesome, showCar = false,
                    onPick = { key -> vm.prefs.setTarget(pk.t.name, key); picking = null; refreshTargets() },
                    onDismiss = { picking = null },
                )
                is Picking.Tile -> PinPicker(
                    "Pin to this tile", "One of the car's windows, or any app", apps, noneLabel = "Empty",
                    onPick = { key -> setTile(pk.index, key.orEmpty()); picking = null },
                    onDismiss = { picking = null },
                )
                Picking.Dock -> PinPicker(
                    "Pin to the side bar", "One of the car's windows, or any app", apps, noneLabel = null,
                    onPick = { key -> if (key != null && key !in pinned) pinKey(key); picking = null },
                    onDismiss = { picking = null },
                )
                null -> {}
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        when (i?.getStringExtra(EXTRA_PAGE)) {
            PAGE_HOME -> page = Page.HOME
            PAGE_APPS -> page = Page.APPS
            PAGE_LAUNCHER -> page = Page.LAUNCHER
            PAGE_DOORS -> { dismissedAt = null }
            PAGE_DOOR_TEST -> testDoors()
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
        HubService.setAppVisible(true)
        HubService.sync(this)
        refreshSetup()
        refreshTargets()
    }

    override fun onPause() {
        vm.onPause()
        HubService.setAppVisible(false)
        super.onPause()
    }

    private fun refreshSetup() {
        val p = vm.prefs
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        setup = Setup(
            isHome = home?.activityInfo?.packageName == packageName,
            guard = HomeGuardService.isEnabled(this),
            overlay = Settings.canDrawOverlays(this),
            notifications = packageName in NotificationManagerCompat.getEnabledListenerPackages(this),
            replaceHome = p.replaceHome,
            autostart = p.autostart,
            floating = p.floatingButton,
            doorAlert = p.doorAlert,
            showMedia = p.showMedia,
            showMessages = p.showMessages,
            accent = p.accent,
            version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty(),
        )
    }

    private fun refreshTargets() {
        lifecycleScope.launch {
            targets = withContext(Dispatchers.IO) { BydTarget.entries.associateWith { Byd.describe(this@MainActivity, it) } }
        }
    }

    // ------------------------------------------------------------ Actions

    override fun go(page: Page) { this.page = page }

    override fun byd(t: BydTarget) {
        if (!Byd.open(this, t)) {
            toast("${t.title} was not found on this car. Choose its app in Launcher settings.")
            page = Page.LAUNCHER
            picking = Picking.Target(t)
        }
    }

    override fun launch(app: AppEntry) = vm.apps.launch(app)

    override fun togglePin(app: AppEntry) = pinKey(app.key)

    override fun fix(what: String) {
        val i = when (what) {
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            "notifications" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "home" -> Intent(Settings.ACTION_HOME_SETTINGS)
            else -> return
        }
        runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    override fun toggle(what: String) {
        val p = vm.prefs
        when (what) {
            "replace_home" -> p.replaceHome = !p.replaceHome
            "autostart" -> p.autostart = !p.autostart
            "floating" -> { p.floatingButton = !p.floatingButton; HubService.sync(this) }
            "door_alert" -> p.doorAlert = !p.doorAlert
            "show_media" -> p.showMedia = !p.showMedia
            "show_messages" -> p.showMessages = !p.showMessages
            "reset_tiles" -> { tileKeys = Prefs.DEFAULT_TILES; p.homeTiles = Prefs.DEFAULT_TILES; toast("Home tiles reset") }
        }
        refreshSetup()
    }

    override fun pickTarget(t: BydTarget) { picking = Picking.Target(t) }

    override fun open(p: Pin) = when (p) {
        is Pin.Car -> byd(p.t)
        is Pin.App -> launch(p.app)
    }

    override fun editTile(index: Int) { picking = Picking.Tile(index) }
    override fun addToDock() { picking = Picking.Dock }

    override fun removeFromDock(key: String) {
        if (key in vm.apps.pinned.value) vm.apps.togglePin(key)
        toast("Removed from the side bar")
    }

    override fun pinKey(key: String) {
        val now = vm.apps.togglePin(key)
        val name = Pin.of(key, vm.apps.apps.value.associateBy { it.key })?.title ?: "It"
        toast(if (now) "$name pinned to the side bar" else "$name removed from the side bar")
    }

    override fun setAccent(index: Int) {
        vm.prefs.accent = index
        Od.Accent = Od.Accents[index].second
        refreshSetup()
    }

    override fun update() {
        when (val u = update) {
            is Updater.State.Available -> {
                if (!Updater.canInstall(this)) {
                    toast("Allow OpenDrive to install updates, then come back and tap Install again")
                    Updater.askInstallPermission(this)
                    return
                }
                lifecycleScope.launch {
                    update = Updater.State.Downloading(0)
                    val f = Updater.download(this@MainActivity, u.url) { p -> runOnUiThread { update = Updater.State.Downloading(p) } }
                    if (f == null) { update = Updater.State.Failed("Download failed. Try again"); return@launch }
                    updateFile = f
                    update = if (Updater.install(this@MainActivity, f)) Updater.State.Installing else Updater.State.Failed("Android would not open the installer")
                    delay(8000)
                    if (update == Updater.State.Installing) update = u
                }
            }
            Updater.State.Checking, is Updater.State.Downloading -> {}
            else -> lifecycleScope.launch {
                update = Updater.State.Checking
                update = Updater.check(this@MainActivity)
            }
        }
    }

    private fun setTile(index: Int, key: String) {
        val list = tileKeys.toMutableList()
        while (list.size <= index) list += ""
        list[index] = key
        tileKeys = list
        vm.prefs.homeTiles = list
    }

    /** Opens the driver's door and the boot, then closes them again, to show the alert. */
    override fun testDoors() {
        lifecycleScope.launch {
            dismissedAt = null
            val shut = Ctl.openings.associateWith { false }
            trial = shut + (Ctl.DOOR_FL to true)
            delay(1200)
            trial = shut + mapOf(Ctl.DOOR_FL to true, Ctl.TRUNK to true)
            delay(if (intent?.getStringExtra(EXTRA_PAGE) == PAGE_DOOR_TEST) 7000 else 3500)
            trial = shut + (Ctl.TRUNK to true)
            delay(1500)
            trial = shut
            delay(2200)
            trial = null
        }
    }

    override fun dismissDoors() {
        dismissedAt = trial?.filterValues { it }?.keys ?: Ctl.openings.filter { (vm.vehicle.state.value[it] ?: 0) > 0 }.toSet()
        doorsShown = false
        trial = null
    }

    override fun playPause() = vm.media.playPause()
    override fun next() = vm.media.next()
    override fun previous() = vm.media.previous()

    override fun openMedia(pkg: String?) {
        val i = pkg?.let { packageManager.getLaunchIntentForPackage(it) }
        if (i != null) runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else byd(BydTarget.MUSIC)
    }

    override fun dataMode(mode: Prefs.DataMode) { vm.setDataMode(mode); refreshSetup() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_HOME = "home"
        const val PAGE_APPS = "apps"
        const val PAGE_LAUNCHER = "launcher"
        const val PAGE_DOORS = "doors"
        const val PAGE_DOOR_TEST = "door_test"

        /** Brings OpenDrive to the front on the given page (from the Home button, boot, wake-up, a door opening). */
        fun open(c: Context, page: String) {
            runCatching {
                c.startActivity(
                    Intent(c, MainActivity::class.java)
                        .putExtra(EXTRA_PAGE, page)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                )
            }
        }
    }
}
