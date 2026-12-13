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
    private const val KEEP = 10
    private var sp: SharedPreferences? = null
    private var current: Trip? = null
    private var lastMs = 0L
    private var lastSave = 0L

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
        var t = current
        if (v >= 2f) {
            if (t == null || now - t.lastMoveMs > BREAK_MS) {
                t?.let { if (it.km >= .3f) keep(it) }
                t = Trip(now, now, batteryStart = s.batteryPct, fuelStart = s.fuelPct)
            }
            t = t.copy(
                lastMoveMs = now, km = t.km + v * dt / 3_600_000f, movingMs = t.movingMs + dt,
                maxKmh = maxOf(t.maxKmh, v), batteryNow = s.batteryPct, fuelNow = s.fuelPct,
            )
        } else if (t != null) {
            t = t.copy(batteryNow = s.batteryPct ?: t.batteryNow, fuelNow = s.fuelPct ?: t.fuelNow)
        }
        current = t
        if (t != null && now - lastSave > 30_000) {
            lastSave = now
            sp?.edit()?.putString("current", t.json().toString())?.apply()
        }
        return t
    }

    /** Finished trips, newest first. */
    @Synchronized
    fun history(): List<Trip> = runCatching {
        val a = JSONArray(sp?.getString("history", null) ?: "[]")
        (0 until a.length()).map { Trip.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun keep(t: Trip) {
        val list = (listOf(t) + history()).take(KEEP)
        sp?.edit()?.putString("history", JSONArray(list.map { it.json() }).toString())?.apply()
    }
}
