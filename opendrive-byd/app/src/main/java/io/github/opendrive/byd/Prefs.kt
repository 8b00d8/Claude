package io.github.opendrive.byd

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("opendrive_byd", Context.MODE_PRIVATE)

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

    /** Ordered list of "package/activity" component strings pinned to the side bar. */
    var pinned: List<String>?
        get() = sp.getString("pinned", null)?.split('\n')?.filter { it.isNotBlank() }
        set(v) = sp.edit().putString("pinned", v?.joinToString("\n")).apply()

    /** Bring OpenDrive back whenever the stock home screen appears (needs the accessibility service). */
    var replaceHome: Boolean
        get() = sp.getBoolean("replace_home", true)
        set(v) = sp.edit().putBoolean("replace_home", v).apply()

    /** Show the door alert (with the car's own BYD pictures) when a door, the boot or the bonnet opens. */
    var doorAlert: Boolean
        get() = sp.getBoolean("door_alert", true)
        set(v) = sp.edit().putBoolean("door_alert", v).apply()

    var floatX: Int
        get() = sp.getInt("float_x", 24)
        set(v) = sp.edit().putInt("float_x", v).apply()
    var floatY: Int
        get() = sp.getInt("float_y", 300)
        set(v) = sp.edit().putInt("float_y", v).apply()

    /** The BYD app the driver picked for a shortcut ("package/activity"), or null to find it automatically. */
    fun target(name: String): String? = sp.getString("target_$name", null)
    fun setTarget(name: String, key: String?) = sp.edit().putString("target_$name", key).apply()
}
