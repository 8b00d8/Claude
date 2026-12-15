package io.github.opendrive.byd.split

import android.app.Activity
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.reflect.Method

/**
 * Two apps side by side, the way Android 9 does split screen itself: the first app is started in
 * the left half ("split-screen primary"), the second next to it. Android has no public call for
 * this, so the option is set the way Android's own launcher sets it. Whether this car allows it is
 * found out by a quick test ([probe]) before it is offered.
 */
object Split {
    private const val TAG = "OpenDriveSplit"
    // WindowConfiguration on Android 9
    private const val PRIMARY = 3
    private const val SECONDARY = 4
    private const val PREFS = "opendrive_split"

    /** null not tested yet, true works on this car, false the car blocks it. */
    fun works(c: Context): Boolean? {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (p.contains("works")) p.getBoolean("works", false) else null
    }

    internal fun setWorks(c: Context, ok: Boolean, why: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("works", ok).putString("why", why).apply()
        Log.i(TAG, "works=$ok ($why)")
    }

    fun why(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("why", "").orEmpty()

    /** What the system says about split screen (Android's own switches). */
    fun systemAllows(): Boolean {
        fun flag(name: String): Boolean? = runCatching {
            val id = Resources.getSystem().getIdentifier(name, "bool", "android")
            if (id == 0) null else Resources.getSystem().getBoolean(id)
        }.getOrNull()
        val multi = flag("config_supportsMultiWindow")
        val split = flag("config_supportsSplitScreenMultiWindow")
        Log.i(TAG, "system: multiWindow=$multi splitScreen=$split")
        return multi != false && split != false
    }

    /** Pairs used before, newest first: "left key|right key". */
    fun pairs(c: Context): List<Pair<String, String>> =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pairs", "").orEmpty().split('\n')
            .mapNotNull { l -> l.split('|').takeIf { it.size == 2 }?.let { it[0] to it[1] } }

    private fun remember(c: Context, left: String, right: String) {
        val all = (listOf(left to right) + pairs(c).filter { it != left to right }).take(6)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pairs", all.joinToString("\n") { "${it.first}|${it.second}" }).apply()
    }

    /** A hidden method of Android, reached the way that works on Android 9 for apps. */
    private fun hidden(cls: Class<*>, name: String, vararg params: Class<*>): Method? = runCatching {
        val getDeclared = Class::class.java.getDeclaredMethod("getDeclaredMethod", String::class.java, arrayOf<Class<*>>()::class.java)
        (getDeclared.invoke(cls, name, params) as Method).apply { isAccessible = true }
    }.onFailure { Log.i(TAG, "no $name: $it") }.getOrNull()

    private fun options(mode: Int): Bundle? {
        val o = ActivityOptions.makeBasic()
        val set = hidden(ActivityOptions::class.java, "setLaunchWindowingMode", Int::class.javaPrimitiveType!!) ?: return null
        return runCatching { set.invoke(o, mode); o.toBundle() }.onFailure { Log.i(TAG, "set mode: $it") }.getOrNull()
    }

    private fun intentFor(c: Context, key: String): Intent? {
        // "package/activity", also the short form "package/.Activity"
        val comp = if ('/' in key) ComponentName.unflattenFromString(key) else null
        val i = if (comp != null) Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(comp)
            else c.packageManager.getLaunchIntentForPackage(key.substringBefore('/')) ?: return null
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Opens [left] on the left half and [right] on the right half. False when it could not be started. */
    fun open(c: Context, left: String, right: String): Boolean {
        val l = intentFor(c, left) ?: return false
        val r = intentFor(c, right) ?: return false
        val first = options(PRIMARY) ?: return false
        // the car's bars back once, before the split: changing them later would resize both halves
        io.github.opendrive.byd.car.CarBars.set(c, false)
        if (runCatching { c.startActivity(l, first) }.onFailure { Log.i(TAG, "left: $it") }.isFailure) return false
        remember(c, left, right)
        // the right half the moment the left one is in place: OpenDrive's home moving into the other half
        // says so ([docked]); a fixed wait only as a fallback, so nothing sits there waiting
        startedAt = android.os.SystemClock.uptimeMillis()
        pendingRight = r.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        pendingFrom = c.applicationContext
        main.postDelayed(fallback, 900)
        return true
    }

    private val main = Handler(Looper.getMainLooper())
    private var pendingRight: Intent? = null
    private var pendingFrom: Context? = null
    private var startedAt = 0L
    private val fallback = Runnable { openRight("fallback") }

    /** True from the tap until both halves are open: OpenDrive keeps still meanwhile (no bar changes). */
    val opening: Boolean get() = pendingRight != null

    /** OpenDrive's home is now beside the left app: the left half is in place. */
    fun docked() { if (pendingRight != null) { main.removeCallbacks(fallback); main.post { openRight("docked") } } }

    private fun openRight(why: String) {
        val r = pendingRight ?: return
        val c = pendingFrom ?: return
        pendingRight = null; pendingFrom = null
        main.removeCallbacks(fallback)
        Log.i(TAG, "right half after ${android.os.SystemClock.uptimeMillis() - startedAt} ms ($why)")
        if (runCatching { c.startActivity(r, options(SECONDARY)) }.onFailure { Log.i(TAG, "right: $it") }.isFailure)
            runCatching { c.startActivity(r) }
    }

    /**
     * The test: a tiny OpenDrive window is opened in the left half; if Android really put it in split
     * screen, split screen works on this car. It closes itself right away and remembers the answer.
     */
    fun probe(from: Activity, done: (Boolean) -> Unit) {
        if (!systemAllows()) { setWorks(from, false, "switched off in this car's system"); done(false); return }
        val opts = options(PRIMARY)
        if (opts == null) { setWorks(from, false, "Android did not accept the split option"); done(false); return }
        SplitProbeActivity.result = { ok -> Handler(Looper.getMainLooper()).post { done(ok) } }
        val i = Intent(from, SplitProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        if (runCatching { from.startActivity(i, opts) }.onFailure { Log.i(TAG, "probe: $it") }.isFailure) {
            SplitProbeActivity.result = null
            setWorks(from, false, "the car refused to open a window in split screen"); done(false)
        }
    }
}

/** Opened in the left half by [Split.probe]; reports whether it really is in split screen, then closes. */
class SplitProbeActivity : Activity() {
    companion object { var result: ((Boolean) -> Unit)? = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(android.widget.TextView(this).apply {
            text = "Testing split screen…"; textSize = 22f; gravity = android.view.Gravity.CENTER
            setBackgroundColor(0xFF12161C.toInt()); setTextColor(0xFFF3F5F8.toInt())
        })
        window.decorView.postDelayed({
            val ok = isInMultiWindowMode
            Split.setWorks(this, ok, if (ok) "tested: the window opened in split screen" else "tested: the car opened it full screen")
            result?.invoke(ok); result = null
            finishAndRemoveTask()
        }, 1500)
    }
}
