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

    /** The first-launch setup screen has been seen. */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()

    /** 0 = follow the car's day/night, 1 = always light, 2 = always dark. */
    var themeMode: Int
        get() = sp.getInt("theme_mode", 0)
        set(v) = sp.edit().putInt("theme_mode", v).apply()

    /** The climate bar along the bottom of the screen. */
    /** Screen size: index into Od.Sizes (2 = normal). */
    var uiSize: Int
        get() = sp.getInt("ui_size", 2)
        set(v) = sp.edit().putInt("ui_size", v).apply()

    var showClimate: Boolean
        get() = sp.getBoolean("show_climate2", false)
        set(v) = sp.edit().putBoolean("show_climate2", v).apply()

    var floatX: Int
        get() = sp.getInt("float_x", 24)
        set(v) = sp.edit().putInt("float_x", v).apply()
    var floatY: Int
        get() = sp.getInt("float_y", 300)
        set(v) = sp.edit().putInt("float_y", v).apply()

    /** The BYD app the driver picked for a shortcut ("package/activity"), or null to find it automatically. */
    fun target(name: String): String? = sp.getString("target_$name", null)
    fun setTarget(name: String, key: String?) = sp.edit().putString("target_$name", key).apply()

    /** What each home tile opens: "byd:WIFI" for one of the car's windows, "package/activity" for an app, "" for empty. */
    /** The home board as JSON (see BoardItem); null until it is first arranged. */
    var board: String?
        get() = sp.getString("board", null)
        set(v) = sp.edit().putString("board", v).apply()

    /** The car allowed OpenDrive's system connection once (see CarShell); it then keeps the home set. */
    var carLinked: Boolean
        get() = sp.getBoolean("car_linked", false)
        set(v) = sp.edit().putBoolean("car_linked", v).apply()

    /** Google Maps' map widget shown in the map card (0 = none, OpenDrive's own map). */
    var mapWidget: Int
        get() = sp.getInt("map_widget", 0)
        set(v) = sp.edit().putInt("map_widget", v).apply()

    /** Apps already given an icon on the home pages (removed ones are not put back). */
    var knownApps: Set<String>
        get() = sp.getStringSet("known_apps", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("known_apps", v).apply()

    /** The home was set to the drive card and map layout once. */
    /** The home of version 3: page 1 drive and map, page 2 the car's utilities, apps only in Apps. */
    var homeV3: Boolean
        get() = sp.getBoolean("home_v3", false)
        set(v) = sp.edit().putBoolean("home_v3", v).apply()

    /** Apps opened lately, newest first (for the Apps page). */
    var recentApps: List<String>
        get() = sp.getString("recent_apps", "").orEmpty().split('\n').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("recent_apps", v.joinToString("\n")).apply()

    /** OpenDrive's own wallpaper (dusk over the hills) was set once, on the first start. */
    var defaultWallpaper: Boolean
        get() = sp.getBoolean("default_wallpaper", false)
        set(v) = sp.edit().putBoolean("default_wallpaper", v).apply()

    /** OpenDrive's own wallpaper: 0 not used, 1 follows the theme (day light / dusk dark), 2 dusk only, 3 day only. -1 not decided yet. */
    var builtinWp: Int
        get() = sp.getInt("builtin_wp", -1)
        set(v) = sp.edit().putInt("builtin_wp", v).apply()

    var homeV2: Boolean
        get() = sp.getBoolean("home_v2", false)
        set(v) = sp.edit().putBoolean("home_v2", v).apply()

    /** This screen has no car connection (and no root): permissions go through Android's own pages. */
    /** BYD's Test Tool was already opened directly once (on newer car software its switch stays locked until the code is entered). */
    var triedTestTool: Boolean
        get() = sp.getBoolean("tried_test_tool", false)
        set(v) = sp.edit().putBoolean("tried_test_tool", v).apply()

    var noCarConnection: Boolean
        get() = sp.getBoolean("no_car_connection", false)
        set(v) = sp.edit().putBoolean("no_car_connection", v).apply()

    var homeTiles: List<String>
        get() = sp.getString("home_tiles", null)?.split('\n') ?: DEFAULT_TILES
        set(v) = sp.edit().putString("home_tiles", v.joinToString("\n")).apply()

    /** Index into the accent colours offered in Launcher settings. */
    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit().putInt("palette", v).apply()

    var accent: Int
        get() = sp.getInt("accent", 0)
        set(v) = sp.edit().putInt("accent", v).apply()

    var showMedia: Boolean
        get() = sp.getBoolean("show_media", true)
        set(v) = sp.edit().putBoolean("show_media", v).apply()

    var showMessages: Boolean
        get() = sp.getBoolean("show_messages", true)
        set(v) = sp.edit().putBoolean("show_messages", v).apply()

    /** Hide the car's own top bar (its clock) and bottom button bar while OpenDrive's home is showing. */
    var hideCarBars: Boolean
        get() = sp.getBoolean("hide_car_bars", true)
        set(v) = sp.edit().putBoolean("hide_car_bars", v).apply()

    /** The menu bar (Home, Apps, pins, Settings) along the bottom (true) or down the left side. */
    var menuBottom: Boolean
        get() = sp.getBoolean("menu_bottom", true)
        set(v) = sp.edit().putBoolean("menu_bottom", v).apply()

    /**
     * Look: 0 Standard, 1 Simple, 2 Clean (side bar, large icons, one dashboard).
     * Kept under a new name, so cars that had an earlier look start with Clean too.
     */
    var style: Int
        get() = sp.getInt("look", 2)
        set(v) = sp.edit().putInt("look", v).apply()

    /** An update was handed to the car to install. */
    var updating: Boolean
        get() = sp.getBoolean("updating", false)
        // written at once: the install closes OpenDrive moments later
        set(v) { sp.edit().putBoolean("updating", v).commit() }

    /** Minutes without a touch before the screensaver; 0 = never. */
    var saverMin: Int
        get() = sp.getInt("saver_min", 10)
        set(v) = sp.edit().putInt("saver_min", v).apply()

    /** The dock: 0 a bar along the edge, 1 floating (rounded, with space around it). */
    var dockStyle: Int
        get() = sp.getInt("dock_style", 0)
        set(v) = sp.edit().putInt("dock_style", v).apply()
    /** The dock's background: 0 solid, 1 see-through, 2 in the accent colour. */
    var dockBg: Int
        get() = sp.getInt("dock_bg", 1)
        set(v) = sp.edit().putInt("dock_bg", v).apply()
    var dockClimate: Boolean
        get() = sp.getBoolean("dock_climate", true)
        set(v) = sp.edit().putBoolean("dock_climate", v).apply()
    var dockClock: Boolean
        get() = sp.getBoolean("dock_clock", false)
        set(v) = sp.edit().putBoolean("dock_clock", v).apply()
    var dockSettings: Boolean
        get() = sp.getBoolean("dock_settings", true)
        set(v) = sp.edit().putBoolean("dock_settings", v).apply()

    /** While driving, the home shows a simple view: big map, speed and music. */
    var driveView: Boolean
        get() = sp.getBoolean("drive_view", true)
        set(v) = sp.edit().putBoolean("drive_view", v).apply()

    /** Screensaver only while the car is parked (never over the map while driving). */
    var saverParked: Boolean
        get() = sp.getBoolean("saver_parked", true)
        set(v) = sp.edit().putBoolean("saver_parked", v).apply()

    /** When a door opens while parked: 0 nothing, 1 OpenDrive's door picture, 2 the car's own 360 camera. */
    var doorMode: Int
        get() = sp.getInt("door_mode", if (sp.getBoolean("door_alert", true)) 2 else 0)
        set(v) = sp.edit().putInt("door_mode", v).putBoolean("door_alert", v != 0).apply()

    /** A reminder when the car is parked with a window or the sunroof still open. */
    var windowReminder: Boolean
        get() = sp.getBoolean("window_reminder", true)
        set(v) = sp.edit().putBoolean("window_reminder", v).apply()

    /** Size of the app icons in the dock: 0 small, 1 medium, 2 large. */
    var dockSize: Int
        get() = sp.getInt("dock_size", 1)
        set(v) = sp.edit().putInt("dock_size", v).apply()

    /** 24-hour clock (true) or 12-hour. */
    var clock24: Boolean
        get() = sp.getBoolean("clock24", true)
        set(v) = sp.edit().putBoolean("clock24", v).apply()

    /** The greeting and date at the top of the home screen. */
    var greeting: Boolean
        get() = sp.getBoolean("greeting", true)
        set(v) = sp.edit().putBoolean("greeting", v).apply()

    /** Background: 0 soft gradient, 1 plain, 2 pure black (night) / white (day). */
    var backdrop: Int
        // a new name with the Clean look: it starts on its own quiet background, not on the wallpaper
        get() = sp.getInt("background", 0)
        set(v) = sp.edit().putInt("background", v).apply()

    /** Screensaver look: 0 Clock, 1 Split, 2 Analog, 3 Minimal. */
    var saverStyle: Int
        get() = sp.getInt("saver_style", 0)
        set(v) = sp.edit().putInt("saver_style", v).apply()
    var saverWeather: Boolean
        get() = sp.getBoolean("saver_weather", true)
        set(v) = sp.edit().putBoolean("saver_weather", v).apply()
    var saverCar: Boolean
        get() = sp.getBoolean("saver_car", true)
        set(v) = sp.edit().putBoolean("saver_car", v).apply()
    var saverMedia: Boolean
        get() = sp.getBoolean("saver_media", true)
        set(v) = sp.edit().putBoolean("saver_media", v).apply()
    /** 0 dim, 1 normal, 2 bright. */
    var saverDim: Int
        get() = sp.getInt("saver_dim", 1)
        set(v) = sp.edit().putInt("saver_dim", v).apply()
    var saverGlow: Boolean
        get() = sp.getBoolean("saver_glow", true)
        set(v) = sp.edit().putBoolean("saver_glow", v).apply()

    /** Names under the dock icons. */
    var dockLabels: Boolean
        get() = sp.getBoolean("dock_labels", false)
        set(v) = sp.edit().putBoolean("dock_labels", v).apply()

    companion object {
        /** Eight tiles show with both cards on; twelve when the cards are hidden. */
        val DEFAULT_TILES = listOf(
            "byd:WIFI", "byd:BLUETOOTH", "byd:SOUND", "byd:DISPLAY",
            "byd:CLIMATE", "byd:ENERGY", "byd:VEHICLE", "byd:PHONE",
            "byd:MUSIC", "byd:NAVIGATION", "byd:SETTINGS", "",
        )
    }
}
