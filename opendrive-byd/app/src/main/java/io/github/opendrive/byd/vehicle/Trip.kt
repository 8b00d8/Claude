package io.github.opendrive.byd.vehicle

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** One drive: from the first metre to the last stop before a long break. */
data class Trip(
    val startMs: Long,
    val lastMoveMs: Long,
    /** Distance worked out from the speed readings. */
    val km: Float = 0f,
    /** Time actually moving. */
    val movingMs: Long = 0,
    val maxKmh: Float = 0f,
    val batteryStart: Float? = null,
    val batteryNow: Float? = null,
    val fuelStart: Float? = null,
    val fuelNow: Float? = null,
) {
    val avgKmh: Float get() = if (movingMs > 60_000) km / (movingMs / 3_600_000f) else 0f
    val minutes: Long get() = (lastMoveMs - startMs) / 60_000
    val batteryUsed: Float? get() = if (batteryStart != null && batteryNow != null) batteryStart - batteryNow else null
    val fuelUsed: Float? get() = if (fuelStart != null && fuelNow != null) fuelStart - fuelNow else null

    fun json() = JSONObject().apply {
        put("s", startMs); put("l", lastMoveMs); put("k", km.toDouble()); put("m", movingMs); put("x", maxKmh.toDouble())
        batteryStart?.let { put("bs", it.toDouble()) }; batteryNow?.let { put("bn", it.toDouble()) }
        fuelStart?.let { put("fs", it.toDouble()) }; fuelNow?.let { put("fn", it.toDouble()) }
    }

    companion object {
        fun from(o: JSONObject) = Trip(
            o.getLong("s"), o.getLong("l"), o.optDouble("k").toFloat(), o.optLong("m"), o.optDouble("x").toFloat(),
            o.optF("bs"), o.optF("bn"), o.optF("fs"), o.optF("fn"),
        )
        private fun JSONObject.optF(k: String) = if (has(k)) optDouble(k).toFloat() else null
    }
}

/**
 * Counts trips by itself from the car's readings, wherever they come from (the screen and the
 * background service both feed it; distance is worked out from real elapsed time, so a reading
 * fed twice adds nothing). A trip ends after [BREAK_MS] without moving; the last trips are kept.
 */
object TripTracker {
    private const val BREAK_MS = 20 * 60_000L
    private const val KEEP = 400
    private var sp: SharedPreferences? = null
    private var current: Trip? = null
    private var lastMs = 0L
    private var lastSave = 0L
    private var saved: Trip? = null
    /** The demo drive, kept apart and never saved: it must not count towards the real trips. */
    private var demo: Trip? = null
    private var wasCharging = true // a car already charging when OpenDrive starts is not a new charge

    @Synchronized
    fun init(c: Context) {
        if (sp != null) return
        sp = c.applicationContext.getSharedPreferences("opendrive_trips", Context.MODE_PRIVATE).also { p ->
            current = p.getString("current", null)?.let { runCatching { Trip.from(JSONObject(it)) }.getOrNull() }
        }
    }

    /** The trip now, or the last one if the car has not moved since. */
    @Synchronized
    fun update(s: VehicleState, now: Long = System.currentTimeMillis()): Trip? {
        val v = s.speedKmh ?: return current
        val dt = if (lastMs == 0L) 0L else (now - lastMs).coerceIn(0L, 5_000L)
        lastMs = now
        if (s.source == VehicleState.Source.DEMO) return next(demo, s, v, dt, now).also { demo = it }
        // charging sessions, counted for the achievements
        s[Ctl.CHARGING]?.let {
            val charging = it > 0
            if (charging && !wasCharging) {
                sp?.let { p -> p.edit().putInt("charges", p.getInt("charges", 0) + 1).apply() }
                Achievements.check()
            }
            wasCharging = charging
        }
        // the car's odometer, for the odometer achievements
        s.odometerKm?.takeIf { it > (sp?.getInt("odo", 0) ?: 0) }?.let { o ->
            sp?.edit()?.putInt("odo", o)?.apply()
        }
        val before = current
        val t = next(before, s, v, dt, now)
        if (before != null && t != null && t.startMs != before.startMs && before.km >= .3f) keep(before)
        current = t
        if (t != null && t != saved && now - lastSave > 30_000) {
            lastSave = now
            saved = t
            sp?.edit()?.putString("current", t.json().toString())?.apply()
        }
        return t
    }

    /** The trip [t] after one more reading: longer while moving, a new one after a long stop. */
    private fun next(t: Trip?, s: VehicleState, v: Float, dt: Long, now: Long): Trip? {
        if (v < 2f) return t?.copy(batteryNow = s.batteryPct ?: t.batteryNow, fuelNow = s.fuelPct ?: t.fuelNow)
        val c = t?.takeIf { now - it.lastMoveMs <= BREAK_MS } ?: Trip(now, now, batteryStart = s.batteryPct, fuelStart = s.fuelPct)
        return c.copy(
            lastMoveMs = now, km = c.km + v * dt / 3_600_000f, movingMs = c.movingMs + dt,
            maxKmh = maxOf(c.maxKmh, v), batteryNow = s.batteryPct ?: c.batteryNow, fuelNow = s.fuelPct ?: c.fuelNow,
        )
    }

    /** Finished trips, newest first. */
    @Synchronized
    fun history(): List<Trip> = runCatching {
        val a = JSONArray(sp?.getString("history", null) ?: "[]")
        (0 until a.length()).map { Trip.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun keep(t: Trip) {
        val list = (listOf(t) + history()).take(KEEP)
        val p = sp ?: return
        p.edit().putString("history", JSONArray(list.map { it.json() }).toString())
            // all-time totals, kept even when old trips drop off the list
            .putFloat("total_km", p.getFloat("total_km", 0f) + t.km)
            .putInt("total_trips", p.getInt("total_trips", 0) + 1)
            .putLong("total_ms", p.getLong("total_ms", 0L) + t.movingMs)
            .apply()
        Achievements.check()
    }

    /** All-time totals: km, trips, hours moving, charges. */
    data class Totals(val km: Float, val trips: Int, val movingMs: Long, val charges: Int, val odometer: Int = 0)

    @Synchronized
    fun totals(): Totals {
        val p = sp ?: return Totals(0f, 0, 0, 0)
        return Totals(p.getFloat("total_km", 0f), p.getInt("total_trips", 0), p.getLong("total_ms", 0L), p.getInt("charges", 0), p.getInt("odo", 0))
    }

    /** The automatic test only: a few weeks of made-up trips, so the history and achievements show. */
    @Synchronized
    fun seedForTest() {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val r = java.util.Random(5)
        val list = (0 until 28).map { i ->
            val start = now - (i / 2) * day - (if (i % 2 == 0) 9 else 18) * 3_600_000L - r.nextInt(3_000_000)
            val km = 6f + r.nextInt(40) + if (i == 5) 160f else 0f
            val ms = (km / (38f + r.nextInt(30)) * 3_600_000f).toLong()
            Trip(start, start + ms, km, ms, 60f + r.nextInt(60), 80f, 80f - km / 12f, 64f, if (i % 3 == 0) 63f else 64f)
        }
        val p = sp ?: return
        p.edit().putString("history", JSONArray(list.map { it.json() }).toString())
            .putFloat("total_km", list.sumOf { it.km.toDouble() }.toFloat()).putInt("total_trips", list.size)
            .putLong("total_ms", list.sumOf { it.movingMs }).putInt("charges", 9).apply()
        Achievements.check()
    }
}
