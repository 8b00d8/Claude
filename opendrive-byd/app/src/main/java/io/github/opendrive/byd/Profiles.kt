package io.github.opendrive.byd

import android.content.Context
import android.content.SharedPreferences
import io.github.opendrive.byd.vehicle.Ctl

/**
 * Driver profiles: each keeps its own home layout, dock, theme and look, seat heating and cooling,
 * steering wheel heat and (when the car reports it) the seat position. Switching saves the current
 * settings into the profile being left and copies the chosen profile's into OpenDrive's settings.
 */
class Profiles(context: Context) {
    private val ctx = context.applicationContext
    private val meta: SharedPreferences = ctx.getSharedPreferences("opendrive_profiles", Context.MODE_PRIVATE)
    private val main: SharedPreferences = ctx.getSharedPreferences("opendrive_byd", Context.MODE_PRIVATE)

    data class Profile(val id: String, val name: String, val color: Int)

    val list: List<Profile>
        get() = meta.getString("list", "").orEmpty().split('\n').mapNotNull { line ->
            val p = line.split('|'); if (p.size < 3) null else Profile(p[0], p[1], p[2].toIntOrNull() ?: 0)
        }

    private fun saveList(l: List<Profile>) =
        meta.edit().putString("list", l.joinToString("\n") { "${it.id}|${it.name.replace('|', ' ').replace('\n', ' ')}|${it.color}" }).apply()

    var activeId: String?
        get() = meta.getString("active", null)?.takeIf { id -> list.any { it.id == id } }
        private set(v) = meta.edit().putString("active", v).apply()

    val active: Profile? get() = activeId?.let { id -> list.firstOrNull { it.id == id } }

    private fun store(id: String) = ctx.getSharedPreferences("opendrive_profile_$id", Context.MODE_PRIVATE)

    /** A new profile, starting as a copy of how OpenDrive is set up now. The first one also becomes the active one. */
    fun add(name: String): Profile {
        val l = list
        val p = Profile(System.currentTimeMillis().toString(36), name.trim().ifEmpty { "Driver ${l.size + 1}" }, l.size % COLORS)
        saveList(l + p)
        copy(main, store(p.id))
        if (activeId == null) activeId = p.id
        return p
    }

    fun rename(id: String, name: String) = saveList(list.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })

    fun delete(id: String) {
        saveList(list.filter { it.id != id })
        store(id).edit().clear().apply()
        // nobody is active until the next driver's settings are loaded (switchTo), or the deleted
        // driver's settings, still in use, would be saved over the next driver's
        if (meta.getString("active", null) == id) activeId = null
    }

    /** Keeps the present settings and comfort levels in the active profile. */
    fun saveCurrent(comfort: Map<Ctl, Int>) {
        val id = activeId ?: return
        val s = store(id)
        copy(main, s)
        val e = s.edit()
        for (c in COMFORT) comfort[c]?.let { e.putInt("c_${c.name}", it) }
        e.apply()
    }

    /** Makes [id] the active profile: its settings go into OpenDrive's. Returns its comfort levels to send to the car. */
    fun switchTo(id: String, comfort: Map<Ctl, Int>): Map<Ctl, Int> {
        if (list.none { it.id == id }) return emptyMap()
        saveCurrent(comfort)
        val s = store(id)
        copy(s, main)
        activeId = id
        return COMFORT.mapNotNull { c -> if (s.contains("c_${c.name}")) c to s.getInt("c_${c.name}", 0) else null }.toMap()
    }

    /** The seat position kept in the active profile. */
    var seat: FloatArray?
        get() = activeId?.let { io.github.opendrive.byd.vehicle.SeatMemory.decode(store(it).getString("seat", null)) }
        set(v) { activeId?.let { id -> store(id).edit().apply { if (v == null) remove("seat") else putString("seat", io.github.opendrive.byd.vehicle.SeatMemory.encode(v)) }.apply() } }

    companion object {
        const val COLORS = 6
        val COMFORT = listOf(Ctl.SEAT_HEAT_DRIVER, Ctl.SEAT_HEAT_PASS, Ctl.SEAT_VENT_DRIVER, Ctl.SEAT_VENT_PASS, Ctl.WHEEL_HEAT)

        /** The settings each profile has its own copy of (everything about the look and the home). */
        private val KEYS = listOf(
            "board", "pinned", "map_widget",
            "theme_mode", "palette", "accent", "style", "builtin_wp", "backdrop", "backdrop_clean", "ui_size",
            "dock_style", "dock_bg", "dock_climate", "dock_clock", "dock_settings", "dock_size", "dock_labels",
            "clock24", "greeting", "menu_bottom", "drive_view",
            "saver_style", "saver_weather", "saver_car", "saver_media", "saver_dim", "saver_glow", "saver_min",
        )

        private fun copy(from: SharedPreferences, to: SharedPreferences) {
            val all = from.all
            val e = to.edit()
            for (k in KEYS) when (val v = all[k]) {
                null -> e.remove(k)
                is String -> e.putString(k, v)
                is Int -> e.putInt(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Long -> e.putLong(k, v)
                is Float -> e.putFloat(k, v)
                is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
            }
            e.commit()
        }
    }
}
