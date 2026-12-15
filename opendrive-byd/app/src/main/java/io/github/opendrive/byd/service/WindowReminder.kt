package io.github.opendrive.byd.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.opendrive.byd.R

/**
 * Parked with a window or the sunroof still open: a card on top of whatever is on the screen
 * (when OpenDrive may draw over other apps) and a notification, both with "Close all".
 */
object WindowReminder {
    private const val CHANNEL = "opendrive_windows"
    private const val ID = 0x57494E
    const val ACTION_CLOSE = "io.github.opendrive.byd.CLOSE_WINDOWS"
    private val main = Handler(Looper.getMainLooper())
    private var card: android.view.View? = null

    /** [what] like "front left window and sunroof"; [canClose] when OpenDrive can close them itself. */
    fun show(c: Context, what: String, canClose: Boolean, close: () -> Unit) {
        val app = c.applicationContext
        val text = "The $what ${if (what.contains(" and ") || what.endsWith("s")) "are" else "is"} still open."
        notify(app, text, canClose)
        if (Settings.canDrawOverlays(app)) main.post { overlay(app, text, canClose, close) }
    }

    fun hide(c: Context) {
        runCatching { c.getSystemService(NotificationManager::class.java).cancel(ID) }
        main.post { card?.let { v -> runCatching { c.getSystemService(WindowManager::class.java).removeView(v) } }; card = null }
    }

    private fun notify(c: Context, text: String, canClose: Boolean) = runCatching {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Open window reminder", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When the car is parked with a window or the sunroof open"
            setSound(null, null)
        })
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_window)
            .setColor(Color.rgb(255, 181, 71))
            .setContentTitle("A window is open")
            .setContentText(text)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
        if (canClose) {
            val pi = PendingIntent.getService(c, 11, Intent(c, HubService::class.java).setAction(ACTION_CLOSE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null, "Close all", pi).build())
        }
        nm.notify(ID, b.build())
    }

    private fun overlay(c: Context, text: String, canClose: Boolean, close: () -> Unit) {
        val wm = c.getSystemService(WindowManager::class.java)
        card?.let { runCatching { wm.removeView(it) } }
        val dp = c.resources.displayMetrics.density
        val amber = Color.rgb(255, 181, 71)
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (14 * dp).toInt(); setPadding((22 * dp).toInt(), p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = 26 * dp
                setColor(Color.argb(250, 24, 27, 34))
                setStroke((1.5f * dp).toInt(), Color.argb(170, 255, 181, 71))
            }
            elevation = 18 * dp
        }
        val words = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        words.addView(TextView(c).apply { this.text = "WINDOW OPEN"; setTextColor(amber); textSize = 13f; letterSpacing = .12f; typeface = Typeface.DEFAULT_BOLD })
        words.addView(TextView(c).apply { this.text = text; setTextColor(Color.WHITE); textSize = 19f; maxLines = 2 })
        box.addView(words, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { width = (420 * dp).toInt() })
        fun button(label: String, filled: Boolean, onClick: () -> Unit) = TextView(c).apply {
            this.text = label; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(if (filled) Color.rgb(20, 16, 8) else Color.WHITE)
            val h = (20 * dp).toInt(); val v = (12 * dp).toInt(); setPadding(h, v, h, v)
            background = GradientDrawable().apply { cornerRadius = 18 * dp; setColor(if (filled) amber else Color.argb(40, 255, 255, 255)) }
            setOnClickListener { onClick() }
        }
        val gap = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = (10 * dp).toInt() }
        if (canClose) box.addView(button("Close all", true) { close(); hide(c) }, gap)
        box.addView(button("OK", false) { hide(c) }, gap)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = (24 * dp).toInt() }
        if (runCatching { wm.addView(box, lp) }.isSuccess) {
            card = box
            main.postDelayed({ if (card === box) { runCatching { wm.removeView(box) }; card = null } }, 30_000)
        }
    }
}
