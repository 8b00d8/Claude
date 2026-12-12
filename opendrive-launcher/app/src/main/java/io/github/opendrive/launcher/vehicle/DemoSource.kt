package io.github.opendrive.launcher.vehicle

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
        fanLevel = 3, compressorOn = true, recirculation = false,
    )

    override fun read(): VehicleState {
        val t = (System.currentTimeMillis() - start) / 1000.0
        val speed = max(0.0, 55 + 40 * sin(t / 9) + 12 * sin(t / 2.3)).toFloat()
        battery = max(5f, battery - speed / 900_000f * 500f)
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
}
