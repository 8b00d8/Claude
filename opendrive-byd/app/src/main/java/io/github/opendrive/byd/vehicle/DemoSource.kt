package io.github.opendrive.byd.vehicle

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Simulated drive so the launcher can be tried on a phone, tablet or emulator. */
class DemoSource : VehicleSource {
    override val kind = VehicleState.Source.DEMO

    private val start = System.currentTimeMillis()
    private var battery = 78f
    private var climate = ClimateState(
        on = true, driverTempC = 22f, passengerTempC = 22f,
        fanLevel = 3, compressorOn = true, recirculation = false, windMode = 2, insideTempC = 24f,
    )

    private val values = HashMap<Ctl, Int>().apply {
        Ctl.windows.forEach { put(it, 0) }
        put(Ctl.SUNROOF, 0); put(Ctl.SUNSHADE, 100)
        put(Ctl.LOCK, 1); put(Ctl.TRUNK, 0); put(Ctl.MIRROR_FOLD, 0)
        Ctl.doors.forEach { put(it, 0) }; put(Ctl.HOOD, 0)
        put(Ctl.SEAT_HEAT_DRIVER, 0); put(Ctl.SEAT_HEAT_PASS, 0)
        put(Ctl.SEAT_VENT_DRIVER, 2); put(Ctl.SEAT_VENT_PASS, 0)
        put(Ctl.WHEEL_HEAT, 0); put(Ctl.DEFROST_FRONT, 0); put(Ctl.DEFROST_REAR, 0); put(Ctl.AC_AUTO, 1)
        put(Ctl.ENERGY_MODE, 0); put(Ctl.DRIVE_MODE, 1); put(Ctl.REGEN, 0)
        put(Ctl.HEADLIGHTS, 0); put(Ctl.INSIDE_TEMP, 24); put(Ctl.VOLTAGE_12V, 14)
        put(Ctl.CONSUMPTION, 138); put(Ctl.CHARGING, 0); put(Ctl.CHARGE_POWER, 0); put(Ctl.ENGINE_RPM, 0)
        put(Ctl.CHARGE_LIMIT, 90); put(Ctl.DISCHARGE, 0); put(Ctl.CHARGE_PORT, 0)
        put(Ctl.AMBIENT, 1); put(Ctl.AMBIENT_LEVEL, 6); put(Ctl.AMBIENT_COLOR, 2)
        put(Ctl.FOLLOW_HOME, 1); put(Ctl.MIRROR_AUTO_FOLD, 1); put(Ctl.AUTO_LOCK, 1)
    }

    override fun window(index: Int?, cmd: Int): Boolean {
        val to = when (cmd) { WindowCmd.OPEN -> 100; WindowCmd.CLOSE -> 0; WindowCmd.HALF -> 50; WindowCmd.VENT -> 10; else -> return true }
        synchronized(values) { (if (index == null) Ctl.windows else listOf(Ctl.windows[index])).forEach { values[it] = to } }
        return true
    }

    override fun set(ctl: Ctl, value: Int): Boolean {
        if (ctl.readOnly) return false
        synchronized(values) { values[ctl] = value.coerceIn(0, ctl.max) }
        return true
    }

    override fun read(): VehicleState {
        val t = (System.currentTimeMillis() - start) / 1000.0
        val speed = if (charging) 0f else max(0.0, 55 + 40 * sin(t / 9) + 12 * sin(t / 2.3)).toFloat()
        battery = if (charging) min(90f, battery + .02f) else max(5f, battery - speed / 900_000f * 500f)
        return VehicleState(
            source = kind,
            speedKmh = speed,
            gear = if (speed < 1f) "P" else "D",
            batteryPct = battery,
            evRangeKm = (battery * 1.25f).toInt(),
            fuelPct = 64f,
            fuelRangeKm = 610,
            odometerKm = 12_480 + (t / 30).toInt(),
            outsideTempC = 33f,
            tyresKpa = listOf(250f, 252f, 248f, 251f),
            climate = climate,
            values = synchronized(values) {
                // a winding road: the wheel turns, and the indicator blinks before each bend
                val steer = (38 * sin(t / 3.1) * sin(t / 11)).toInt()
                values[Ctl.STEERING] = steer
                values[Ctl.TURN_LEFT] = if (steer > 22) 1 else 0
                values[Ctl.TURN_RIGHT] = if (steer < -22) 1 else 0
                values[Ctl.CHARGING] = if (charging) 1 else 0
                values[Ctl.CHARGE_POWER] = if (charging) 18 else 0
                values[Ctl.ENGINE_RPM] = if (speed > 78) (1400 + speed * 12).toInt() else 0 // like a DM-i: the engine helps at speed
                HashMap(values)
            },
            writable = Ctl.entries.filter { !it.readOnly }.toSet(), windowControl = true, radar = listOf(1, 1, 2, 3, 1, 1, 1, 1),
        )
    }

    override fun setClimatePower(on: Boolean) { climate = climate.copy(on = on) }
    override fun setTemperature(driver: Boolean, celsius: Float) {
        val c = min(32f, max(17f, celsius))
        climate = if (driver) climate.copy(driverTempC = c) else climate.copy(passengerTempC = c)
    }
    override fun setFanLevel(level: Int) { climate = climate.copy(fanLevel = level.coerceIn(0, climate.fanMax)) }
    override fun setCompressor(on: Boolean) { climate = climate.copy(compressorOn = on) }
    override fun setRecirculation(on: Boolean) { climate = climate.copy(recirculation = on) }
    override fun setWindMode(mode: Int) { climate = climate.copy(windMode = mode) }

    companion object {
        /** The automatic test: the demo car is plugged in. */
        @Volatile var charging = false
    }
}
