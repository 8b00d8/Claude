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
}
