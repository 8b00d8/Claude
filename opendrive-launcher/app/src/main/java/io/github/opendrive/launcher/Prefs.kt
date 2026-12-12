package io.github.opendrive.launcher

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("opendrive", Context.MODE_PRIVATE)

    enum class DataMode { AUTO, BYD, DEMO }

    var dataMode: DataMode
        get() = runCatching { DataMode.valueOf(sp.getString("data_mode", null)!!) }.getOrDefault(DataMode.AUTO)
        set(v) = sp.edit().putString("data_mode", v.name).apply()

    var floatingButton: Boolean
        get() = sp.getBoolean("floating", true)
        set(v) = sp.edit().putBoolean("floating", v).apply()

    var autostart: Boolean
        get() = sp.getBoolean("autostart", true)
        set(v) = sp.edit().putBoolean("autostart", v).apply()

    /** Ordered list of "package/activity" component strings pinned to the home screen. */
    var pinned: List<String>?
        get() = sp.getString("pinned", null)?.split('\n')?.filter { it.isNotBlank() }
        set(v) = sp.edit().putString("pinned", v?.joinToString("\n")).apply()

    /** Bring OpenDrive back whenever the stock home screen appears (needs the accessibility service). */
    var replaceHome: Boolean
        get() = sp.getBoolean("replace_home", true)
        set(v) = sp.edit().putBoolean("replace_home", v).apply()

    /** Bluetooth LE link to an iPhone for messages and calls. */
    var iphoneLink: Boolean
        get() = sp.getBoolean("iphone_link", false)
        set(v) = sp.edit().putBoolean("iphone_link", v).apply()

    var themeId: String?
        get() = sp.getString("theme", null)
        set(v) = sp.edit().putString("theme", v).apply()

    var floatX: Int
        get() = sp.getInt("float_x", 24)
        set(v) = sp.edit().putInt("float_x", v).apply()
    var floatY: Int
        get() = sp.getInt("float_y", 300)
        set(v) = sp.edit().putInt("float_y", v).apply()

    /** A short welcome animation in the theme's style when the car starts. */
    var welcome: Boolean
        get() = sp.getBoolean("welcome", true)
        set(v) = sp.edit().putBoolean("welcome", v).apply()

    /** A full-screen picture of the car when a door, the boot or the bonnet opens. */
    var doorScreen: Boolean
        get() = sp.getBoolean("door_screen", true)
        set(v) = sp.edit().putBoolean("door_screen", v).apply()

    /** Show the rear camera in OpenDrive while in R (off = leave it to the car's own camera screen). */
    var reverseCamera: Boolean
        get() = sp.getBoolean("reverse_camera", true)
        set(v) = sp.edit().putBoolean("reverse_camera", v).apply()

    /** Which camera is the rear camera; null picks it automatically. */
    var cameraId: String?
        get() = sp.getString("camera_id", null)
        set(v) = sp.edit().putString("camera_id", v).apply()

    var cameraMirror: Boolean
        get() = sp.getBoolean("camera_mirror", false)
        set(v) = sp.edit().putBoolean("camera_mirror", v).apply()

    /** Open OpenDrive's own Wi-Fi, Bluetooth, sound and settings pages when the car's settings app comes up. */
    var replaceSettings: Boolean
        get() = sp.getBoolean("replace_settings", true)
        set(v) = sp.edit().putBoolean("replace_settings", v).apply()

    /** Until this time (ms since 1970) the car's own settings may stay open: OpenDrive sent the driver there. */
    var allowSystemUntil: Long
        get() = sp.getLong("allow_system_until", 0L)
        set(v) = sp.edit().putLong("allow_system_until", v).apply()

    fun allowSystem(minutes: Int = 5) { allowSystemUntil = System.currentTimeMillis() + minutes * 60_000L }
}
