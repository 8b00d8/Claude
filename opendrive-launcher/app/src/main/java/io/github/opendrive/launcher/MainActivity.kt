package io.github.opendrive.launcher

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
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.opendrive.launcher.apps.AppEntry
import io.github.opendrive.launcher.phone.IPhoneLink
import io.github.opendrive.launcher.phone.NoticeHub
import io.github.opendrive.launcher.service.HomeGuardService
import io.github.opendrive.launcher.service.HubService
import io.github.opendrive.launcher.ui.*
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleRepository

class MainActivity : ComponentActivity(), Actions {

    private val vm: LauncherViewModel by viewModels()
    private var page by mutableStateOf(Page.DASH)
    private var setup by mutableStateOf(Setup())

    private val askBluetooth = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) { vm.prefs.iphoneLink = true; HubService.sync(this) }
        else toast(R.string.link_permission)
        refreshSetup()
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        C.skin = Skins.byId(vm.prefs.themeId)
        handle(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val light = C.skin.light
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
                val pinned by vm.apps.pinned.collectAsStateWithLifecycle()
                val notices by NoticeHub.all.collectAsStateWithLifecycle()
                val banner by NoticeHub.banner.collectAsStateWithLifecycle()
                val link by IPhoneLink.status.collectAsStateWithLifecycle()
                val linkName by IPhoneLink.phoneName.collectAsStateWithLifecycle()
                val carPhone by vm.carPhone.collectAsStateWithLifecycle()
                val dock = remember(apps, pinned) {
                    val byKey = apps.associateBy { it.key }
                    pinned.mapNotNull { byKey[it] }
                }
                val ui = Ui(
                    car = car, media = media, apps = apps, dock = dock, pinnedKeys = pinned,
                    notices = notices, link = link, linkName = linkName, carPhone = carPhone,
                    setup = setup.copy(iphone = link == IPhoneLink.Status.CONNECTED),
                )
                BackHandler(enabled = page != Page.DASH) {
                    page = when (page) {
                        Page.THEMES, Page.DIAG -> Page.SETTINGS
                        else -> Page.DASH
                    }
                }
                Root(page, ui, banner, this, vm.prefs)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Home key and the floating button land here; the extra says which page to show. */
    private fun handle(i: Intent?) {
        when (i?.getStringExtra(EXTRA_PAGE)) {
            PAGE_MENU -> page = Page.MENU
            PAGE_DASH -> page = Page.DASH
            else -> if (i?.hasCategory(Intent.CATEGORY_HOME) == true) page = Page.DASH
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
        vm.reloadApps()
        HubService.sync(this)
        HubService.setAppVisible(true)
        refreshSetup()
    }

    override fun onPause() {
        HubService.setAppVisible(false)
        vm.onPause()
        super.onPause()
    }

    private fun refreshSetup() {
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        setup = Setup(
            overlay = Settings.canDrawOverlays(this),
            guard = HomeGuardService.isEnabled(this),
            notifications = vm.media.hasAccess(),
            defaultHome = home?.activityInfo?.packageName == packageName,
        )
    }

    // ---------------------------------------------------------------- Actions

    override fun go(page: Page) { this.page = page }

    override fun launch(app: AppEntry) = vm.apps.launch(app)

    override fun togglePin(app: AppEntry) {
        val pinned = vm.apps.togglePin(app.key)
        Toast.makeText(this, "${app.label}: " + getString(if (pinned) R.string.pinned else R.string.unpinned), Toast.LENGTH_SHORT).show()
    }

    override fun playPause() = vm.media.playPause()
    override fun next() = vm.media.next()
    override fun previous() = vm.media.previous()
    override fun openPlayer() {
        vm.media.state.value.appPackage?.let { pkg ->
            packageManager.getLaunchIntentForPackage(pkg)?.let { safeStart(it) }
        }
    }

    override fun climatePower() = vm.vehicle.toggleClimate()
    override fun temp(driver: Boolean, delta: Float) = vm.vehicle.changeTemp(driver, delta)
    override fun fan(delta: Int) = vm.vehicle.changeFan(delta)
    override fun compressor() = vm.vehicle.toggleCompressor()
    override fun recirc() = vm.vehicle.toggleRecirculation()

    override fun set(ctl: Ctl, value: Int) {
        when (vm.vehicle.set(ctl, value)) {
            null -> {}
            VehicleRepository.Refusal.MOVING -> toast(R.string.not_while_driving)
            VehicleRepository.Refusal.UNSUPPORTED -> toast(R.string.not_on_this_car)
            VehicleRepository.Refusal.FAILED -> toast(R.string.car_refused)
        }
    }

    override fun setSkin(skin: Skin) {
        C.skin = skin
        vm.prefs.themeId = skin.id
    }

    /** Opens the car's own Bluetooth phone app (calls, contacts, messages). */
    override fun openPhoneApp() {
        val apps = vm.apps.apps.value
        val hit = apps.firstOrNull { a ->
            val p = a.packageName.lowercase(); val l = a.label.lowercase()
            ("bt" in p && "phone" in p) || "bluetoothphone" in p || "dialer" in p || l == "phone" ||
                l.contains("bluetooth phone") || l.contains("โทรศัพท์") || l.contains("电话")
        }
        if (hit != null) vm.apps.launch(hit)
        else if (!safeStart(Intent(Intent.ACTION_DIAL))) toast(R.string.no_phone_app)
    }

    override fun fix(step: String) {
        when (step) {
            "overlay" -> safeStart(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            "guard" -> { toast(R.string.guard_hint); safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            "notifications" -> if (!safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) safeStart(Intent(Settings.ACTION_SETTINGS))
            "home" -> if (!safeStart(Intent(Settings.ACTION_HOME_SETTINGS))) safeStart(Intent(Settings.ACTION_SETTINGS))
        }
    }

    override fun toggle(setting: String, on: Boolean) {
        when (setting) {
            "floating" -> {
                vm.prefs.floatingButton = on
                if (on && !Settings.canDrawOverlays(this)) fix("overlay")
            }
            "replace" -> {
                vm.prefs.replaceHome = on
                if (on && !HomeGuardService.isEnabled(this)) fix("guard")
            }
            "autostart" -> vm.prefs.autostart = on
            "iphone" -> {
                if (on && !IPhoneLink.hasPermissions(this)) { askBluetooth.launch(IPhoneLink.permissions()); return }
                vm.prefs.iphoneLink = on
            }
        }
        HubService.sync(this)
    }

    override fun setDataMode(mode: Prefs.DataMode) = vm.setDataMode(mode)

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private fun safeStart(i: Intent): Boolean = try {
        startActivity(i); true
    } catch (t: Throwable) {
        false
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_MENU = "menu"
        const val PAGE_DASH = "dash"

        /** Brings OpenDrive to the front on the given page (from the home button, boot, wake-up). */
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
