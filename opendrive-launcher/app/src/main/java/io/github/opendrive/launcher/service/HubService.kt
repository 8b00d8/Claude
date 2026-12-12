package io.github.opendrive.launcher.service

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
import android.content.pm.ServiceInfo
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
import io.github.opendrive.launcher.MainActivity
import io.github.opendrive.launcher.Prefs
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.phone.IPhoneLink
import io.github.opendrive.launcher.vehicle.VehicleRepository
import io.github.opendrive.launcher.vehicle.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Always-on companion to the launcher:
 *  - the floating Home button drawn over every other app (tap = OpenDrive main menu),
 *  - the iPhone Bluetooth link, so messages arrive even while another app is open,
 *  - bringing OpenDrive back, with its welcome screen, when the screen wakes up (the car starting),
 *  - bringing OpenDrive to the front with the rear camera when the car is put in R.
 */
class HubService : Service() {

    private var button: View? = null
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var vehicle: VehicleRepository? = null
    private var reverseWatch: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (prefs.autostart) MainActivity.open(c, MainActivity.PAGE_DASH, welcome = true)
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
        refresh()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        refresh()
        return START_STICKY
    }

    /** Applies the current settings: shows/hides the button, starts/stops the iPhone link. */
    fun refresh() {
        val wantButton = prefs.floatingButton && Settings.canDrawOverlays(this)
        if (wantButton && button == null) runCatching { addButton() }
        if (!wantButton && button != null) removeButton()
        button?.visibility = if (appVisible) View.GONE else View.VISIBLE
        if (prefs.iphoneLink) IPhoneLink.start(this) else IPhoneLink.stop()
        // opening an activity from the background needs "display over other apps"
        watchReverse(prefs.reverseCamera && Settings.canDrawOverlays(this))
    }

    /** Watches the gear; when the car goes into R while another app is in front, OpenDrive comes up. */
    private fun watchReverse(on: Boolean) {
        if (!on) {
            reverseWatch?.cancel(); reverseWatch = null
            vehicle?.stop()
            return
        }
        if (reverseWatch != null) return
        val repo = vehicle ?: VehicleRepository(this, prefs).also { vehicle = it }
        repo.start(scope)
        reverseWatch = scope.launch {
            var last: String? = null
            repo.state.collect { st ->
                val g = st.gear
                if (g == "R" && last != "R" && !appVisible && st.source == VehicleState.Source.BYD) {
                    main.post { MainActivity.open(this@HubService, MainActivity.PAGE_REVERSE) }
                }
                last = g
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
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addButton() {
        val dp = resources.displayMetrics.density
        val size = (68 * dp).toInt()
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            colors = intArrayOf(Color.argb(235, 44, 44, 52), Color.argb(235, 16, 16, 22))
            setStroke((1.5f * dp).toInt(), Color.argb(150, 255, 255, 255))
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
                    else if (e.actionMasked == MotionEvent.ACTION_UP) MainActivity.open(this, MainActivity.PAGE_MENU)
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
        removeButton()
        IPhoneLink.stop()
        vehicle?.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "opendrive_hub"
        @Volatile private var instance: HubService? = null
        @Volatile private var appVisible = false

        fun sync(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, HubService::class.java))
            }
        }

        /** The floating button hides while OpenDrive itself is on screen. */
        fun setAppVisible(visible: Boolean) {
            appVisible = visible
            instance?.let { s -> s.main.post { s.button?.visibility = if (visible) View.GONE else View.VISIBLE } }
        }
    }
}
