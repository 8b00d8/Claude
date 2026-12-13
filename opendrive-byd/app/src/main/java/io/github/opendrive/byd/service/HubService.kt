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
            keepHome()
            if (prefs.autostart && !reversing) MainActivity.open(c, MainActivity.PAGE_HOME)
        }
    }

    /**
     * DiLink puts its own home back when the car wakes. Once the car has allowed OpenDrive's system
     * connection, OpenDrive Home is quietly made the home app again (no question is asked twice).
     */
    private fun keepHome() {
        if (!prefs.carLinked) return
        scope.launch(Dispatchers.IO) {
            val home = packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo?.packageName
            if (home == io.github.opendrive.byd.car.CarShell.HOME_ADDON) return@launch
            val r = io.github.opendrive.byd.car.CarShell.run(this@HubService, io.github.opendrive.byd.car.CarShell.HOME, allowMs = 5000)
            android.util.Log.i("OpenDriveCar", "home was $home, set again: $r")
        }
    }

    /**
     * The Home button. Android announces every Home press ("homekey"), whichever app is the default
     * home. OpenDrive answers by coming to the front, so the Home button always ends on OpenDrive,
     * even where the car will not let another app be the default home. Never while reversing.
     */
    private val homeKeyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.getStringExtra("reason") != "homekey" || !prefs.replaceHome || reversing) return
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
            this, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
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
            if (e.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) lastFg = e.packageName
        }
        lastQuery = now
        return lastFg
    }

    private val otherHomes by lazy {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.toSet() - setOf(packageName, io.github.opendrive.byd.car.CarShell.HOME_ADDON)
    }

    private fun guardHome() {
        val fg = foreground() ?: return
        if (!prefs.replaceHome || appVisible || reversing || fg !in otherHomes) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastBounce < 4_000) return
        lastBounce = now
        android.util.Log.i("OpenDriveCar", "the car's own home ($fg) came up: OpenDrive takes its place")
        keepHome()
        main.post { MainActivity.open(this, MainActivity.PAGE_HOME) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
        val repo = vehicle ?: VehicleRepository(this, prefs).also { vehicle = it }
        repo.start(scope)
        watch = scope.launch {
            var lastOpen = emptySet<Ctl>()
            repo.state.collect { st ->
                if (st.source != VehicleState.Source.BYD) return@collect
                val r = st.gear == "R"
                if (r != reversing) { reversing = r; main.post { updateButton() } }
                val open = Ctl.openings.filter { (st[it] ?: 0) > 0 }.toSet()
                if (prefs.doorAlert && !r && st.parked && !appVisible && (open - lastOpen).isNotEmpty() &&
                    Settings.canDrawOverlays(this@HubService)
                ) main.post { MainActivity.open(this@HubService, MainActivity.PAGE_DOORS) }
                lastOpen = open
            }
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
        vehicle?.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "opendrive_hub"
        @Volatile private var instance: HubService? = null
        @Volatile private var appVisible = false
        @Volatile var reversing = false
            private set

        fun sync(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, HubService::class.java))
            }
        }

        /** The floating button hides while OpenDrive itself is on screen. */
        fun setAppVisible(visible: Boolean) {
            appVisible = visible
            instance?.let { s -> s.main.post { s.updateButton() } }
        }
    }
}
