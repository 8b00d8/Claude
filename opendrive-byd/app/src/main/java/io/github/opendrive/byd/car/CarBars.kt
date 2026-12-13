package io.github.opendrive.byd.car

import android.content.Context
import android.provider.Settings

/**
 * The car's own bars: its clock and status along the top, its buttons along the bottom.
 *
 * DiLink draws them itself and does not hide them when an app asks for full screen. What it
 * does follow is Android's "policy_control" setting (DiLink 3 is Android 10, where it still
 * exists), the same switch other DiLink launchers use. Writing it needs WRITE_SECURE_SETTINGS,
 * which the car's own connection grants once (see [CarShell.extras]).
 *
 * OpenDrive hides the bars while its home is on screen and gives them back the moment another
 * app comes up, so inside apps the car looks as it always does.
 */
object CarBars {
    private const val KEY = "policy_control"
    private const val HIDE = "immersive.full=*"

    /** True when OpenDrive may change the setting (the car's connection gave the permission). */
    fun canControl(c: Context): Boolean = runCatching {
        val now = Settings.Global.getString(c.contentResolver, KEY)
        Settings.Global.putString(c.contentResolver, KEY, now)
        true
    }.getOrDefault(false)

    fun hidden(c: Context): Boolean =
        runCatching { Settings.Global.getString(c.contentResolver, KEY).orEmpty().contains("immersive.full") }.getOrDefault(false)

    /** Hide (true) or show (false) both bars. Returns false when the car has not allowed it yet. */
    fun set(c: Context, hide: Boolean): Boolean = runCatching {
        val want = if (hide) HIDE else null
        if (Settings.Global.getString(c.contentResolver, KEY) != want) Settings.Global.putString(c.contentResolver, KEY, want)
        true
    }.getOrDefault(false)
}
