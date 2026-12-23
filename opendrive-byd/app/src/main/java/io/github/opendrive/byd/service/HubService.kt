package io.github.opendrive.byd.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import io.github.opendrive.byd.MainActivity
import io.github.opendrive.byd.Prefs
import io.github.opendrive.byd.R
import io.github.opendrive.byd.vehicle.Ctl
import io.github.opendrive.byd.vehicle.VehicleRepository
import io.github.opendrive.byd.vehicle.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Always-on companion to the launcher:
 *  - the floating Home button drawn over the car's apps (tap = OpenDrive),
 *  - bringing OpenDrive back when the screen wakes up (the car starting),
 *  - hiding the Home button in reverse, so nothing covers the car's own reverse camera,
 *  - the door alert when a door, the boot or the bonnet opens while the car is parked.
 */
class HubService : Service() {

    private var button: View? = null
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var vehicle: VehicleRepository? = null
    private var watch: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) { io.github.opendrive.byd.routine.Routines.screenOff(); return }
            homeFails = 0; homeNext = 0L
            keepHome()
            if (prefs.autostart && !reversing) MainActivity.open(c, MainActivity.PAGE_HOME)
            // the car started (the screen was off a while): note it, and run the routine for now
            io.github.opendrive.byd.routine.Routines.carStarted(c, boot = false, scope = scope)
        }
    }

    /**
     * DiLink puts its own home back when the car wakes. Once the car has allowed OpenDrive's system
     * connection, OpenDrive Home is quietly made the home app again (no question is asked twice).
     */
    private fun keepHome() {
        // the car not answering: asked less and less often, up to once an hour (a screen waking starts over)
        if (!prefs.carLinked || !prefs.replaceHome || android.os.SystemClock.elapsedRealtime() < homeNext) return
        homeNext = android.os.SystemClock.elapsedRealtime() + 10_000L
        scope.launch(Dispatchers.IO) {
            val home = packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo?.packageName
            if (home == packageName) return@launch
            val r = io.github.opendrive.byd.car.CarShell.run(this@HubService, io.github.opendrive.byd.car.CarShell.home(packageName), allowMs = 5000)
            homeFails = if (r is io.github.opendrive.byd.car.CarShell.Outcome.Done) 0 else homeFails + 1
            homeNext = android.os.SystemClock.elapsedRealtime() + (60_000L shl homeFails.coerceAtMost(6)).coerceAtMost(3_600_000L) - 5_000L
            android.util.Log.i("OpenDriveCar", "home was $home, set again: $r")
        }
    }
    @Volatile private var homeFails = 0
    @Volatile private var homeNext = 0L

    /**
     * The Home button. Android announces every Home press ("homekey"), whichever app is the default
     * home. OpenDrive answers by coming to the front, so the Home button always ends on OpenDrive,
     * even where the car will not let another app be the default home. Never while reversing.
     */
    private val homeKeyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.getStringExtra("reason") != "homekey" || !prefs.replaceHome || reversing) return
            // opening the car's own home (BYD Home in Apps) looks like a Home press for a moment: not a real one
            if (visitingStock && android.os.SystemClock.elapsedRealtime() - visitAt < 3_000) return
            visitingStock = false
            // a moment's delay lets the car's own home start first, then OpenDrive goes on top of it
            main.postDelayed({ MainActivity.open(c, MainActivity.PAGE_HOME) }, 120)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        wm = getSystemService(WindowManager::class.java)
        goForeground()
        ContextCompat.registerReceiver(
            this, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // the head unit just started with the car: a car start for the routines
        io.github.opendrive.byd.routine.Routines.init(this)
        if (android.os.SystemClock.elapsedRealtime() < 5 * 60_000L) {
            scope.launch { kotlinx.coroutines.delay(3_000); io.github.opendrive.byd.routine.Routines.carStarted(this@HubService, boot = true, scope = scope) }
        }
        @Suppress("DEPRECATION")
        ContextCompat.registerReceiver(
            this, homeKeyReceiver, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_EXPORTED,
        )
        refresh()
        scope.launch { while (true) { runCatching { guardHome() }; kotlinx.coroutines.delay(1_500) } }
        // and every minute, in case DiLink swaps its home back while the screen stays on
        scope.launch {
            var tick = 0
            while (true) {
                if (tick++ % 12 == 0) keepHome()
                // never leave the car's bars hidden over another app (say OpenDrive was closed suddenly)
                if (!appVisible && io.github.opendrive.byd.car.CarBars.hidden(this@HubService)) io.github.opendrive.byd.car.CarBars.set(this@HubService, false)
                kotlinx.coroutines.delay(5_000)
            }
        }
    }

    // ---- the car's own home coming back: when the car starts, DiLink brings up its stock home.
    // OpenDrive watches which app is in front (permission given by the car's connection) and,
    // whenever it is another home screen, puts OpenDrive in its place.

    private var lastFg: String? = null
    private var lastQuery = System.currentTimeMillis() - 15_000
    private var lastBounce = 0L

    private fun foreground(): String? {
        val usm = getSystemService(android.app.usage.UsageStatsManager::class.java) ?: return lastFg
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(lastQuery, now) }.getOrNull() ?: return lastFg
        val e = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == RESUMED) lastFg = e.packageName
        }
        lastQuery = now
        return lastFg
    }

    /** The other home apps; never Android's Settings, which counts as one but is opened on purpose. */
    private val otherHomes by lazy { HomeGuardService.findStockHomes(this) }

    private fun guardHome() {
        // the cheap checks first: Android is only asked which app is in front when it matters
        if (!prefs.replaceHome || appVisible || reversing || visitingStock) return
        if (foreground() !in otherHomes) return
        val fg = lastFg
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastBounce < 4_000) return
        lastBounce = now
        android.util.Log.i("OpenDriveCar", "the car's own home ($fg) came up: OpenDrive takes its place")
        keepHome()
        main.post { MainActivity.open(this, MainActivity.PAGE_HOME) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == WindowReminder.ACTION_CLOSE) closeAll()
        refresh()
        return START_STICKY
    }

    /** Applies the current settings. */
    fun refresh() {
        val wantButton = prefs.floatingButton && Settings.canDrawOverlays(this)
        if (wantButton && button == null) runCatching { addButton() }
        if (!wantButton && button != null) removeButton()
        updateButton()
        watchCar()
    }

    private fun updateButton() {
        button?.visibility = if (appVisible || reversing) View.GONE else View.VISIBLE
    }

    /** Follows the gear and the doors of the real car (never the demo data). */
    private fun watchCar() {
        if (watch != null) return
        val repo = vehicle ?: VehicleRepository.shared(this).also { vehicle = it }
        repo.start()
        watch = scope.launch {
            var lastOpen = emptySet<Ctl>()
            var lastGear: String? = null
            repo.state.collect { st ->
                if (st.source != VehicleState.Source.BYD) return@collect
                val r = st.gear == "R"
                if (r != reversing) { reversing = r; main.post { updateButton() } }
                if (r) cameraByUs = false // reversing: the camera is the car's own now, never closed by OpenDrive
                val open = Ctl.openings.filter { (st[it] ?: 0) > 0 }.toSet()
                doors(open, lastOpen, parked = st.parked && !r)
                lastOpen = open
                // just parked (from a driving gear into P) with a window or the sunroof open
                if (st.gear == "P" && lastGear != null && lastGear != "P" && prefs.windowReminder) {
                    val names = linkedMapOf(Ctl.WINDOW_FL to "front left window", Ctl.WINDOW_FR to "front right window",
                        Ctl.WINDOW_RL to "rear left window", Ctl.WINDOW_RR to "rear right window", Ctl.SUNROOF to "sunroof")
                    val left = names.filterKeys { (st[it] ?: 0) > 0 }.values.toList()
                    if (left.isNotEmpty()) {
                        val wins = left.count { it.endsWith("window") }
                        val what = (if (wins == 4) listOf("windows") + left.filterNot { it.endsWith("window") } else left)
                            .let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " and " + it.last() else it[0] }
                        val canClose = st.windowControl || Ctl.SUNROOF in st.writable
                        WindowReminder.show(this@HubService, what, canClose) { closeAll() }
                    }
                }
                if (st.gear != null && st.gear != "P" && lastGear == "P") WindowReminder.hide(this@HubService)
                if (st.gear != null) lastGear = st.gear
            }
        }
    }

    private fun closeAll() {
        val repo = vehicle ?: VehicleRepository.shared(this).also { vehicle = it }
        val st = repo.state.value
        if (st.windowControl) repo.window(null, io.github.opendrive.byd.vehicle.WindowCmd.CLOSE)
        if (Ctl.SUNROOF in st.writable && (st[Ctl.SUNROOF] ?: 0) > 0) repo.set(Ctl.SUNROOF, 0)
        WindowReminder.hide(this)
    }

    // ---- a door opens while parked: the car's own 360 camera view (it draws the open doors),
    // closed again a few seconds after everything is shut. Never while driving or reversing.

    @Volatile private var cameraByUs = false
    private var closeJob: Job? = null
    private var cameraCache: Pair<Long, Intent?>? = null

    /** What opens the car's 360 camera: the driver's choice or the car's camera app; cached for a minute. */
    private fun cameraIntent(): Intent? {
        val now = android.os.SystemClock.elapsedRealtime()
        cameraCache?.let { (at, i) -> if (now - at < 60_000) return i?.let { Intent(it) } }
        val i = runCatching { io.github.opendrive.byd.byd.Byd.intentFor(this, io.github.opendrive.byd.byd.BydTarget.CAMERA, prefs) }.getOrNull()
        cameraCache = now to i
        return i?.let { Intent(it) }
    }

    private val avcInstalled by lazy { runCatching { packageManager.getPackageInfo(AVC, 0) }.isSuccess }

    private fun doors(open: Set<Ctl>, before: Set<Ctl>, parked: Boolean) {
        val mode = prefs.doorMode
        if ((open - before).isNotEmpty() && parked && mode != 0) {
            val camera = mode == 2 && (cameraIntent() != null || avcInstalled)
            // no camera on this car (or the picture chosen): OpenDrive's own door picture
            if (camera) openCamera() else doorPicture()
        }
        if (open.isNotEmpty()) closeJob?.cancel()
        else if (before.isNotEmpty() && cameraByUs) closeCameraSoon()
    }

    private fun doorPicture() {
        if (!appVisible && Settings.canDrawOverlays(this)) main.post { MainActivity.open(this, MainActivity.PAGE_DOORS) }
    }

    private fun openCamera() {
        closeJob?.cancel()
        if (cameraByUs) return // already up
        cameraByUs = true
        val i = cameraIntent()
        // Android 10 silently ignores an app opened from the background without the "over other apps" permission
        val allowed = appVisible || android.os.Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)
        val started = i != null && allowed && runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
        android.util.Log.i("OpenDriveCar", "door opened: camera ${i?.component?.flattenToShortString()} started=$started")
        // the car's camera app refuses other apps: the car's own connection opens it as the system would
        if (started) return
        if (!prefs.carLinked) { cameraByUs = false; doorPicture(); return }
        scope.launch(Dispatchers.IO) {
            val pkg = i?.component?.packageName ?: i?.`package` ?: AVC
            val r = io.github.opendrive.byd.car.CarShell.run(this@HubService,
                listOf("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $pkg 2>&1"), allowMs = 5_000)
            android.util.Log.i("OpenDriveCar", "door opened: camera through the car: $r")
            // the car would not either: OpenDrive's picture, and nothing to close later
            if (r !is io.github.opendrive.byd.car.CarShell.Outcome.Done || r.output.contains("Error")) { cameraByUs = false; doorPicture() }
        }
    }

    /** All shut: after a few seconds (a door opened again cancels it), back to OpenDrive's home. */
    private fun closeCameraSoon() {
        closeJob?.cancel()
        closeJob = scope.launch {
            kotlinx.coroutines.delay(CAMERA_CLOSE_MS)
            if (!cameraByUs || reversing) return@launch
            cameraByUs = false
            android.util.Log.i("OpenDriveCar", "doors shut: camera closed, back to OpenDrive")
            main.post { MainActivity.open(this@HubService, MainActivity.PAGE_HOME) }
        }
    }

    /** "Try it" in Launcher settings: a door opens for 5 seconds, then closes. */
    private fun simulateDoor() {
        scope.launch {
            cameraCache = null
            doors(setOf(Ctl.DOOR_FL), emptySet(), parked = true)
            kotlinx.coroutines.delay(5_000)
            doors(emptySet(), setOf(Ctl.DOOR_FL), parked = true)
        }
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.hub_channel), NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(getString(R.string.hub_running))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(1, n)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addButton() {
        val dp = resources.displayMetrics.density
        val size = (68 * dp).toInt()
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            colors = intArrayOf(Color.argb(240, 30, 35, 43), Color.argb(240, 14, 17, 22))
            setStroke((1.5f * dp).toInt(), Color.argb(120, 255, 255, 255))
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_home)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val p = (18 * dp).toInt(); setPadding(p, p, p, p)
            contentDescription = getString(R.string.home_button)
        }
        val root = FrameLayout(this).apply {
            background = bg
            elevation = 14 * dp
            addView(icon, FrameLayout.LayoutParams(size, size))
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.floatX; y = prefs.floatY
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        root.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                    root.animate().scaleX(.9f).scaleY(.9f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) { lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt(); runCatching { wm.updateViewLayout(root, lp) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    root.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    if (moved) { prefs.floatX = lp.x; prefs.floatY = lp.y }
                    else if (e.actionMasked == MotionEvent.ACTION_UP) MainActivity.open(this, MainActivity.PAGE_HOME)
                }
            }
            true
        }
        wm.addView(root, lp)
        button = root
    }

    private fun removeButton() {
        button?.let { runCatching { wm.removeView(it) } }
        button = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        runCatching { unregisterReceiver(homeKeyReceiver) }
        removeButton()
        if (watch != null) vehicle?.stop()
        reversing = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "opendrive_hub"
        @Volatile private var instance: HubService? = null
        @Volatile private var appVisible = false
        @Volatile var reversing = false
            private set
        /** The driver opened the car's own home from OpenDrive: leave it up until OpenDrive is back. */
        @Volatile var visitingStock = false
            private set
        /** An app came to the front (named MOVE_TO_FOREGROUND before Android 10, the same number). */
        private const val RESUMED = 1
        private const val AVC = "com.byd.avc"
        private const val CAMERA_CLOSE_MS = 4_000L

        @Volatile private var visitAt = 0L
        fun visitStock() { visitAt = android.os.SystemClock.elapsedRealtime(); visitingStock = true }

        fun testDoorCamera(context: Context) {
            sync(context)
            instance?.simulateDoor()
        }

        fun sync(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, HubService::class.java))
            }
        }

        /** True while OpenDrive itself is on screen. */
        val appShown: Boolean get() = appVisible

        /** The floating button hides while OpenDrive itself is on screen. */
        fun setAppVisible(visible: Boolean) {
            appVisible = visible
            if (visible) visitingStock = false
            instance?.let { s -> s.main.post { s.updateButton() } }
        }
    }
}
