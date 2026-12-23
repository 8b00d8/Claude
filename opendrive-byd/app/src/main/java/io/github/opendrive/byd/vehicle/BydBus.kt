package io.github.opendrive.byd.vehicle

import android.content.Context
import android.util.Log

/**
 * BYD's general signal bus (BYDAutoDeviceManager), the way Dudu and other tested DiLink launchers
 * read what the per-device classes do not give: the turn indicators and the steering angle.
 * Every signal has an id in BYDAutoFeatureIds, looked up by name once.
 */
class BydBus private constructor(private val manager: Any, private val getInt: java.lang.reflect.Method, private val getDouble: java.lang.reflect.Method?) {

    // Integer.MIN_VALUE = looked up and not on this car, so the lookup is never repeated
    private val ids = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun id(group: String, field: String): Int? = ids.getOrPut("$group.$field") {
        runCatching { Class.forName("android.hardware.bydauto.BYDAutoFeatureIds\$$group").getField(field).getInt(null) }.getOrDefault(Int.MIN_VALUE)
    }.takeIf { it != Int.MIN_VALUE }

    private fun int(id: Int): Int? = runCatching { getInt.invoke(manager, 0, id) as? Int }.getOrNull()
        ?.takeIf { it != UNAVAILABLE && it != NOT_FITTED && it != -10011 && it != -10013 && it >= 0 }

    private fun double(id: Int): Double? = runCatching { getDouble?.invoke(manager, 0, id) as? Double }.getOrNull()
        ?.takeIf { !it.isNaN() && it != UNAVAILABLE.toDouble() && it != NOT_FITTED.toDouble() }

    fun read(group: String, field: String): Int? = id(group, field)?.let(::int)

    private val setInt by lazy { runCatching { manager.javaClass.getMethod("setInt", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType) }.getOrNull() }
    private val setIntArray by lazy { runCatching { manager.javaClass.getMethod("setIntArray", Int::class.javaPrimitiveType, IntArray::class.java, IntArray::class.java) }.getOrNull() }

    /** Writes a signal: BYD reads from X and takes commands on X_SET. True when the car accepted it. */
    fun write(group: String, field: String, value: Int): Boolean {
        val i = id(group, field) ?: return false
        val r = runCatching { setInt?.invoke(manager, 0, i, value) as? Int }.getOrNull()
        Log.i(TAG, "write $field=$value -> $r")
        return r == 0
    }

    /** How far each side window is open, 0 shut to 100 fully down (fl, fr, rl, rr), null when not reported. */
    fun windowPercent(i: Int): Int? = read("Bodywork", WINDOW_PERCENT[i])?.takeIf { it in 0..100 }?.let { if (it >= 95) 100 else it }

    /** The car's window controls are on this car. */
    val hasWindows: Boolean get() = WINDOW_CTRL.all { id("Bodywork", it) != null }

    /**
     * One window ([i] 0..3) or all four (null): [cmd] 1 open, 2 close, 3 stop, 4 half, 5 vent. All four go in one
     * batch, the way BYD's own "all windows" does it (single writes sent back to back are dropped by the car).
     */
    fun window(i: Int?, cmd: Int): Boolean {
        if (i != null) return write("Bodywork", WINDOW_CTRL[i], cmd)
        val ids = WINDOW_CTRL.map { id("Bodywork", it) ?: return false }.toIntArray()
        val batch = runCatching { setIntArray?.invoke(manager, 0, ids, IntArray(4) { cmd }) as? Int }.getOrNull()
        Log.i(TAG, "all windows $cmd -> $batch")
        if (batch == 0) return true
        var ok = true
        for (k in 0..3) { if (k > 0) Thread.sleep(400); ok = write("Bodywork", WINDOW_CTRL[k], cmd) && ok }
        return ok
    }

    // ---- comfort and body: each one only when this car answers for it ----

    /** Controls this car has answered for at least once (the screen shows only these). */
    val supported: MutableSet<Ctl> = java.util.Collections.synchronizedSet(mutableSetOf())

    private fun seatField(c: Ctl) = when (c) {
        Ctl.SEAT_HEAT_DRIVER -> "SET_DRIVER_SEAT_HEATING_STATE"; Ctl.SEAT_HEAT_PASS -> "SET_PASSENGER_SEAT_HEATING_STATE"
        Ctl.SEAT_VENT_DRIVER -> "SET_DRIVER_SEAT_VENTILATING_STATE"; else -> "SET_PASSENGER_SEAT_VENTILATING_STATE"
    }
    private val seats = listOf(Ctl.SEAT_HEAT_DRIVER, Ctl.SEAT_HEAT_PASS, Ctl.SEAT_VENT_DRIVER, Ctl.SEAT_VENT_PASS)

    /** What the roof has: 1 glass and blind, 2 blind only, 3 glass (anti-pinch); null none or not said. */
    private var roofFound: Int? = null
    // asked again until the car answers: it may not be awake yet when OpenDrive starts
    private val roof: Int? get() = roofFound ?: read("Bodywork", "BODYWORK_MOON_ROOF_CONFIG")?.also { roofFound = it; Log.i(TAG, "roof config: $it") }
    private val hasSunroof get() = roof == 1 || roof == 3
    private val hasShade get() = roof == 1 || roof == 2

    /** The mirror state signal (1 folded, 2 unfolded), found by name in whichever group this car keeps it. */
    private val mirrorSignals: List<Pair<String, String>> by lazy {
        val found = runCatching {
            Class.forName("android.hardware.bydauto.BYDAutoFeatureIds").declaredClasses.flatMap { g ->
                g.fields.filter { f -> f.name.contains("MIRROR") && f.name.endsWith("STATE") && !f.name.contains("MOVING") && f.name.contains("REAR") }
                    .map { f -> g.simpleName to f.name }
            }
        }.getOrDefault(emptyList())
        Log.i(TAG, "mirror signals: ${found.joinToString { it.second }.ifEmpty { "none" }}")
        found
    }
    private var mirrorFound: Pair<String, String>? = null
    private val mirrorState: Pair<String, String>?
        get() = mirrorFound ?: mirrorSignals.firstOrNull { read(it.first, it.second) in 1..2 }?.also { mirrorFound = it }
    /** Power folding fitted: a mirror-fold config that reads 0 means no (only when the car has such a config). */
    private val mirrorFoldFitted: Boolean by lazy {
        val cfg = runCatching {
            Class.forName("android.hardware.bydauto.BYDAutoFeatureIds").declaredClasses.flatMap { g ->
                g.fields.filter { f -> f.name.contains("MIRROR") && f.name.contains("FOLD") && (f.name.contains("CONFIG") || f.name.contains("HAS")) }.map { f -> g.simpleName to f.name }
            }
        }.getOrDefault(emptyList()).mapNotNull { read(it.first, it.second) }
        Log.i(TAG, "mirror fold config: $cfg")
        cfg.isEmpty() || cfg.any { it > 0 }
    }

    /** Reads every comfort and body value this car gives, into [out]. */
    fun readComfort(out: MutableMap<Ctl, Int>) {
        for (c in seats) read("Setting", seatField(c))?.takeIf { it in 1..4 }?.let { out[c] = (it - 1).coerceIn(0, 2); supported += c }
        read("Setting", "SET_AUTO_STEER_WHEEL_HEATING_GEAR")?.takeIf { it in 0..5 }?.let { out[Ctl.WHEEL_HEAT] = if (it > 0) 1 else 0; supported += Ctl.WHEEL_HEAT }
        if (hasSunroof) read("Bodywork", "BODYWORK_MOON_ROOF_OPEN_PERCENT")?.takeIf { it in 0..100 }?.let { out[Ctl.SUNROOF] = it; supported += Ctl.SUNROOF }
        if (hasShade) read("Bodywork", "BODYWORK_SUNSHADE_PANEL_PERCENT")?.takeIf { it in 0..100 }?.let { out[Ctl.SUNSHADE] = it; supported += Ctl.SUNSHADE }
        if (mirrorFoldFitted) mirrorState?.let { (g, f) -> read(g, f)?.takeIf { it in 1..2 }?.let { out[Ctl.MIRROR_FOLD] = if (it == 1) 1 else 0; supported += Ctl.MIRROR_FOLD } }
    }

    /** Sends a comfort or body command. False when this car has no such control. */
    fun set(c: Ctl, value: Int): Boolean = when (c) {
        in seats -> write("Setting", seatField(c) + "_SET", value.coerceIn(0, 2) + 1)
        Ctl.WHEEL_HEAT -> write("Setting", "SET_AUTO_STEER_WHEEL_HEATING_GEAR_SET", if (value > 0) 1 else 0)
        // the glass will not take 1..20 %: the smallest opening is 21; 254 stops it where it is
        Ctl.SUNROOF -> hasSunroof && write("Bodywork", "BODYWORK_MOON_ROOF_OPEN_PERCENT_SET",
            when { value == ROOF_STOP -> ROOF_STOP; value <= 0 -> 0; else -> value.coerceIn(21, 100) })
        Ctl.SUNSHADE -> hasShade && write("Bodywork", "BODYWORK_SUNSHADE_PANEL_PERCENT_SET", if (value == ROOF_STOP) ROOF_STOP else value.coerceIn(0, 100))
        // 1 fold, 2 unfold
        Ctl.MIRROR_FOLD -> write("Setting", "SET_OUTSIDE_REARVIEW_MIRROR_FOLD_SET", if (value > 0) 1 else 2)
        else -> false
    }

    /** The steering signal on this car: any field named with STEER and ANGLE, found once. */
    private val steerField: Pair<String, Int>? by lazy {
        val found = runCatching {
            Class.forName("android.hardware.bydauto.BYDAutoFeatureIds").declaredClasses.flatMap { g ->
                g.fields.filter { f -> f.type == Int::class.javaPrimitiveType && f.name.contains("STEER") && f.name.contains("ANGLE") && !f.name.endsWith("_SET") }
                    .map { f -> "${g.simpleName}.${f.name}" to f.getInt(null) }
            }
        }.getOrDefault(emptyList())
        Log.i(TAG, "steering signals on this car: ${found.joinToString { it.first }.ifEmpty { "none" }}")
        // the plain wheel angle first, not a speed or a sensor's calibration
        found.sortedBy { (n, _) -> listOf("SPEED", "CALI", "VALID", "SENSOR", "RATE").count { it in n } }.firstOrNull()
    }

    /** Steering wheel angle in degrees (positive = left), or null when the car does not say. */
    fun steering(): Int? {
        val (name, id) = steerField ?: return null
        val raw = double(id)?.takeIf { it != 0.0 || int(id) == null } ?: int(id)?.toDouble() ?: return null
        var v = raw
        if (v > 32767 && v <= 65535) v -= 65536          // a signed 16-bit value read as unsigned
        if (kotlin.math.abs(v) > 900) v /= 10            // tenths of a degree
        if (kotlin.math.abs(v) > 900) return null
        if (logged++ < 3) Log.i(TAG, "steering $name raw=$raw -> ${v.toInt()}")
        return Math.round(v).toInt()
    }
    private var logged = 0

    /** The indicators: bit 1 left, bit 2 right (both = hazards), or null when the car does not say. */
    fun turnSignals(): Int? {
        read("Light", "LIGHT_TURN_SIGNAL_LIGHT")?.let { raw ->
            // measured on a DiLink car: 1 nothing, 2 left lamp lit, 4 right lamp lit
            return (if (raw and 2 != 0) 1 else 0) or (if (raw and 4 != 0) 2 else 0)
        }
        val l = read("Light", "LIGHT_LEFT_TURN_SIGNAL_LIGHT")
        val r = read("Light", "LIGHT_RIGHT_TURN_SIGNAL_LIGHT")
        if (l == null && r == null) return null
        return (if ((l ?: 0) > 0) 1 else 0) or (if ((r ?: 0) > 0) 2 else 0)
    }

    companion object {
        private const val TAG = "OpenDriveCar"
        private const val UNAVAILABLE = 65535
        private const val NOT_FITTED = 65534
        /** Stops the sunroof or blind where it is. */
        const val ROOF_STOP = 254
        private val WINDOW_PERCENT = listOf("BODYWORK_WINDOW_LEFT_FRONT_PERCENT", "BODYWORK_WINDOW_RIGHT_FRONT_PERCENT", "BODYWORK_WINDOW_LEFT_REAR_PERCENT", "BODYWORK_WINDOW_RIGHT_REAR_PERCENT")
        private val WINDOW_CTRL = listOf("BODYWORK_LF_WINDOW_CTRL_SET", "BODYWORK_RF_WINDOW_CTRL_SET", "BODYWORK_LR_WINDOW_CTRL_SET", "BODYWORK_RR_WINDOW_CTRL_SET")

        fun create(c: Context): BydBus? = runCatching {
            val cls = Class.forName("android.hardware.bydauto.BYDAutoDeviceManager")
            val m = cls.getMethod("getInstance", Context::class.java).invoke(null, c) ?: return@runCatching null
            val gi = cls.getMethod("getInt", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            val gd = runCatching { cls.getMethod("getDouble", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType) }.getOrNull()
            BydBus(m, gi, gd)
        }.onFailure { Log.i(TAG, "no BYD signal bus: ${it.cause ?: it}") }.getOrNull()
    }
}
