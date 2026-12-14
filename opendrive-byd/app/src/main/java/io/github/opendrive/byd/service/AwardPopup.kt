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
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.opendrive.byd.MainActivity
import io.github.opendrive.byd.R

/**
 * A newly earned achievement, wherever the driver is (Chrome, Maps, the car's own screens):
 * a card that slides in at the top of the screen for a few seconds (when OpenDrive may draw over
 * other apps), and always a notification, both opening OpenDrive's achievements when tapped.
 */
object AwardPopup {
    private const val CHANNEL = "opendrive_awards"
    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Pair<String, String>>()
    private var showing = false

    fun show(c: Context, title: String, text: String) {
        val app = c.applicationContext
        notify(app, title, text)
        if (!Settings.canDrawOverlays(app)) return
        main.post {
            queue.addLast(title to text)
            if (!showing) next(app)
        }
    }

    private fun open(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 7, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, "awards")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(c: Context, title: String, text: String) = runCatching {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Achievements", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When you earn an achievement"
            enableVibration(false)
            setSound(null, null)
        })
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_trophy)
            .setColor(Color.rgb(242, 189, 66))
            .setContentTitle("Achievement unlocked: $title")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(open(c))
            .build()
        nm.notify(("award:$title").hashCode(), n)
    }

    private fun next(c: Context) {
        val (title, text) = queue.removeFirstOrNull() ?: run { showing = false; return }
        showing = true
        val wm = c.getSystemService(WindowManager::class.java)
        val dp = c.resources.displayMetrics.density
        val gold = Color.rgb(242, 189, 66)
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (16 * dp).toInt(); setPadding((20 * dp).toInt(), p, (28 * dp).toInt(), p)
            background = GradientDrawable().apply {
                cornerRadius = 26 * dp
                colors = intArrayOf(Color.argb(250, 34, 30, 22), Color.argb(250, 16, 18, 24))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                setStroke((1.5f * dp).toInt(), Color.argb(170, 242, 189, 66))
            }
            elevation = 18 * dp
        }
        val badge = ImageView(c).apply {
            setImageResource(R.drawable.ic_trophy)
            setColorFilter(Color.rgb(30, 24, 10))
            val p = (12 * dp).toInt(); setPadding(p, p, p, p)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(gold) }
        }
        card.addView(badge, LinearLayout.LayoutParams((60 * dp).toInt(), (60 * dp).toInt()))
        val words = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding((18 * dp).toInt(), 0, 0, 0) }
        words.addView(TextView(c).apply {
            this.text = "ACHIEVEMENT UNLOCKED"; setTextColor(gold); textSize = 13f; letterSpacing = .12f; typeface = Typeface.DEFAULT_BOLD
        })
        words.addView(TextView(c).apply { this.text = title; setTextColor(Color.WHITE); textSize = 22f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
        words.addView(TextView(c).apply { this.text = text; setTextColor(Color.argb(200, 255, 255, 255)); textSize = 15f; maxLines = 2 })
        card.addView(words, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = (24 * dp).toInt() }
        var gone = false
        fun close() {
            if (gone) return; gone = true
            card.animate().translationY(-160 * dp).alpha(0f).setDuration(350).withEndAction {
                runCatching { wm.removeView(card) }
                main.postDelayed({ next(c) }, 400)
            }.start()
        }
        card.setOnClickListener {
            runCatching { open(c).send() }
            close()
        }
        if (runCatching { wm.addView(card, lp) }.isFailure) { showing = false; return }
        card.translationY = -160 * dp; card.alpha = 0f
        card.animate().translationY(0f).alpha(1f).setDuration(450).setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
        main.postDelayed({ close() }, 6_000)
        card.visibility = View.VISIBLE
    }
}
