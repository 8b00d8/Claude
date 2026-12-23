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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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
import io.github.opendrive.byd.vehicle.VehicleRepository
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
        /** Adding to the home board, and then choosing the shortcut for it. */
        data object BoardAdd : Picking
        data object BoardPin : Picking
    }
    private var board by mutableStateOf<List<io.github.opendrive.byd.ui.BoardItem>>(emptyList())
    private var editing by mutableStateOf(false)
    /** A widget waiting for Android's permission or its own setup screen. */
    private var pendingWidget: Pair<Int, android.appwidget.AppWidgetProviderInfo>? = null
    /** The widget being added is Google's map for the map card, not a piece of its own. */
    private var pendingMap = false
    private var mapWidget by mutableStateOf(0)
    private var picking by mutableStateOf<Picking?>(null)
    private var tileKeys by mutableStateOf<List<String>>(emptyList())
    private var update by mutableStateOf<Updater.State>(Updater.State.Idle)
    private var carInfo by mutableStateOf<io.github.opendrive.byd.car.CarInfo?>(null)
    private var wallpaper by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    /** The light version of OpenDrive's own wallpaper, used in the light theme. */
    private var wallpaperDay by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    private var builtinWp by mutableStateOf(0)
    /** The sun is up where the car is (checked every minute): Auto is light by day, dark at night. */
    private var sunDay by mutableStateOf(true)
    private var sunTest = -1

    /** Door alert: shown while true; [dismissedAt] remembers what was open when it was closed by hand. */
    private var doorsShown by mutableStateOf(false)
    private var dismissedAt by mutableStateOf<Set<Ctl>?>(null)
    /** "Try it": pretend openings, in place of the car's. */
    private var trial by mutableStateOf<Map<Ctl, Boolean>?>(null)

    /** First launch: the setup screen asks for each permission, one button each. */
    private var showSetup by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tileKeys = vm.prefs.homeTiles
        board = io.github.opendrive.byd.ui.BoardItem.list(vm.prefs.board)?.takeIf { vm.prefs.homeV2 } ?: io.github.opendrive.byd.ui.BoardItem.defaults(tileKeys)
        if (!vm.prefs.homeV2) { vm.prefs.board = io.github.opendrive.byd.ui.BoardItem.save(board); vm.prefs.homeV2 = true }
        // the home of version 3 (drive and map, then the utilities; apps in Apps), once
        if (!vm.prefs.homeV3) {
            board.forEach { b -> b.kind.takeIf { it.startsWith("widget:") }?.removePrefix("widget:")?.toIntOrNull()?.let { runCatching { io.github.opendrive.byd.ui.Widgets.host(this).deleteAppWidgetId(it) } } }
            board = io.github.opendrive.byd.ui.BoardItem.defaults(tileKeys)
            vm.prefs.board = io.github.opendrive.byd.ui.BoardItem.save(board); vm.prefs.homeV3 = true
        }
        mapWidget = vm.prefs.mapWidget
        if (savedInstanceState == null && profiles.list.size >= 2) askDriver = true
        lifecycleScope.launch { delay(3000); checkSeat() }
        recentApps = vm.prefs.recentApps
        // the map card shows Google's own map when Google Maps has its map widget (asks nothing here)
        window.decorView.post { setupGoogleMap(ask = false) }
        // quietly look for a newer version once per start; Launcher settings shows "Install" if there is one
        lifecycleScope.launch { Updater.check(this@MainActivity).let { if (it is Updater.State.Available) update = it } }
        Od.Accent = Od.Accents[vm.prefs.accent.coerceIn(0, Od.Accents.lastIndex)].second
        enableHomeEntry()
        handle(intent)
        // like any launcher: when OpenDrive is opened by hand and is not the Home yet, Android's own
        // "which Home app" question comes up once, where OpenDrive is chosen with Always
        // (asked when OpenDrive comes on screen, however it was opened: see onResume)
        // just updated through the car: say so
        if (vm.prefs.updating) { vm.prefs.updating = false; toast("OpenDrive updated to version ${Updater.installedVersion(this)}") }
        // like a first start whenever something is still missing: every permission on one screen
        widgetsOk = widgetsAllowed()
        refreshSetup()
        // the permissions screen opens only from Settings → Permissions, never by itself at the start
        showSetup = false
        lifecycleScope.launch { carInfo = withContext(Dispatchers.IO) { io.github.opendrive.byd.car.CarInfo.read() } }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val W = io.github.opendrive.byd.wallpaper.Wallpapers
                if (vm.prefs.builtinWp == -1) {
                    val fresh = !vm.prefs.defaultWallpaper && W.load(this@MainActivity) == null
                    vm.prefs.defaultWallpaper = true
                    when {
                        // the first start: OpenDrive's own wallpaper, light by day and dusk at night
                        fresh -> { vm.prefs.builtinWp = 1; vm.prefs.backdrop = 3 }
                        // an older OpenDrive set the dusk picture: let it follow the theme now
                        W.savedIsDusk(this@MainActivity) -> vm.prefs.builtinWp = 1
                        else -> vm.prefs.builtinWp = 0
                    }
                }
            }
            loadWallpapers()
            refreshSetup()
        }
        // already linked to the car, but a newer OpenDrive needs more from it: ask quietly (the car trusts it already)
        if (vm.prefs.carLinked) lifecycleScope.launch(Dispatchers.IO) {
            val ops = getSystemService(android.app.AppOpsManager::class.java)
            @Suppress("DEPRECATION")
            val usage = runCatching { ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) }
                .getOrDefault(android.app.AppOpsManager.MODE_ERRORED) == android.app.AppOpsManager.MODE_ALLOWED
            val secure = checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
            if (!usage || !secure) {
                val r = io.github.opendrive.byd.car.CarShell.run(this@MainActivity, io.github.opendrive.byd.car.CarShell.extras(packageName), allowMs = 5_000)
                android.util.Log.i("OpenDriveCar", "update: $r")
                withContext(Dispatchers.Main) { refreshSetup(); applyCarBars() }
            }
        }
        // while the app is in front, re-check permissions so "Allow" turns into a tick by itself:
        // every 2 seconds on the permission and settings screens, every 15 seconds otherwise,
        // and always away from the screen's thread so nothing stutters
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val next = withContext(Dispatchers.Default) { runCatching { computeSetup() }.getOrNull() }
                    if (next != null) setup = next
                    delay(if (showSetup || page == Page.LAUNCHER) 2_000 else 15_000)
                }
            }
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { watchIdle() } }
        sunDay = io.github.opendrive.byd.weather.Sun.isDay(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    sunDay = if (sunTest >= 0) sunTest in 7..18
                        else withContext(Dispatchers.Default) { io.github.opendrive.byd.weather.Sun.isDay(this@MainActivity) }
                    delay(60_000)
                }
            }
        }

        setContent {
            // day and night: Auto follows the sun where the car is (light from sunrise, dark from sunset);
            // "Car" follows the car's own night mode, which switches the system to dark
            val night = isSystemInDarkTheme()
            val light = when (setup.themeMode) { 1 -> true; 2 -> false; 3 -> !night; else -> sunDay }
            SideEffect {
                Od.light = light
                Od.palette = setup.palette
                Od.simple = setup.style >= 1
                Od.clean = setup.style == 2
                Od.backdrop = setup.backdrop
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            val car by vm.car.collectAsStateWithLifecycle()
            val media by vm.media.state.collectAsStateWithLifecycle()
            val apps by vm.apps.apps.collectAsStateWithLifecycle()
            val pinned by vm.apps.pinned.collectAsStateWithLifecycle()
            val notices by NoticeHub.all.collectAsStateWithLifecycle()
            val banner by NoticeHub.banner.collectAsStateWithLifecycle()
            val phone by vm.phoneName.collectAsStateWithLifecycle()
            val doorArt by vm.doorArt.collectAsStateWithLifecycle()
            val net by vm.net.collectAsStateWithLifecycle()
            val weather by vm.weather.collectAsStateWithLifecycle()
            val nav by io.github.opendrive.byd.phone.NavHub.now.collectAsStateWithLifecycle()
            // plugged in: the live charging screen comes up by itself (from the home)
            val chargingNow = (car[io.github.opendrive.byd.vehicle.Ctl.CHARGING] ?: 0) > 0
            LaunchedEffect(chargingNow) { if (chargingNow && page == Page.HOME && !editing) page = Page.ENERGY }
            val byKey = remember(apps) { apps.associateBy { it.key } }
            val dock = remember(byKey, pinned) { pinned.mapNotNull { Pin.of(it, byKey) } }
            val tiles = remember(byKey, tileKeys) { tileKeys.map { Pin.of(it, byKey) } }
            val doors = trial ?: Ctl.openings.associateWith { (car[it] ?: 0) > 0 }
            val openNow = remember(doors) { doors.filterValues { it }.keys }

            // a new opening brings the alert up; once everything is shut it shows "All closed" briefly and goes
            LaunchedEffect(openNow) {
                val allowed = trial != null || ((setup.doorMode == 1 || (setup.doorMode == 2 && setup.cameraApp == null)) && car.parked && car.gear != "R")
                if (openNow.isNotEmpty() && allowed && !(dismissedAt?.containsAll(openNow) ?: false)) doorsShown = true
                if (openNow.isEmpty()) {
                    dismissedAt = null
                    if (doorsShown) { delay(1800); doorsShown = false }
                }
            }
            BackHandler(enabled = page != Page.HOME || doorsShown || editing || showSetup) {
                if (showSetup) finishSetup() else if (doorsShown) dismissDoors() else if (editing) editing = false else page = Page.HOME
            }
            // fit the layout to this screen, then apply the chosen size
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val base = LocalDensity.current
                val fit = minOf(constraints.maxWidth / Od.DESIGN_W, constraints.maxHeight / Od.DESIGN_H)
                val zoom = Od.Sizes[setup.size.coerceIn(0, Od.Sizes.lastIndex)].second
                CompositionLocalProvider(LocalDensity provides Density(fit * zoom, base.fontScale)) {
                Root(
                    page,
                    Ui(
                        car = car, media = media, apps = apps, dock = dock, tiles = tiles, pinned = pinned, notices = notices,
                        phone = phone, doorArt = doorArt, doors = if (doorsShown) doors else null,
                        setup = setup, targets = targets, dataMode = vm.prefs.dataMode, update = update, showSetup = showSetup, carInfo = carInfo,
                        board = board, recentApps = recentApps, editing = editing, jumpPage = jumpPage, jumpNonce = jumpNonce, saver = saver, net = net, weather = weather, wallpaper = wallpaper, wallpaperDay = wallpaperDay, builtinWp = builtinWp, nav = nav, mapWidget = mapWidget,
                    ),
                    banner, this@MainActivity,
                )
                if (askDriver && !showSetup) io.github.opendrive.byd.ui.DriverPicker(profiles.list, profiles.activeId,
                    onPick = { profilePick(it) }, onDismiss = { askDriver = false })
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
                        "Pin to the dock", "One of the car's windows, or any app", apps, noneLabel = null,
                        onPick = { key -> if (key != null && key !in pinned) pinKey(key); picking = null },
                        onDismiss = { picking = null },
                    )
                    Picking.BoardAdd -> io.github.opendrive.byd.ui.AddToHome(
                        Ui(car = car, media = media, apps = apps, dock = dock, tiles = tiles, pinned = pinned, notices = notices,
                            phone = phone, doorArt = doorArt, doors = null, setup = setup, targets = targets, dataMode = vm.prefs.dataMode),
                        remember { io.github.opendrive.byd.ui.Widgets.providers(this@MainActivity) },
                        onCard = { k -> picking = null; boardPlace(k, io.github.opendrive.byd.ui.BoardItem.cardSize(k)) },
                        onShortcut = { picking = Picking.BoardPin },
                        onWidget = { info -> picking = null; addWidget(info) },
                        onDismiss = { picking = null },
                    )
                    Picking.BoardPin -> PinPicker(
                        "Add a shortcut", "One of the car's windows, or any app", apps, noneLabel = null,
                        onPick = { key -> picking = null; if (key != null) boardPlace(if (apps.any { it.key == key }) "app:$key" else "pin:$key", 2 to 2) },
                        onDismiss = { picking = null },
                    )
                    null -> {}
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // the Home button, the way Android's own launcher does it: coming from another app (Google Maps...)
        // OpenDrive shows again just as it was left; pressed again while OpenDrive is already in front,
        // it goes back to the first home page
        if ((intent.hasCategory(Intent.CATEGORY_HOME) || intent.hasCategory(HOME_ONLY)) && intent.getStringExtra(EXTRA_PAGE) == null) {
            val alreadyHere = hasWindowFocus() && (intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0
            android.util.Log.i("OpenDriveHome", "Home button: ${if (alreadyHere) "already on OpenDrive -> first page" else "back to where it was"}")
            if (alreadyHere) {
                page = Page.HOME; editing = false; showSetup = false; saver = false
                jumpPage = 0; jumpNonce++
            }
        }
        handle(intent)
    }

    private fun handle(i: Intent?) {
        io.github.opendrive.byd.routine.Routines.init(this)
        when (i?.getStringExtra(EXTRA_PAGE)) {
            PAGE_HOME -> page = Page.HOME
            "awards" -> page = Page.AWARDS
            PAGE_APPS -> page = Page.APPS
            PAGE_LAUNCHER -> page = Page.LAUNCHER
            "permissions" -> permissions()
            PAGE_CLIMATE -> byd(BydTarget.CLIMATE)
            PAGE_DOORS -> { dismissedAt = null }
            PAGE_DOOR_TEST -> testDoors()
        }
        // the automatic test: which app stands in for the car's 360 camera, and the door setting
        i?.getStringExtra("camera_pkg")?.let { pkg ->
            packageManager.getLaunchIntentForPackage(pkg)?.component?.let { vm.prefs.setTarget(BydTarget.CAMERA.name, it.flattenToString()); refreshTargets() }
        }
        i?.getIntExtra("door_mode", -1)?.takeIf { it in 0..2 }?.let { vm.prefs.doorMode = it; refreshSetup() }
        if (i?.getBooleanExtra("door_camera_test", false) == true) HubService.testDoorCamera(this)
        // the automatic test: pages and the first wallpaper found
        when (i?.getStringExtra("open")) {
            "car" -> page = Page.CAR; "wallpaper" -> page = Page.WALLPAPER
            "energy" -> page = Page.ENERGY; "trips" -> page = Page.TRIPS; "awards" -> page = Page.AWARDS
            "routines" -> page = Page.ROUTINES
            "dashboard" -> { page = Page.HOME; io.github.opendrive.byd.ui.CleanNav.turn(io.github.opendrive.byd.ui.CleanNav.DASHBOARD) }
        }
        if (i?.hasExtra("drive_test") == true) io.github.opendrive.byd.ui.DriveTest.on = i.getBooleanExtra("drive_test", false)
        if (i?.hasExtra("demo_charging") == true) io.github.opendrive.byd.vehicle.DemoSource.charging = i.getBooleanExtra("demo_charging", false)
        if (i?.getBooleanExtra("seed_trips", false) == true) io.github.opendrive.byd.vehicle.TripTracker.seedForTest()
        if (i?.getBooleanExtra("first_wallpaper", false) == true) lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { io.github.opendrive.byd.wallpaper.Wallpapers.search("Mountains") }.getOrNull() }
            android.util.Log.i("OpenDriveWallpaper", "search: ${found?.size} pictures")
            found?.firstOrNull()?.let { wallpaper(it) }
        }
        i?.getIntExtra("settings_cat", -1)?.takeIf { it >= 0 }?.let { io.github.opendrive.byd.ui.SettingsNav.cat = it; page = Page.LAUNCHER }
        // the automatic test: another app's widget, added the way the Add button does
        // the automatic test: the "Add to home" picker, and every widget's name in the log
        // the automatic test: a route as Google Maps shows it, and the new home cards
        i?.getStringExtra("fake_nav")?.let { t ->
            if (t.isEmpty()) io.github.opendrive.byd.phone.NavHub.clear("test")
            else io.github.opendrive.byd.phone.NavHub.set(io.github.opendrive.byd.phone.Nav("com.google.android.apps.maps", "test", "300 m", t, "14 min · 9.2 km · 03:58 arrival", null, null))
        }
        i?.getStringExtra("add_card")?.let { k -> page = Page.HOME; boardPlace(k, io.github.opendrive.byd.ui.BoardItem.cardSize(k)); editing = false }
        if (i?.getBooleanExtra("cards_board", false) == true) {
            fun b(id: Int, k: String, x: Int, y: Int, w: Int, h: Int) = io.github.opendrive.byd.ui.BoardItem(id, k, x, y, w, h)
            saveBoard(listOf(
                b(1, "speed", 0, 0, 4, 5), b(2, "trip", 0, 5, 4, 3), b(3, "nav", 4, 0, 5, 4),
                b(4, "flow", 4, 4, 5, 4), b(5, "energy", 9, 0, 3, 4), b(6, "car", 9, 4, 3, 4),
            ))
            page = Page.HOME; editing = false
        }
        if (i?.getBooleanExtra("award_test", false) == true) android.os.Handler(mainLooper).postDelayed({
            io.github.opendrive.byd.service.AwardPopup.show(this, "Early bird", "A trip that starts before 6 in the morning")
        }, 4_000)
        if (i?.getBooleanExtra("default_board", false) == true) saveBoard(io.github.opendrive.byd.ui.BoardItem.defaults(tileKeys))
        if (i?.getBooleanExtra("media_board", false) == true) {
            fun b(id: Int, k: String, x: Int, y: Int, w: Int, h: Int) = io.github.opendrive.byd.ui.BoardItem(id, k, x, y, w, h)
            saveBoard(board.filter { it.page > 0 } + listOf(b(9001, "drive", 0, 0, 4, 8), b(9002, "media", 4, 0, 5, 5), b(9003, "media", 9, 0, 3, 3)))
            page = Page.HOME; editing = false
        }
        if (i?.getBooleanExtra("map_board", false) == true) {
            fun b(id: Int, k: String, x: Int, y: Int, w: Int, h: Int) = io.github.opendrive.byd.ui.BoardItem(id, k, x, y, w, h)
            saveBoard(listOf(b(1, "drive", 0, 0, 4, 8), b(2, "map", 4, 0, 8, 8)))
            page = Page.HOME; editing = false
        }
        if (i?.getBooleanExtra("add_menu", false) == true) {
            io.github.opendrive.byd.ui.Widgets.providers(this).forEach { w ->
                android.util.Log.i("OpenDriveWidgetList", io.github.opendrive.byd.ui.Names.app(this, w.provider.packageName) + " | " +
                    io.github.opendrive.byd.ui.Names.widget(this, w) + " | was: " + runCatching { w.loadLabel(packageManager) }.getOrNull())
            }
            page = Page.HOME; editing = true; picking = Picking.BoardAdd
        }
        if (i?.getBooleanExtra("add_widget", false) == true) {
            val all = io.github.opendrive.byd.ui.Widgets.providers(this)
            val info = all.firstOrNull { "clock" in it.provider.className.lowercase() } ?: all.firstOrNull()
            android.util.Log.i("OpenDriveWidget", "adding ${info?.provider} of ${all.size} widgets")
            info?.let { addWidget(it) }
        }
        // the automatic test runs the Choose path this way
        if (i?.getBooleanExtra("link", false) == true) linkCar()
        if (i?.getBooleanExtra("saver", false) == true) saver = true
        i?.getIntExtra("style", -1)?.takeIf { it in 0..2 }?.let { vm.prefs.style = it; refreshSetup() }
        // the automatic test: a made-up week of car starts, then what OpenDrive learned from it
        if (i?.getBooleanExtra("routine_test", false) == true) {
            io.github.opendrive.byd.routine.Routines.fakeWeek(this, vm.apps.apps.value.take(2).map { it.key to it.label })
            page = Page.ROUTINES
        }
        // the automatic test: split screen (the picker, the car test, two apps side by side)
        if (i?.getBooleanExtra("split_picker", false) == true) { io.github.opendrive.byd.ui.SplitOpen.ask = ""; page = Page.APPS }
        if (i?.getBooleanExtra("byd_home", false) == true) forceBydHome = true
        if (i?.getBooleanExtra("home_fix", false) == true) fix("home")
        if (i?.getBooleanExtra("split_test", false) == true) io.github.opendrive.byd.split.Split.probe(this) { android.util.Log.i("OpenDriveSplit", "probe result: $it") }
        i?.getStringExtra("split_open")?.split(',')?.takeIf { it.size == 2 }?.let {
            android.util.Log.i("OpenDriveSplit", "open: " + io.github.opendrive.byd.split.Split.open(this, it[0], it[1]))
        }
        if (i?.getBooleanExtra("routine_keep", false) == true) {
            io.github.opendrive.byd.routine.Routines.suggestions().forEach { io.github.opendrive.byd.routine.Routines.keep(it) }
            page = Page.ROUTINES
        }
        if (i?.getBooleanExtra("routine_banner", false) == true) {
            io.github.opendrive.byd.routine.Routines.all().firstOrNull()?.let { io.github.opendrive.byd.routine.Routines.later(this, lifecycleScope, it) }
        }
        i?.getIntExtra("theme", -1)?.takeIf { it in 0..3 }?.let { vm.prefs.themeMode = it; refreshSetup() }
        i?.getIntExtra("palette", -1)?.takeIf { it in 0..4 }?.let { vm.prefs.palette = it; refreshSetup() }
        // the automatic test: pretend it is this hour for the sun (morning light, night dark)
        i?.getIntExtra("sun_test", -1)?.takeIf { it in 0..23 }?.let { sunTest = it; sunDay = it in 7..18 }
        i?.getIntExtra("saver_style", -1)?.takeIf { it in 0..3 }?.let { vm.prefs.saverStyle = it; refreshSetup() }
        // the automatic test: install the published version over this one through the car's connection
        if (i?.getBooleanExtra("force_update", false) == true) update(force = true)
        i?.getIntExtra("saver_min", -1)?.takeIf { it >= 0 }?.let { vm.prefs.saverMin = it }
        // the automatic test switches sizes this way
        i?.getIntExtra("size", -1)?.takeIf { it in Od.Sizes.indices }?.let { vm.prefs.uiSize = it; refreshSetup() }
    }

    /** Screensaver: up after [Prefs.saverMin] minutes without a touch; any touch takes it away. */
    private var saver by mutableStateOf(false)
    private var lastTouch = android.os.SystemClock.elapsedRealtime()
    private var waking = false

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        lastTouch = android.os.SystemClock.elapsedRealtime()
        // the touch that wakes the screen does nothing else, from finger down to finger up
        if (saver && ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) { saver = false; waking = true }
        if (waking) {
            if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                waking = false
                // held for a moment: straight to the screensaver's settings
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && ev.eventTime - ev.downTime >= 700) {
                    io.github.opendrive.byd.ui.SettingsNav.cat = 2; page = Page.LAUNCHER
                }
            }
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private suspend fun watchIdle() {
        while (true) {
            delay(5_000)
            val min = vm.prefs.saverMin
            val idle = android.os.SystemClock.elapsedRealtime() - lastTouch
            val reversing = vm.vehicle.state.value.gear?.trim()?.uppercase()?.startsWith("R") == true
            val st = vm.vehicle.state.value
            val moving = vm.prefs.saverParked && st.source == io.github.opendrive.byd.vehicle.VehicleState.Source.BYD && !st.parked
            if (reversing || moving) { saver = false; lastTouch = android.os.SystemClock.elapsedRealtime() }
            else if (!saver && min > 0 && idle >= min * 60_000L && !showSetup && picking == null && !editing) saver = true
        }
    }

    /**
     * The car's own bars (its clock along the top, its buttons along the bottom) are hidden while
     * OpenDrive is on screen; they come back as soon as another app opens. Swipe from an edge to see them briefly.
     */
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        // split screen: the left app is in place, the right one opens at once
        if (isInMultiWindowMode) io.github.opendrive.byd.split.Split.docked()
    }

    private fun applyCarBars() {
        // the car's own bars follow the system setting; the window request below covers plain Android.
        // In split screen they stay as they are: hiding and showing them makes both halves resize (the lag)
        if (isInMultiWindowMode || io.github.opendrive.byd.split.Split.opening) return
        io.github.opendrive.byd.car.CarBars.set(this, vm.prefs.hideCarBars && resumed)
        // DiLink keeps windows out of the strips where its bars were, even with the bars hidden:
        // with the bars hidden, OpenDrive's window takes the whole screen, those strips included
        // (also without the car's connection: then the car keeps its strips and only this window reaches into them)
        val whole = vm.prefs.hideCarBars
        @Suppress("DEPRECATION")
        val flags = android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_OVERSCAN or
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        if (whole) window.addFlags(flags) else window.clearFlags(flags)
        if (android.os.Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (whole) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (vm.prefs.hideCarBars) {
            c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyCarBars()
    }

    private var resumed = false

    override fun onResume() {
        super.onResume()
        resumed = true
        HubService.setAppVisible(true)
        applyCarBars()
        lastTouch = android.os.SystemClock.elapsedRealtime()
        pageCameBack()
        // back from Android's Home question (asked from the Home button in setup): what the car did, in plain words
        if (homeCheckAt > 0 && android.os.SystemClock.elapsedRealtime() - homeCheckAt > 1500) {
            homeCheckAt = 0
            window.decorView.postDelayed({ if (resumed) homeReport() }, 700)
        }
        // back from BYD's Test Tool: if the connection is now on, allow everything without another tap
        if (fromTestTool) {
            fromTestTool = false
            lifecycleScope.launch {
                if (withContext(Dispatchers.IO) { io.github.opendrive.byd.car.CarShell.isOpen() }) { vm.prefs.noCarConnection = false; linkCar() }
                else { refreshSetup(); carConnGuide(null) }
            }
        }
        // the home is drawn first, at once; everything else waits until it is on screen (the Home button
        // from another app must show OpenDrive instantly, not a dark screen while the car is asked things)
        android.view.Choreographer.getInstance().postFrameCallback {
            val shown = android.os.SystemClock.uptimeMillis()
            if (restartAt > 0) android.util.Log.i("OpenDriveSpeed", "home on screen ${shown - restartAt} ms after the Home button")
            restartAt = 0
            window.decorView.post { if (resumed) afterShown() }
        }
    }

    /** When OpenDrive came back from another app (the Home button), to measure how fast it shows. */
    private var restartAt = 0L

    override fun onRestart() {
        restartAt = android.os.SystemClock.uptimeMillis()
        super.onRestart()
    }

    /** What onResume used to do before the first frame: now right after it, and the slow parts off the screen's thread. */
    private fun afterShown() {
        // only passing through while split screen opens: no checks now, the apps get the car to themselves
        if (io.github.opendrive.byd.split.Split.opening) return
        val t0 = android.os.SystemClock.uptimeMillis()
        vm.onResume()
        HubService.sync(this)
        refreshTargets()
        lifecycleScope.launch {
            widgetsOk = withContext(Dispatchers.IO) { widgetsAllowed() }
            setup = withContext(Dispatchers.IO) { computeSetup() }
            // not the Home yet: Android's "which Home app" question, once each time OpenDrive starts
            // (also right after an update, when OpenDrive opens itself on its settings page)
            if (!homeAsked && !withContext(Dispatchers.IO) { isDefaultHome() }) window.decorView.postDelayed({
                if (resumed && !homeAsked && !isDefaultHome()) { homeAsked = true; askHomeAgain() }
            }, 1000)
        }
        android.util.Log.i("OpenDriveSpeed", "after-show work on the screen's thread: ${android.os.SystemClock.uptimeMillis() - t0} ms")
    }

    override fun onPause() {
        // another app is coming up: the car's bars come back for it
        resumed = false
        if (!isInMultiWindowMode && !io.github.opendrive.byd.split.Split.opening) io.github.opendrive.byd.car.CarBars.set(this, false)
        vm.onPause()
        HubService.setAppVisible(false)
        super.onPause()
    }

    private fun refreshSetup() { setup = computeSetup() }

    private fun computeSetup(): Setup {
        val p = vm.prefs
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        return Setup(
            plain = p.noCarConnection && !p.carLinked,
            notifPage = realPage(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
            overlayPage = realPage(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName"))),
            widgetAsk = widgetAsk(),
            isHome = isDefaultHome(),
            linked = p.carLinked,
            widgets = widgetsOk,
            carLive = vm.vehicle.state.value.source == io.github.opendrive.byd.vehicle.VehicleState.Source.BYD,
            homeAddon = runCatching { packageManager.getPackageInfo(HOME_ADDON, 0) }.isSuccess,
            guard = HomeGuardService.isEnabled(this),
            overlay = Settings.canDrawOverlays(this),
            notifications = packageName in NotificationManagerCompat.getEnabledListenerPackages(this),
            replaceHome = p.replaceHome,
            autostart = p.autostart,
            floating = p.floatingButton,
            doorAlert = p.doorMode != 0,
            doorMode = p.doorMode,
            windowReminder = p.windowReminder,
            profiles = profiles.list, profile = profiles.activeId,
            seatReadable = seatReadable, seatSaved = profiles.seat != null, seatMoving = seatMoving, seatNoMove = seatNoMove,
            dockSize = p.dockSize,
            clock24 = p.clock24,
            greeting = p.greeting,
            backdrop = p.backdrop,
            dockLabels = p.dockLabels,
            saverStyle = p.saverStyle,
            saverWeather = p.saverWeather,
            saverCar = p.saverCar,
            saverMedia = p.saverMedia,
            saverDim = p.saverDim,
            saverGlow = p.saverGlow,
            cameraApp = targets[BydTarget.CAMERA],
            showMedia = p.showMedia,
            showMessages = p.showMessages,
            accent = p.accent,
            palette = p.palette,
            size = p.uiSize,
            themeMode = p.themeMode,
            showClimate = p.showClimate,
            hideCarBars = p.hideCarBars,
            barsHidden = p.hideCarBars && checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED,
            menuBottom = p.menuBottom,
            style = p.style,
            startAllowed = usageAllowed(),
            saverMin = p.saverMin,
            saverParked = p.saverParked,
            driveView = p.driveView,
            dockStyle = p.dockStyle, dockBg = p.dockBg, dockClimate = p.dockClimate, dockClock = p.dockClock, dockSettings = p.dockSettings,
            version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty(),
        )
    }

    private fun refreshTargets() {
        lifecycleScope.launch {
            targets = withContext(Dispatchers.IO) { BydTarget.entries.associateWith { Byd.describe(this@MainActivity, it) } }
            refreshSetup()
        }
    }

    // ------------------------------------------------------------ Actions

    override fun go(page: Page) { this.page = page }

    override fun byd(t: BydTarget) {
        // the car's own window, found even when it is hidden inside BYD's software; never a "not found" message
        if (!Byd.open(this, t)) android.util.Log.w("OpenDriveByd", "${t.name}: nothing on this car opened")
    }

    override fun launch(app: AppEntry) {
        vm.apps.launch(app)
        io.github.opendrive.byd.routine.Routines.record("app", app.key, app.label)
        vm.prefs.recentApps = (listOf(app.key) + vm.prefs.recentApps.filter { it != app.key }).take(12)
        recentApps = vm.prefs.recentApps
    }

    /** Apps opened lately, newest first. */
    private var recentApps by mutableStateOf(listOf<String>())

    /** An app's icon on the home: on the app pages after the car's two pages, where there is room. */
    override fun addAppToHome(app: AppEntry) {
        val kind = "app:${app.key}"
        if (board.any { it.kind == kind }) { toast("${app.label} is already on the home"); return }
        val w = io.github.opendrive.byd.ui.BoardItem.APP_W; val h = io.github.opendrive.byd.ui.BoardItem.APP_H
        var page = 2
        var spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(board, w, h, page)
        while (spot == null) { page++; spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(board, w, h, page) }
        // no blank page in between
        val last = (board.maxOfOrNull { it.page } ?: 0)
        if (page > last + 1) { page = last + 1; spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(board, w, h, page) ?: (0 to 0) }
        val id = (board.maxOfOrNull { it.id } ?: 0) + 1
        saveBoard(board + io.github.opendrive.byd.ui.BoardItem(id, kind, spot.first, spot.second, w, h, page))
        toast(if (vm.prefs.style == 2) "${app.label} added to the home" else "${app.label} added to home page ${page + 1}")
    }

    /** Android's page for one app (its storage, permissions, uninstall). */
    override fun appInfo(app: AppEntry) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!(realPage(i) && runCatching { startActivity(i) }.isSuccess)) toast("This car does not open the app's page")
    }

    override fun togglePin(app: AppEntry) = pinKey(app.key)

    override fun fix(what: String) {
        when (what) {
            // BYD blocks Android's own permission pages ("Multimedia system does not support this operation"):
            // every permission comes through the car's own connection instead, all at once
            // like Dudu: the permissions come only through the car's connection. Checked at once (no waiting):
            // switched on -> OpenDrive allows everything itself; off -> the steps to switch it on, never a
            // page the car blocks. The Home question needs no connection at all.
            "notifications", "overlay", "start" -> if (vm.prefs.carLinked) linkCar() else plainFix(what)
            "accessibility", "home", "all", "link" -> lifecycleScope.launch {
                val open = vm.prefs.carLinked || withContext(Dispatchers.IO) { io.github.opendrive.byd.car.CarShell.isOpen() }
                vm.prefs.noCarConnection = !open
                refreshSetup()
                when {
                    open -> linkCar()
                    what == "home" -> if (isDefaultHome()) homeReport() else {
                        homeCheckAt = android.os.SystemClock.elapsedRealtime()
                        if (!askHomeAgain()) askAndroidHome()
                    }
                    else -> if (vm.prefs.triedTestTool || !openTestTool()) carConnGuide(what)
                }
            }
            "googlemap" -> setupGoogleMap(ask = true)
            "settings" -> plainFix("settings")
            "carconn" -> if (vm.prefs.triedTestTool || !openTestTool()) carConnGuide(null)
            "widgets" -> if (widgetAsk()) longToast("When you add a widget, the screen asks once: tick Always and tap Create") else noWidgetAsk()
            "bars" -> { vm.prefs.hideCarBars = true; applyCarBars(); longToast("OpenDrive's home now hides the screen's bars. Swipe from the edge to see them") }
            // the car's data: BYD's own "Advanced permissions" switch, in the car's settings
            "cardata" -> { byd(BydTarget.SETTINGS); longToast("In the car's settings: Basic settings → Advanced permissions → turn on Use advanced permissions") }
        }
    }

    override fun toggle(what: String) {
        val p = vm.prefs
        when (what) {
            "replace_home" -> p.replaceHome = !p.replaceHome
            "autostart" -> p.autostart = !p.autostart
            "floating" -> { p.floatingButton = !p.floatingButton; HubService.sync(this) }
            "window_reminder" -> p.windowReminder = !p.windowReminder
            "window_reminder_test" -> io.github.opendrive.byd.service.WindowReminder.show(this, "front left window and sunroof", vm.vehicle.state.value.windowControl) {
                vm.vehicle.window(null, io.github.opendrive.byd.vehicle.WindowCmd.CLOSE)
            }
            "door_alert" -> p.doorMode = if (p.doorMode == 0) 2 else 0
            "door_0", "door_1", "door_2" -> p.doorMode = what.last().digitToInt()
            "dock_0", "dock_1", "dock_2" -> p.dockSize = what.last().digitToInt()
            "dock_labels" -> p.dockLabels = !p.dockLabels
            "dock_style_0", "dock_style_1" -> p.dockStyle = what.last().digitToInt()
            "dock_bg_0", "dock_bg_1", "dock_bg_2" -> p.dockBg = what.last().digitToInt()
            "dock_climate" -> p.dockClimate = !p.dockClimate
            "wallpaper_builtin", "wallpaper_builtin_1", "wallpaper_builtin_2", "wallpaper_builtin_3" -> {
                p.builtinWp = what.last().digitToIntOrNull() ?: 1
                lifecycleScope.launch {
                    loadWallpapers()
                    if (wallpaper != null) { vm.prefs.backdrop = 3; refreshSetup(); page = Page.HOME }
                }
                return
            }
            "dock_clock" -> p.dockClock = !p.dockClock
            "dock_settings" -> p.dockSettings = !p.dockSettings
            "clock24" -> p.clock24 = !p.clock24
            "greeting" -> p.greeting = !p.greeting
            "backdrop_0", "backdrop_1", "backdrop_2" -> p.backdrop = what.last().digitToInt()
            "backdrop_3" -> if (wallpaper != null) p.backdrop = 3 else { page = Page.WALLPAPER; return }
            "stock_home" -> { openStockHome(); return }
            "saver_style_0", "saver_style_1", "saver_style_2", "saver_style_3" -> p.saverStyle = what.last().digitToInt()
            "saver_dim_0", "saver_dim_1", "saver_dim_2" -> p.saverDim = what.last().digitToInt()
            "saver_weather" -> p.saverWeather = !p.saverWeather
            "saver_car" -> p.saverCar = !p.saverCar
            "saver_media" -> p.saverMedia = !p.saverMedia
            "saver_glow" -> p.saverGlow = !p.saverGlow
            "saver_preview" -> { saver = true; return }
            "door_camera_test" -> { HubService.testDoorCamera(this); return }
            "show_media" -> p.showMedia = !p.showMedia
            "show_messages" -> p.showMessages = !p.showMessages
            "show_climate" -> p.showClimate = !p.showClimate
            "style_0", "style_1", "style_2" -> p.style = what.last().digitToInt()
            "menu_bottom" -> p.menuBottom = true
            "menu_side" -> p.menuBottom = false
            "hide_car_bars" -> { p.hideCarBars = !p.hideCarBars; applyCarBars() }
            "saver_0", "saver_1", "saver_2", "saver_5", "saver_10", "saver_15", "saver_30" -> { p.saverMin = what.substringAfter('_').toInt(); lastTouch = android.os.SystemClock.elapsedRealtime() }
            "saver_parked" -> p.saverParked = !p.saverParked
            "drive_view" -> p.driveView = !p.driveView
            "size_0", "size_1", "size_2", "size_3", "size_4" -> p.uiSize = what.last().digitToInt()
            "theme_0", "theme_1", "theme_2", "theme_3" -> p.themeMode = what.last().digitToInt()
            "palette_0", "palette_1", "palette_2", "palette_3", "palette_4" -> p.palette = what.last().digitToInt()
            "reset_tiles" -> { tileKeys = Prefs.DEFAULT_TILES; p.homeTiles = Prefs.DEFAULT_TILES; toast("Home tiles reset") }
        }
        refreshSetup()
    }

    /** The car's own BYD home screen, found among the home apps on this car (not OpenDrive). */
    private fun stockHome(): android.content.ComponentName? {
        val homes = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_ALL)
            .map { it.activityInfo }
            .filter { it.packageName != packageName && it.packageName != HOME_ADDON && it.packageName != "com.android.settings" }
        val pick = homes.firstOrNull { "byd" in it.packageName.lowercase() } ?: homes.firstOrNull { "launcher" in it.packageName.lowercase() } ?: homes.firstOrNull()
        return pick?.let { android.content.ComponentName(it.packageName, it.name) }
    }

    /** "BYD Home": the car's own home screen, left up until the Home button brings OpenDrive back. */
    private fun openStockHome() {
        val c = stockHome() ?: run { toast("The car's own home screen was not found"); return }
        HubService.visitStock()
        val ok = runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).setComponent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        android.util.Log.i("OpenDriveCar", "BYD Home: ${c.flattenToShortString()} opened=$ok")
        if (ok) toast("The car's own home. Press the Home button to come back to OpenDrive") else toast("The car did not open its own home screen")
    }

    /** Opens the first of [tries] the car has; returns the one that opened, or null. */
    private fun openFirst(tries: List<Intent>): Intent? = tries.firstOrNull { i ->
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        realPage(i) && runCatching { startActivity(i) }.isSuccess
    }

    /**
     * True when Android has a real page for this. BYD's settings app answers many of Android's
     * settings pages with its own "not supported" screen (an activity named UnsupportActivity), and
     * opening that still counts as success, so the page it would open is checked by name first.
     */
    private fun realPage(i: Intent): Boolean = runCatching {
        val info = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return@runCatching false
        val fake = info.name.contains("unsupport", ignoreCase = true) || info.name.contains("notsupport", ignoreCase = true)
        android.util.Log.i("OpenDrivePage", "${i.action ?: i.component?.className} -> ${info.packageName}/${info.name}${if (fake) " (car's not-supported screen)" else ""}")
        !fake
    }.getOrDefault(false)


    /**
     * Sets OpenDrive Home as the car's home app through the car's own system connection (see
     * CarShell): the car asks once "Allow USB debugging?", and from then on OpenDrive can set the
     * home, allow widgets, music and messages by itself. If the car has that connection switched
     * off, Android's own "default home app" question is the fallback.
     */
    private var linking = false
    private fun linkCar() {
        if (linking) return
        linking = true
        enableHomeEntry()
        toast("Connecting to the car…")
        lifecycleScope.launch {
            val cmds = io.github.opendrive.byd.car.CarShell.home(packageName) + io.github.opendrive.byd.car.CarShell.extras(packageName)
            val r = withContext(Dispatchers.IO) {
                val first = io.github.opendrive.byd.car.CarShell.run(
                    this@MainActivity, cmds,
                    onAsk = { runOnUiThread { longToast("The car now asks \"Allow USB debugging?\": tick Always allow, then tap Allow") } },
                )
                // no debugging connection: screens with a root shell can do the same through it
                if (first is io.github.opendrive.byd.car.CarShell.Outcome.Closed)
                    io.github.opendrive.byd.car.CarShell.runRoot(cmds)?.also { runOnUiThread { longToast("If the screen asks to allow root access for OpenDrive, tap Allow") } } ?: first
                else first
            }
            linking = false
            android.util.Log.i("OpenDriveCar", r.toString())
            if (r is io.github.opendrive.byd.car.CarShell.Outcome.Done) { vm.prefs.carLinked = true; setupGoogleMap(ask = false) }
            if (r is io.github.opendrive.byd.car.CarShell.Outcome.Closed) vm.prefs.noCarConnection = true
            widgetsOk = widgetsAllowed()
            refreshSetup()
            applyCarBars()
            report(r)
        }
    }

    /** What the car allowed, in plain words, so nothing is left to guess. */
    private fun report(r: io.github.opendrive.byd.car.CarShell.Outcome) {
        val ok = "✓"; val no = "✗"
        val bars = io.github.opendrive.byd.car.CarBars.canControl(this)
        val conn = when (r) {
            is io.github.opendrive.byd.car.CarShell.Outcome.Done -> "$ok The car allowed OpenDrive's connection"
            io.github.opendrive.byd.car.CarShell.Outcome.NotAllowed -> "$no The car did not allow it. Tap Choose again; when the car asks \"Allow USB debugging?\", tick Always allow and tap Allow"
            io.github.opendrive.byd.car.CarShell.Outcome.Closed -> "$no The car's internal connection (wireless debugging) is switched off on this car"
            is io.github.opendrive.byd.car.CarShell.Outcome.Failed -> "$no The car's connection failed: ${r.why}"
        }
        val text = buildString {
            appendLine(conn); appendLine()
            appendLine(if (bars) "$ok The car's top bar and bottom buttons hide on OpenDrive's home"
                else if (vm.prefs.hideCarBars) "• OpenDrive asks Android to hide its bar on the home; swipe from the bottom edge to see it"
                else "• Android's bar stays on OpenDrive's home")
            carInfo?.let { appendLine(); append("Car: ${it.model}  ·  ${it.software}  ·  Android ${it.android}") }
            // how much of the screen OpenDrive's window really gets
            val real = android.graphics.Point().also { @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealSize(it) }
            appendLine(); append("Screen: OpenDrive ${window.decorView.width} x ${window.decorView.height} of ${real.x} x ${real.y}")
        }
        android.util.Log.i("OpenDriveCar", "report:\n$text\n${(r as? io.github.opendrive.byd.car.CarShell.Outcome.Done)?.output.orEmpty()}")
        val d = android.app.AlertDialog.Builder(this).setTitle("Car connection").setMessage(text)
        if (!isDefaultHome()) d.setPositiveButton("Make OpenDrive the Home") { _, _ -> if (!askHomeAgain()) askAndroidHome() }.setNegativeButton("Later", null)
        else d.setPositiveButton("OK", null)
        d.show()
    }

    /**
     * The car's connection is switched off: the steps to switch it on (the car's own engineering menu),
     * and Android's own page for [what] as a last try (many BYD screens block those pages).
     */
    private var fromTestTool = false

    /**
     * BYD's own Test Tool (the screen with "Wireless adb debug switch"), opened directly the way Dudu's
     * BYD edition opens it: no dialer code and no password where the car allows it. False when this
     * car does not let other apps open it.
     */
    private fun openTestTool(): Boolean {
        val i = Intent().setClassName("com.byd.byddevelopmenttools", "com.byd.byddevelopmenttools.LogControlAndTestToolsActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val ok = runCatching { startActivity(i) }.isSuccess
        android.util.Log.i("OpenDriveCar", "test tool opened=$ok")
        if (ok) {
            fromTestTool = true
            vm.prefs.triedTestTool = true
            longToast("Turn on \"Wireless adb debug switch\" and \"Debug mode when USB is connected\", then come back to OpenDrive")
        }
        return ok
    }

    private fun carConnGuide(what: String?) {
        val d = android.app.AlertDialog.Builder(this).setTitle("Turn on the car's connection")
                .setMessage(
                    connStatus() + "\n\n" +
                    "If the switch in Test Tool would not stay on, the car's software is locked: it unlocks with the code from Way 1.\n\n" +
                        "Way 1 (the password screen you saw):\n" +
                        "1. Pair your phone with the car by Bluetooth. In the car's Phone app, dial *#91532547#*\n" +
                        "2. The car shows its IMEI number and a text box.\n" +
                        "3. On your phone, open kinex.lexwah.com (Install section) or modhub24.com/tools, type that IMEI and get the codes. The car's clock must be right.\n" +
                        "4. Type one code in the car's box and press 进入 (Enter).\n" +
                        "5. Open Test Tool. Turn on \"Wireless adb debug switch\", \"Debug mode when USB is connected\" and, if it is there, the ADB state memory switch. Touch nothing else.\n\n" +
                        "Way 2 (older software): car settings → Version management → tap the words \"Reset to factory default\" 10 times. Only the words: if a reset question appears, tap Cancel. Then turn on the same switches.\n\n" +
                        "Then come back to OpenDrive and tap Allow everything. When the car asks \"Allow USB debugging?\", tick Always allow and tap Allow. OpenDrive then makes itself the Home and turns on every permission by itself."
                )
            .setPositiveButton("Open car settings") { _, _ -> byd(BydTarget.SETTINGS) }
        if (what != null && what != "all" && what != "link") d.setNeutralButton("Try Android's page") { _, _ -> plainFix(what) }
        d.setNegativeButton("Close", null).show()
    }

    /** What this car shows about its debugging connection right now, so a photo of it shows why it is off. */
    private fun connStatus(): String {
        fun prop(k: String) = runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, k) as String
        }.getOrNull().orEmpty().ifEmpty { "-" }
        val usb = runCatching { Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) }.getOrDefault(-1)
        val port = io.github.opendrive.byd.car.CarShell.port
        val open = io.github.opendrive.byd.car.CarShell.isOpenNow
        return "Now on this car: debugging ${if (usb == 1) "on" else "off"} · wireless port ${prop("service.adb.tcp.port")}/${prop("persist.adb.tcp.port")} · " +
            "connection on $port ${if (open) "open" else "closed"}" +
            (if (usb == 1 && !open) "\nDebugging is on but the wireless part is off: in Test Tool it is \"Wireless adb debug switch\". After switching it, restart the car once." else "")
    }

    /** Screens without the car's connection: each permission on Android's own page. */
    private fun plainFix(what: String) {
        val app = android.net.Uri.parse("package:$packageName")
        fun cls(c: String) = Intent().setClassName("com.android.settings", "com.android.settings.$c")
        // OpenDrive's own app page (all its permissions) and Android's Settings app: always offered
        val last = listOf(
            "OpenDrive's app page (its permissions)" to Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
            "Android Settings app" to cls("Settings"),
            "Android Settings" to Intent(Settings.ACTION_SETTINGS),
        )
        // the Home button's own question only when no home app is set yet (else it just opens that home)
        val homeAsk = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName.let { it == null || it == "android" || it.contains("resolver") }
        when (what) {
            "home" -> if (!askHomeAgain()) pickPage("Home button opens OpenDrive", "Choose OpenDrive and tap Always. On the Default apps page: Home app → OpenDrive.",
                (if (homeAsk) listOf("Android's \"Complete action using\" question" to Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) else emptyList()) + listOf(
                    "Home app page" to Intent(Settings.ACTION_HOME_SETTINGS),
                    "Default apps page" to Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
                ) + last)
            "notifications" -> pickPage("Song names and messages", "Turn on OpenDrive, then press Back.", listOf(
                "Notification access page" to Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Notification access (Settings app)" to cls("Settings\$NotificationAccessSettingsActivity"),
            ) + last)
            "overlay" -> pickPage("Floating Home button", "Turn on OpenDrive in Display over other apps, then press Back.", listOf(
                "Display over other apps (OpenDrive)" to Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app),
                "Display over other apps page" to Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                "Display over other apps (Settings app)" to cls("Settings\$OverlaySettingsActivity"),
            ) + last)
            "start" -> pickPage("Open when the car starts", "Turn on OpenDrive in Usage access, then press Back. With OpenDrive as the Home this is not needed.", listOf(
                "Usage access page" to Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                "Usage access (Settings app)" to cls("Settings\$UsageAccessSettingsActivity"),
            ) + last)
            "settings" -> pickPage("Android settings", "Go to Apps → OpenDrive and tick what you need.", last)
            else -> linkCar()
        }
    }

    /**
     * Makes Android ask "Complete action using" for the Home button again, even when the car's home
     * was chosen with Always: a second home entry is switched on for a moment, which makes Android
     * forget the choice, then the Home question is opened and the extra entry switched off again.
     */
    private fun askHomeAgain(): Boolean = runCatching {
        enableHomeEntry()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val now = packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        val chosen = now != null && now.packageName != "android" && !now.name.contains("Resolver", ignoreCase = true)
        android.util.Log.i("OpenDriveHome", "home now: ${now?.packageName}/${now?.name}, chosen=$chosen")
        // the open-source launchers' way (Olauncher's resetDefaultLauncher): a second Home entry switched
        // on for a moment makes Android drop any Home chosen with Always, so its own "which Home app"
        // question opens; the entry is switched off again before the list is shown
        val extra = android.content.ComponentName(this, "$packageName.AskHome")
        packageManager.setComponentEnabledSetting(extra, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        if (bydHome()) {
            // BYD's DiLink: its Home button uses BYD's own category. Exactly what Dudu's BYD edition does
            // ("Set default launcher"): Android's own chooser, opened for that category
            val ask = Intent(Intent.ACTION_MAIN).addCategory(HOME_ONLY).addCategory(Intent.CATEGORY_DEFAULT)
                .setClassName("android", "com.android.internal.app.ResolverActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { startActivity(ask) }.isSuccess
            android.util.Log.i("OpenDriveHome", "BYD home question (HOME_ONLY) opened=$ok")
            if (!ok) startActivity(home)
        } else startActivity(home)
        packageManager.setComponentEnabledSetting(extra, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        longToast("Choose OpenDrive, then tap Always")
    }.onFailure { android.util.Log.w("OpenDriveHome", "ask again failed", it) }.isSuccess

    /**
     * The Android pages that can give a permission, as a list to choose from: the car blocks some
     * of them, so if one does not open (or opens the wrong screen), the next one can be tried.
     */
    private fun pickPage(title: String, hint: String, pages: List<Pair<String, Intent>>) {
        val ok = pages.filter { realPage(it.second) }
        if (ok.isEmpty()) { blocked(title); return }
        tryPages(title, hint, ok)
    }

    /** A page that was opened, to see if the car sends it straight back (it blocks many Android pages). */
    private var pagePending: Triple<String, String, List<Pair<String, Intent>>>? = null
    private var pageOpenedAt = 0L

    /** Opens the first page; if the car closes it at once, [onResume] goes on with the next one. */
    private fun tryPages(title: String, hint: String, pages: List<Pair<String, Intent>>) {
        var rest = pages
        while (rest.isNotEmpty()) {
            val page = rest.first(); rest = rest.drop(1)
            if (runCatching { startActivity(Intent(page.second).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
                pagePending = Triple(title, hint, rest)
                pageOpenedAt = android.os.SystemClock.elapsedRealtime()
                longToast(hint)
                return
            }
        }
        blocked(title)
    }

    /** Called when OpenDrive comes back: a page that came back within 3 seconds was blocked by the car. */
    private fun pageCameBack() {
        val p = pagePending ?: return
        pagePending = null
        if (android.os.SystemClock.elapsedRealtime() - pageOpenedAt > 3000) return
        android.util.Log.i("OpenDrivePage", "blocked by the car, trying the next page for ${p.first}")
        tryPages(p.first, p.second, p.third)
    }

    /** Every Android page for this was blocked: say so plainly instead of an error. */
    private fun blocked(title: String) {
        android.app.AlertDialog.Builder(this).setTitle(title)
            .setMessage("Your car blocks Android's page for this, so it cannot be ticked by hand on this car.\n\n" +
                "Only the car's own connection can turn it on: tap Turn on next to Car connection and follow the steps. " +
                "Everything else in OpenDrive works without it.")
            .setPositiveButton("Car connection steps") { _, _ -> fix("carconn") }
            .setNegativeButton("OK", null).show()
    }

    /**
     * Without the car's connection: Android's own question. Pressing Home shows "Complete action
     * using"; choose OpenDrive and tap Always. The Home-app settings page is tried first.
     */
    private fun askAndroidHome() {
        longToast("Choose OpenDrive, then tap Always")
        // Android's own "Complete action using" question first: BYD blocks its settings pages
        // without saying so, which made the Home-app page look like it opened
        val opened = openFirst(listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Settings.ACTION_HOME_SETTINGS),
        ))
        if (opened == null) longToast("Press the Home button, choose OpenDrive and tap Always")
    }

    private var homeCheckAt = 0L

    /** Home check: what the Home button opens and why, so a photo of it shows the cause on this car. */
    private fun homeReport() {
        val pm = packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val now = runCatching { pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo }.getOrNull()
        val all = runCatching { pm.queryIntentActivities(home, 0) }.getOrDefault(emptyList())
        fun label(a: android.content.pm.ActivityInfo) = runCatching { a.loadLabel(pm).toString() }.getOrDefault(a.packageName)
        val entry = runCatching { pm.getComponentEnabledSetting(android.content.ComponentName(this, "$packageName.Home")) }.getOrDefault(-1)
        val isHome = now?.packageName == packageName
        val asks = now == null || now.packageName == "android" || now.name.contains("Resolver", true)
        val text = buildString {
            appendLine(when {
                isHome -> "✓ The Home button opens OpenDrive"
                asks -> "• The Home button now asks which Home app: press it, choose OpenDrive and tap Always"
                else -> "✗ The Home button opens ${label(now!!)} (${now.packageName})"
            })
            appendLine()
            appendLine("OpenDrive's Home entry: " + when (entry) { 1 -> "on"; 2 -> "OFF"; 0 -> "default (off in the install file)"; else -> "unknown" })
            appendLine("Home apps on this car (${all.size}):")
            all.forEach { r -> appendLine("  • ${label(r.activityInfo)}  —  ${r.activityInfo.packageName}  (priority ${r.priority})") }
            val only = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(HOME_ONLY), 0) }.getOrDefault(emptyList())
            val onlyNow = runCatching { pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(HOME_ONLY), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo }.getOrNull()
            appendLine("BYD Home list (${only.size}):" + if (only.isEmpty()) " none" else "")
            only.forEach { r -> appendLine("  • ${label(r.activityInfo)}  —  ${r.activityInfo.packageName}") }
            if (only.isNotEmpty()) appendLine("BYD Home button opens: " + (onlyNow?.let { "${label(it)} (${it.packageName})" } ?: "asks"))
            appendLine()
            append("Android ${android.os.Build.VERSION.RELEASE}  ·  ${android.os.Build.DISPLAY}")
        }
        android.util.Log.i("OpenDriveHome", "home check:\n$text")
        val d = android.app.AlertDialog.Builder(this).setTitle("Home check").setMessage(text)
        if (!isHome) d.setPositiveButton("Ask again") { _, _ -> homeCheckAt = android.os.SystemClock.elapsedRealtime(); if (!askHomeAgain()) askAndroidHome() }
            .setNegativeButton("Close", null)
        else d.setPositiveButton("OK", null)
        d.show()
    }

    /** Android's Home question was shown since OpenDrive started (not asked again until the next start). */
    private var homeAsked = false

    /** True when the Home button opens OpenDrive (on BYD, for BYD's own Home category too). */
    private fun isDefaultHome(): Boolean = runCatching {
        fun opens(cat: String) = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(cat), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
        // on BYD the Home button follows BYD's own category: that answering OpenDrive is enough
        if (bydHome()) opens(HOME_ONLY) else opens(Intent.CATEGORY_HOME)
    }.getOrDefault(false)

    /** BYD's private Home category: on DiLink the Home button opens what answers it. */
    private val HOME_ONLY = "android.intent.category.HOME_ONLY"

    /** This screen has BYD's own Home category (another app, BYD's home, answers it). */
    private fun bydHome(): Boolean = forceBydHome || runCatching {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(HOME_ONLY), 0).any { it.activityInfo.packageName != packageName }
    }.getOrDefault(false)

    /** Test screens have no BYD home: the test turns BYD's way on to check it. */
    private var forceBydHome = false

    /** OpenDrive's Home entry: off in the install file (the car's installer refuses Home apps), switched on here. */
    private fun enableHomeEntry() = runCatching {
        packageManager.setComponentEnabledSetting(
            android.content.ComponentName(this, "$packageName.Home"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
    }

    /** Widgets allowed, checked when OpenDrive comes up and after the car's connection (not every second). */
    private var widgetsOk = false


    /** True when Android's "allow this widget" question really exists on this car. */
    private fun widgetAsk(): Boolean = realPage(Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND))

    override fun permissions() { refreshSetup(); showSetup = true }

    /** OpenDrive may see which app is in front (given by the car's connection, or by hand in Android's settings). */
    private fun usageAllowed(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        getSystemService(android.app.AppOpsManager::class.java)
            .checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == android.app.AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** True when OpenDrive may place any app's widget without asking (granted by the car's connection). */
    private fun widgetsAllowed(): Boolean = runCatching {
        val info = io.github.opendrive.byd.ui.Widgets.providers(this).firstOrNull() ?: return@runCatching false
        val host = io.github.opendrive.byd.ui.Widgets.host(this)
        val id = host.allocateAppWidgetId()
        val ok = io.github.opendrive.byd.ui.Widgets.manager(this).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        host.deleteAppWidgetId(id)
        ok
    }.getOrDefault(false)

    private fun longToast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show()

    override fun window(index: Int?, cmd: Int) = vm.vehicle.window(index, cmd)
    override fun carSet(ctl: Ctl, value: Int) {
        when (vm.vehicle.set(ctl, value)) {
            VehicleRepository.Refusal.MOVING -> toast("Only when the car is parked")
            VehicleRepository.Refusal.UNSUPPORTED -> toast("This car does not have that")
            else -> {}
        }
    }
    override fun roofStop(ctl: Ctl) = vm.vehicle.roofStop(ctl)
    // ---- driver profiles and seat memory ----

    private val profiles by lazy { io.github.opendrive.byd.Profiles(this) }
    private val seatMem by lazy { io.github.opendrive.byd.vehicle.SeatMemory.create(this) }
    private var seatReadable = false
    @Volatile private var seatMoving = false
    private var seatNoMove = false
    @Volatile private var seatStopAsked = false
    /** "Who's driving?" at the car's start, when there are two or more profiles. */
    private var askDriver by mutableStateOf(false)

    private fun comfortNow(): Map<Ctl, Int> {
        val st = vm.vehicle.state.value
        return io.github.opendrive.byd.Profiles.COMFORT.filter { it in st.writable }.mapNotNull { c -> st[c]?.let { c to it } }.toMap()
    }

    /** Looks once whether this car reports the seat position. */
    private fun checkSeat() = lifecycleScope.launch(Dispatchers.IO) {
        val ok = seatMem?.current() != null
        withContext(Dispatchers.Main) { if (ok != seatReadable) { seatReadable = ok; refreshSetup() } }
    }

    override fun profilePick(id: String) {
        askDriver = false
        if (id == profiles.activeId) return
        val send = profiles.switchTo(id, comfortNow())
        vm.apps.reloadPins()
        val st = vm.vehicle.state.value
        lifecycleScope.launch(Dispatchers.IO) {
            for ((c, v) in send) if (c in st.writable && st[c] != v) { vm.vehicle.set(c, v); delay(300) }
        }
        toast("${profiles.active?.name ?: "Profile"} is driving")
        recreate()
    }

    override fun profileAdd(name: String) {
        val first = profiles.list.isEmpty()
        val p = profiles.add(name)
        toast(if (first) "${p.name} is driving now. Add the next driver the same way" else "${p.name} added: a copy of how OpenDrive looks now. Pick it, then change anything")
        refreshSetup()
    }

    override fun profileRename(id: String, name: String) { profiles.rename(id, name); refreshSetup() }

    override fun profileDelete(id: String) {
        val wasActive = id == profiles.activeId
        profiles.delete(id)
        if (wasActive) profiles.activeId?.let { next -> profiles.switchTo(next, emptyMap()); vm.apps.reloadPins(); recreate(); return }
        refreshSetup()
    }

    override fun seatSave() {
        if (profiles.list.isEmpty()) profiles.add("Me")
        lifecycleScope.launch(Dispatchers.IO) {
            val pos = seatMem?.current()
            withContext(Dispatchers.Main) {
                if (pos == null) toast("This car does not report the seat position")
                else { profiles.seat = pos; seatNoMove = false; toast("Seat position saved for ${profiles.active?.name ?: "you"}") }
                refreshSetup()
            }
        }
    }

    override fun seatMove() {
        val target = profiles.seat ?: return toast("Save a seat position first")
        val mem = seatMem ?: return toast("This car does not report the seat position")
        if (seatMoving) return
        fun parked() = vm.vehicle.state.value.let { it.parked && it.gear != "R" }
        if (!parked()) return toast("Only when the car is in P")
        seatMoving = true; seatStopAsked = false; refreshSetup()
        lifecycleScope.launch(Dispatchers.IO) {
            val before = mem.current()
            val accepted = mem.apply(target) { parked() && !seatStopAsked }
            var msg: String
            if (!accepted) msg = if (seatStopAsked) "Stopped" else "The car did not take the seat position"
            else {
                var moved = false; var last = before; var still = 0; var t = 0
                msg = "Seat in place"
                while (t < 30_000) {
                    delay(500); t += 500
                    if (seatStopAsked) { mem.stop(); msg = "Stopped"; break }
                    if (!parked()) { mem.stop(); msg = "Stopped: the car is not in P"; break }
                    val now = mem.current() ?: break
                    val step = last != null && io.github.opendrive.byd.vehicle.SeatMemory.moved(last, now)
                    if (step) { moved = true; still = 0 } else still++
                    last = now
                    if (moved && still >= 3) break
                    if (!moved && t >= 5_000) { msg = "Your car took the command but did not move the seat"; withContext(Dispatchers.Main) { seatNoMove = true }; break }
                }
            }
            withContext(Dispatchers.Main) { seatMoving = false; toast(msg); refreshSetup() }
        }
    }

    override fun seatStop() {
        seatStopAsked = true
        lifecycleScope.launch(Dispatchers.IO) { seatMem?.stop() }
    }

    override fun leaveCar() {
        val done = vm.vehicle.leaveCar()
        toast(if (done.isEmpty()) "Nothing to close on this car" else done.joinToString(", ").replaceFirstChar { it.uppercase() })
    }

    override fun climate(op: String) {
        val v = vm.vehicle
        val st = v.state.value
        // without readings from the car there is nothing to control here: open the car's own climate window
        if (op == "open" || st.climate.on == null) { byd(BydTarget.CLIMATE); return }
        if (op.startsWith("fan_")) { op.removePrefix("fan_").toIntOrNull()?.let { v.changeFan(it - (st.climate.fanLevel ?: 0)) }; return }
        when (op) {
            "power" -> v.toggleClimate()
            "ac" -> v.toggleCompressor()
            "recirc" -> v.toggleRecirculation()
            "fan+" -> v.changeFan(1)
            // passenger follows the driver's temperature
            "sync" -> {
                val d = st.climate.driverTempC; val p = st.climate.passengerTempC
                if (d != null && p != null && d != p) v.changeTemp(false, d - p)
            }
            "scene_cool" -> { v.scene(VehicleRepository.Scene.COOL); toast("Cooling down") }
            "scene_warm" -> { v.scene(VehicleRepository.Scene.WARM); toast("Warming up") }
            "scene_clear" -> { v.scene(VehicleRepository.Scene.CLEAR); toast("Clearing the windscreen") }
            "mode_1", "mode_2", "mode_3", "mode_4", "mode_5" -> v.setWindMode(op.last().digitToInt())
            "seat_heat_d", "seat_heat_p", "seat_vent_d", "seat_vent_p", "wheel_heat" -> {
                val ctl = when (op) {
                    "seat_heat_d" -> Ctl.SEAT_HEAT_DRIVER; "seat_heat_p" -> Ctl.SEAT_HEAT_PASS
                    "seat_vent_d" -> Ctl.SEAT_VENT_DRIVER; "seat_vent_p" -> Ctl.SEAT_VENT_PASS
                    else -> Ctl.WHEEL_HEAT
                }
                // each tap steps up a level, then back to off
                v.set(ctl, ((st[ctl] ?: 0) + 1) % (ctl.max + 1))
            }
            "fan-" -> v.changeFan(-1)
            "temp+" -> v.changeBothTemps(.5f)
            "temp-" -> v.changeBothTemps(-.5f)
            "temp_d+" -> v.changeTemp(true, .5f)
            "temp_d-" -> v.changeTemp(true, -.5f)
            "temp_p+" -> v.changeTemp(false, .5f)
            "temp_p-" -> v.changeTemp(false, -.5f)
            "auto", "defrost_front", "defrost_rear" -> {
                val ctl = when (op) { "auto" -> Ctl.AC_AUTO; "defrost_front" -> Ctl.DEFROST_FRONT; else -> Ctl.DEFROST_REAR }
                if (v.set(ctl, if ((st[ctl] ?: 0) > 0) 0 else 1) != null) byd(BydTarget.CLIMATE)
            }
        }
    }

    override fun pickTarget(t: BydTarget) { picking = Picking.Target(t) }

    /** Loads the wallpaper: OpenDrive's own pictures (by the choice in [Prefs.builtinWp]) or the saved one. */
    private suspend fun loadWallpapers() {
        val W = io.github.opendrive.byd.wallpaper.Wallpapers
        val b = vm.prefs.builtinWp
        // the picture at the screen's own size, never larger (less for the car's screen to draw)
        val w = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels).coerceIn(640, 1920)
        val (main, day) = withContext(Dispatchers.IO) {
            when (b) {
                1 -> W.builtIn(this@MainActivity, "dusk", w) to W.builtIn(this@MainActivity, "day", w)
                2 -> W.builtIn(this@MainActivity, "dusk", w) to null
                3 -> W.builtIn(this@MainActivity, "day", w) to null
                else -> W.load(this@MainActivity, w) to null
            }
        }
        wallpaper = main?.asImageBitmap(); wallpaperDay = day?.asImageBitmap(); builtinWp = b.coerceAtLeast(0)
    }

    /** Downloads the picture, keeps it and shows it behind everything; null takes the wallpaper away. */
    override fun wallpaper(p: io.github.opendrive.byd.wallpaper.WebPicture?) {
        if (p == null) {
            io.github.opendrive.byd.wallpaper.Wallpapers.remove(this)
            wallpaper = null; wallpaperDay = null
            vm.prefs.builtinWp = 0; builtinWp = 0
            if (vm.prefs.backdrop == 3) vm.prefs.backdrop = 0
            refreshSetup(); toast("Wallpaper removed"); return
        }
        toast("Downloading the wallpaper…")
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                io.github.opendrive.byd.wallpaper.Wallpapers.download(this@MainActivity, p)?.let { io.github.opendrive.byd.wallpaper.Wallpapers.load(this@MainActivity, maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels).coerceIn(640, 1920)) }
            }
            if (bmp == null) { toast("The wallpaper did not download. Check the car's internet connection"); return@launch }
            wallpaper = bmp.asImageBitmap(); wallpaperDay = null
            vm.prefs.builtinWp = 0; builtinWp = 0
            vm.prefs.backdrop = 3
            refreshSetup()
            android.util.Log.i("OpenDriveWallpaper", "wallpaper set: ${p.title}")
            page = Page.HOME
        }
    }

    override fun open(p: Pin) = when (p) {
        is Pin.Car -> byd(p.t)
        is Pin.App -> launch(p.app)
    }

    override fun editTile(index: Int) { picking = Picking.Tile(index) }
    override fun addToDock() { picking = Picking.Dock }

    override fun moveInDock(key: String, dir: Int) = vm.apps.movePin(key, dir)

    override fun removeFromDock(key: String) {
        if (key in vm.apps.pinned.value) vm.apps.togglePin(key)
        toast("Removed from the dock")
    }

    override fun pinKey(key: String) {
        val now = vm.apps.togglePin(key)
        val name = Pin.of(key, vm.apps.apps.value.associateBy { it.key })?.title ?: "It"
        toast(if (now) "$name pinned to the dock" else "$name removed from the dock")
    }

    override fun setAccent(index: Int) {
        vm.prefs.accent = index
        Od.Accent = Od.Accents[index].second
        refreshSetup()
    }

    /**
     * The car lets only its browser online, so OpenDrive never tries GitHub itself here: one tap
     * hands the newest APK straight to Chrome, which downloads it; tapping the download installs it.
     */
    /**
     * One tap: OpenDrive downloads its newest version itself and the car's connection installs it,
     * then OpenDrive opens again on the new version. Without the car's connection: Chrome, as before.
     */
    override fun update() = update(force = false)

    private fun update(force: Boolean) {
        if (update is Updater.State.Downloading || update is Updater.State.Installing) return
        lifecycleScope.launch {
            update = Updater.State.Checking
            val found = Updater.check(this@MainActivity)
            if (found is Updater.State.UpToDate && !force) { update = found; toast("OpenDrive is up to date"); return@launch }
            val url = (found as? Updater.State.Available)?.url ?: Updater.APK_URL
            update = Updater.State.Downloading(0)
            val apk = Updater.download(this@MainActivity, url, onProgress = { update = Updater.State.Downloading(it) },
                onError = { why -> android.util.Log.i("OpenDriveCar", "update: $why"); runOnUiThread { toast(why) } })
            android.util.Log.i("OpenDriveCar", "update: found $found, downloaded ${apk?.length()} bytes")
            if (apk == null) { update = found; if (!vm.prefs.carLinked) chromeUpdate(url); return@launch }
            // without the car's connection: Android's own installer, inside OpenDrive (no Chrome)
            if (!vm.prefs.carLinked) { update = found; androidInstall(apk, url); return@launch }
            update = Updater.State.Installing
            // remembered first: installing closes OpenDrive, and the new version opens by itself (BootReceiver)
            vm.prefs.updating = true
            toast("Installing. OpenDrive closes and opens again by itself in a few seconds")
            val r = withContext(Dispatchers.IO) {
                io.github.opendrive.byd.car.CarShell.run(this@MainActivity, Updater.installCommands(this@MainActivity, apk), allowMs = 30_000,
                    onAsk = { runOnUiThread { longToast("The car asks \"Allow USB debugging?\": tick Always allow, then tap Allow") } })
            }
            // still running: the new version was not installed
            android.util.Log.i("OpenDriveCar", "update: $r")
            if (r is io.github.opendrive.byd.car.CarShell.Outcome.Done && "Success" in r.output) return@launch // closing any moment now
            vm.prefs.updating = false
            update = found
            when {
                r is io.github.opendrive.byd.car.CarShell.Outcome.Done -> {
                    val why = r.output.lines().lastOrNull { it.isNotBlank() && !it.startsWith("$") }
                    longToast("The update did not install${why?.let { ": $it" } ?: ""}. Trying Chrome instead")
                    chromeUpdate(url)
                }
                else -> chromeUpdate(url)
            }
        }
    }

    /**
     * Installs the downloaded update with Android's own installer: Android shows its "Install" screen.
     * The first time Android asks to allow OpenDrive to install apps ("Install unknown apps").
     */
    private fun androidInstall(apk: java.io.File, url: String) {
        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            // Android's own permission page for it, straight away
            val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = realPage(page) && runCatching { startActivity(page) }.isSuccess
            if (ok) longToast("Turn on \"Allow from this source\", press Back, then tap Update again")
            else { toast("The car blocks that page: using Chrome"); chromeUpdate(url) }
            return
        }
        // Android's installer screen, given the file the way Chrome or a file manager gives it. The car's
        // own installer refuses updates sent from inside an app ("not applicable"), but accepts this path.
        val uri = runCatching { androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", apk) }
            .onFailure { android.util.Log.w("OpenDriveCar", "update file", it) }.getOrNull()
        if (uri == null) { chromeUpdate(url); return }
        @Suppress("DEPRECATION")
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        installUrl = url
        vm.prefs.updating = true
        if (runCatching { installResult.launch(i) }.onFailure { android.util.Log.w("OpenDriveCar", "installer", it) }.isFailure) {
            vm.prefs.updating = false; chromeUpdate(url); return
        }
        toast("Android shows Install: tap Install. OpenDrive opens again after")
    }

    private var installUrl: String? = null

    /** The installer's answer: installed (OpenDrive restarts), cancelled, or failed (then Chrome). */
    private val installResult = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION")
        val code = r.data?.getIntExtra("android.intent.extra.INSTALL_RESULT", 0) ?: 0
        android.util.Log.i("OpenDriveCar", "installer result ${r.resultCode} code $code")
        if (r.resultCode == RESULT_OK) return@registerForActivityResult
        vm.prefs.updating = false
        // cancelled by the driver: nothing more; failed: the Chrome way still works
        if (r.resultCode == RESULT_FIRST_USER) {
            longToast("Android did not install it (code $code). Downloading it in Chrome instead")
            installUrl?.let { chromeUpdate(it) }
        }
    }

    private fun chromeUpdate(url: String) {
        if (Updater.openDownload(this, url)) {
            update = Updater.State.Opened
            toast("Downloading the newest OpenDrive in Chrome. When it finishes, tap it to install")
        } else toast("Open Chrome and go to ${Updater.PAGE}")
    }

    /**
     * Back to a fresh install. Android's own "clear data" for this app: every setting, shortcut and
     * trip goes, the permissions OpenDrive was given are taken back, and Android closes OpenDrive.
     * With OpenDrive Home as the home app, the car then opens OpenDrive again, at its first screen.
     */
    override fun resetAll() {
        toast("Resetting OpenDrive…")
        runCatching { stopService(Intent(this, io.github.opendrive.byd.service.HubService::class.java)) }
        val am = getSystemService(android.app.ActivityManager::class.java)
        if (am?.clearApplicationUserData() == true) return
        // if Android refuses, at least wipe OpenDrive's own settings and start again
        listOf("opendrive_byd", "opendrive_trips").forEach { getSharedPreferences(it, MODE_PRIVATE).edit().clear().commit() }
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        Runtime.getRuntime().exit(0)
    }

    // ---- the home board

    private fun saveBoard(l: List<io.github.opendrive.byd.ui.BoardItem>) {
        board = l
        vm.prefs.board = io.github.opendrive.byd.ui.BoardItem.save(l)
    }

    override fun boardEdit(on: Boolean) { editing = on }

    /** The home page on screen: new pieces go there. */
    private var homePage = 0
    override fun homePage(p: Int) { homePage = p }
    private var jumpPage by mutableStateOf(0)
    private var jumpNonce by mutableStateOf(0)

    /** A piece to the page before or after: where it fits there (smaller if it must), then that page shows. */
    override fun boardMovePage(id: Int, dir: Int) {
        val item = board.firstOrNull { it.id == id } ?: return
        val to = item.page + dir
        if (to < 0) return
        val rest = board.filterNot { it.id == id }
        var w = item.w; var h = item.h
        var spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, to)
        while (spot == null && (w > 1 || h > 1)) {
            if (w >= h && w > 1) w-- else h--
            spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, to)
        }
        if (spot == null) { toast("That page is full: make room there first"); return }
        // pages left empty behind it close up, so no blank page stays in the middle
        var moved = rest + item.copy(x = spot.first, y = spot.second, w = w, h = h, page = to)
        val used = moved.map { it.page }.distinct().sorted()
        moved = moved.map { it.copy(page = used.indexOf(it.page)) }
        saveBoard(moved)
        jumpPage = used.indexOf(to); jumpNonce++
    }

    /** Every app gets an icon on the app pages once; one taken off stays off, a new install is added. */
    private fun placeNewApps(apps: List<AppEntry>) {
        if (apps.isEmpty()) return
        val known = vm.prefs.knownApps
        val fresh = apps.map { it.key }.filter { it !in known }
        if (fresh.isEmpty()) return
        saveBoard(io.github.opendrive.byd.ui.BoardItem.addApps(board, fresh))
        vm.prefs.knownApps = known + fresh
    }

    override fun boardUpdate(item: io.github.opendrive.byd.ui.BoardItem) {
        saveBoard(board.map { if (it.id == item.id) item else it })
    }

    override fun boardRemove(id: Int) {
        board.firstOrNull { it.id == id }?.kind?.takeIf { it.startsWith("widget:") }?.removePrefix("widget:")?.toIntOrNull()?.let {
            runCatching { io.github.opendrive.byd.ui.Widgets.host(this).deleteAppWidgetId(it) }
        }
        saveBoard(board.filterNot { it.id == id })
    }

    override fun boardAdd() { picking = Picking.BoardAdd }

    override fun maps(search: String?) {
        val nav = io.github.opendrive.byd.phone.NavHub.now.value
        // back to the route being driven
        if (search == null && nav?.open != null && runCatching { nav.open.send() }.isSuccess) return
        if (!search.isNullOrBlank()) io.github.opendrive.byd.routine.Routines.record("nav", search)
        val pkg = "com.google.android.apps.maps"
        val uri = android.net.Uri.parse(if (search == null) "geo:0,0" else "geo:0,0?q=" + android.net.Uri.encode(search))
        val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val withMaps = Intent(i).setPackage(pkg)
        if (runCatching { startActivity(withMaps) }.isSuccess) return
        if (runCatching { startActivity(i) }.isSuccess) return
        toast("Google Maps is not installed")
    }

    override fun boardReset() {
        board.forEach { b -> b.kind.takeIf { it.startsWith("widget:") }?.removePrefix("widget:")?.toIntOrNull()?.let {
            runCatching { io.github.opendrive.byd.ui.Widgets.host(this).deleteAppWidgetId(it) }
        } }
        saveBoard(io.github.opendrive.byd.ui.BoardItem.defaults(tileKeys))
    }

    /** Puts a new piece in the first free spot (or the top-left corner, to be moved) and starts arranging. */
    /** Puts a new piece on the home where it fits; false (and nothing added) when the home is full. */
    private fun boardPlace(kind: String, size: Pair<Int, Int>): Boolean {
        // its own size if there is room, else smaller (down to 2 x 2), so it never covers another card
        var (w, h) = size
        var spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(board, w, h, homePage)
        while (spot == null && (w > 2 || h > 2)) {
            if (w >= h && w > 2) w-- else h--
            spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(board, w, h, homePage)
        }
        var keep = board
        if (spot == null) {
            // full: empty "Add" tiles make room for it
            val empties = board.filter { it.page == homePage && it.id in io.github.opendrive.byd.ui.BoardItem.empty }
            if (empties.isNotEmpty()) {
                val rest = board - empties.toSet()
                w = size.first; h = size.second
                spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, homePage)
                while (spot == null && (w > 2 || h > 2)) {
                    if (w >= h && w > 2) w-- else h--
                    spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, homePage)
                }
                if (spot != null) {
                    val t = io.github.opendrive.byd.ui.BoardItem(0, "", spot.first, spot.second, w, h, homePage)
                    keep = board.filterNot { it in empties && it.overlaps(t) }
                }
            }
        }
        if (spot == null) {
            // the big map gives up half its width for the new piece
            val m = board.firstOrNull { it.page == homePage && it.kind == "map" && it.w > 4 }
            if (m != null) {
                val smaller = m.copy(w = 4)
                val rest = board.map { if (it.id == m.id) smaller else it }
                w = size.first.coerceAtMost(m.w - 4); h = size.second
                spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, homePage)
                while (spot == null && (w > 2 || h > 2)) {
                    if (w >= h && w > 2) w-- else h--
                    spot = io.github.opendrive.byd.ui.BoardItem.freeSpot(rest, w, h, homePage)
                }
                if (spot != null) keep = rest
            }
        }
        if (spot == null) {
            toast("The home is full: remove a card or make one smaller, then add again")
            return false
        }
        val (x, y) = spot
        val id = (board.maxOfOrNull { it.id } ?: 0) + 1
        saveBoard(keep + io.github.opendrive.byd.ui.BoardItem(id, kind, x, y, w, h, homePage))
        editing = true
        return true
    }

    /**
     * Adding another app's widget: Android asks once whether OpenDrive may place widgets, then the
     * widget's own setup screen opens if it has one.
     */
    private fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        val host = io.github.opendrive.byd.ui.Widgets.host(this)
        val id = host.allocateAppWidgetId()
        pendingWidget = id to info
        val allowed = runCatching {
            io.github.opendrive.byd.ui.Widgets.manager(this).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        }.getOrDefault(false)
        if (allowed) { configureWidget(id, info); return }
        // the car blocks Android's "allow widgets?" screen: OpenDrive gives itself the permission through the car
        toast("Getting the widget permission from the car…")
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) {
                io.github.opendrive.byd.car.CarShell.run(
                    this@MainActivity, io.github.opendrive.byd.car.CarShell.extras(packageName),
                    onAsk = { runOnUiThread { longToast("The car now asks \"Allow USB debugging?\": tick Always allow, then tap Allow") } },
                )
            }
            android.util.Log.i("OpenDriveCar", "widgets: $r")
            val ok = runCatching {
                io.github.opendrive.byd.ui.Widgets.manager(this@MainActivity).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
            }.getOrDefault(false)
            if (ok) { configureWidget(id, info); return@launch }
            askBind(id, info)
        }
    }

    private fun askBind(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        val host = io.github.opendrive.byd.ui.Widgets.host(this)
        val ask = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        if (!realPage(ask)) {
            host.deleteAppWidgetId(id); pendingWidget = null; pendingMap = false
            noWidgetAsk(); return
        }
        if (runCatching { @Suppress("DEPRECATION") startActivityForResult(ask, REQ_BIND) }.isFailure) {
            host.deleteAppWidgetId(id); pendingWidget = null
            longToast("The car did not allow the widget. Open Launcher settings, Home button, tap Choose and tap Allow when the car asks, then add it again")
        }
    }

    /** This car has no question for widgets: say so, and where they can be allowed. */
    private fun noWidgetAsk() {
        android.app.AlertDialog.Builder(this).setTitle("Widgets")
            .setMessage("This car has no Android question for allowing widgets from other apps, so OpenDrive cannot ask for them here.\n\n" +
                "The car's own connection allows them once: tap Car connection steps. OpenDrive's own cards (drive, map, music, climate…) work without it.")
            .setPositiveButton("Car connection steps") { _, _ -> fix("carconn") }
            .setNegativeButton("OK", null).show()
    }

    private fun configureWidget(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        if (info.configure != null) {
            val ok = runCatching {
                io.github.opendrive.byd.ui.Widgets.host(this).startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIGURE, null)
            }.isSuccess
            if (ok) return
        }
        placeWidget(id, info)
    }

    private fun placeWidget(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        pendingWidget = null
        if (pendingMap) {
            pendingMap = false
            vm.prefs.mapWidget = id; mapWidget = id
            android.util.Log.i("OpenDriveMap", "google map widget ${info.provider.flattenToShortString()} as $id")
            return
        }
        android.util.Log.i("OpenDriveWidget", "placed ${info.provider.flattenToShortString()} as widget $id")
        if (!boardPlace("widget:$id", io.github.opendrive.byd.ui.Widgets.cells(this, info)))
            runCatching { io.github.opendrive.byd.ui.Widgets.host(this).deleteAppWidgetId(id) }
    }

    @Deprecated("Widget permission and setup answers")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val (id, info) = pendingWidget ?: return
        when (requestCode) {
            REQ_BIND -> if (resultCode == RESULT_OK) configureWidget(id, info) else dropWidget(id, "Widget not added")
            REQ_CONFIGURE -> if (resultCode == RESULT_OK) placeWidget(id, info) else dropWidget(id, "Widget not added")
        }
    }

    /** Google Maps' live map widget ("Traffic nearby"), if Google Maps on this car has it. */
    private fun googleMapInfo() = io.github.opendrive.byd.ui.Widgets.providers(this).filter { it.provider.packageName == "com.google.android.apps.maps" }
        .sortedByDescending { runCatching { it.loadLabel(packageManager) }.getOrNull().orEmpty().contains("traffic", true) }
        .firstOrNull { runCatching { it.loadLabel(packageManager) }.getOrNull().orEmpty().let { l -> l.contains("traffic", true) || l.contains("map", true) } }

    /**
     * Puts Google's map in the map card. Quietly when the car already allows widgets; with [ask],
     * Android's one-time "allow widgets" question when it does not.
     */
    private fun setupGoogleMap(ask: Boolean) {
        val mgr = io.github.opendrive.byd.ui.Widgets.manager(this)
        if (vm.prefs.mapWidget != 0 && runCatching { mgr.getAppWidgetInfo(vm.prefs.mapWidget) }.getOrNull() != null) { mapWidget = vm.prefs.mapWidget; return }
        if (vm.prefs.mapWidget != 0) { vm.prefs.mapWidget = 0; mapWidget = 0 }
        if (pendingWidget != null) return
        val info = googleMapInfo()
        android.util.Log.i("OpenDriveMap", "google map widget: ${info?.provider?.flattenToShortString() ?: "none on this car"}")
        if (info == null) { if (ask) longToast("Google Maps on this screen has no map widget: update Google Maps, then try again"); return }
        val host = io.github.opendrive.byd.ui.Widgets.host(this)
        val id = host.allocateAppWidgetId()
        val ok = runCatching { mgr.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        when {
            ok -> { pendingMap = true; pendingWidget = id to info; configureWidget(id, info) }
            ask -> { pendingMap = true; pendingWidget = id to info; longToast("Tick Always, then tap Create"); askBind(id, info) }
            else -> runCatching { host.deleteAppWidgetId(id) }
        }
    }

    private fun dropWidget(id: Int, why: String) {
        pendingMap = false
        runCatching { io.github.opendrive.byd.ui.Widgets.host(this).deleteAppWidgetId(id) }
        pendingWidget = null
        toast(why)
    }

    override fun onStart() {
        super.onStart()
        runCatching { io.github.opendrive.byd.ui.Widgets.host(this).startListening() }
    }

    override fun onStop() {
        super.onStop()
        // widgets keep listening while another app is open, so they are ready the moment Home is pressed
    }

    override fun onDestroy() {
        runCatching { io.github.opendrive.byd.ui.Widgets.host(this).stopListening() }
        super.onDestroy()
    }

    override fun finishSetup() {
        vm.prefs.setupDone = true
        showSetup = false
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
        private const val REQ_BIND = 7101
        private const val REQ_CONFIGURE = 7102
        /** The OpenDrive Home add-on: the car's Home button lands there and it opens OpenDrive. */
        const val HOME_ADDON = "io.github.opendrive.byd.home"
        const val PAGE_HOME = "home"
        const val PAGE_APPS = "apps"
        const val PAGE_LAUNCHER = "launcher"
        const val PAGE_CLIMATE = "climate"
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
