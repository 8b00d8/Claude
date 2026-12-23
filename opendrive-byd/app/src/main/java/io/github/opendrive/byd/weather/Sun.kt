package io.github.opendrive.byd.weather

import android.content.Context
import android.location.LocationManager
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Sunrise and sunset where the car is, worked out on the car itself (NOAA's sun equations; no
 * internet needed). Used to switch OpenDrive light in the morning and dark at night.
 */
object Sun {
    private const val PREFS = "opendrive_sun"

    /** True between sunrise and sunset at the car's last known place; 7:00 to 19:00 when it is not known. */
    fun isDay(c: Context, now: Long = System.currentTimeMillis()): Boolean {
        val place = place(c)
        if (place == null) {
            val h = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
            return h in 7..18
        }
        return isDay(place.first, place.second, now)
    }

    /** Sun up at [lat], [lon] at the moment [now] (milliseconds, UTC based). */
    fun isDay(lat: Double, lon: Double, now: Long): Boolean {
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = now }
        val g = 2 * Math.PI / 365 * (utc.get(java.util.Calendar.DAY_OF_YEAR) - 1)
        val eq = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val la = Math.toRadians(lat)
        val x = cos(Math.toRadians(90.833)) / (cos(la) * cos(decl)) - tan(la) * tan(decl)
        if (x >= 1) return false  // polar night
        if (x <= -1) return true  // midnight sun
        val ha = Math.toDegrees(acos(x))
        val rise = 720 - 4 * (lon + ha) - eq // minutes after UTC midnight
        val set = 720 - 4 * (lon - ha) - eq
        val m = utc.get(java.util.Calendar.HOUR_OF_DAY) * 60.0 + utc.get(java.util.Calendar.MINUTE)
        // the day can wrap past UTC midnight: compare on a 24-hour circle
        fun norm(v: Double) = ((v % 1440) + 1440) % 1440
        val r = norm(rise); val s = norm(set); val t = norm(m)
        return if (r < s) t in r..s else t >= r || t <= s
    }

    /** The car's last known place, remembered so the answer stays right without a fresh fix. */
    @android.annotation.SuppressLint("MissingPermission") // without the permission there is no location, and the last place is used
    private fun place(c: Context): Pair<Double, Double>? {
        val sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fresh = runCatching {
            val lm = c.getSystemService(LocationManager::class.java)
            lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
        }.getOrNull()
        if (fresh != null) {
            val la = fresh.latitude.toFloat(); val lo = fresh.longitude.toFloat()
            // about 10 km is plenty for sunrise and sunset: no need to write every minute
            if (kotlin.math.abs(sp.getFloat("lat", 999f) - la) > .1f || kotlin.math.abs(sp.getFloat("lon", 999f) - lo) > .1f)
                sp.edit().putFloat("lat", la).putFloat("lon", lo).apply()
            return fresh.latitude to fresh.longitude
        }
        if (!sp.contains("lat")) return null
        return sp.getFloat("lat", 0f).toDouble() to sp.getFloat("lon", 0f).toDouble()
    }
}
