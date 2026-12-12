package io.github.opendrive.launcher.vehicle

/** A snapshot of everything the launcher shows about the car. Null means "unknown". */
data class VehicleState(
    val source: Source = Source.NONE,
    val speedKmh: Float? = null,
    val gear: String? = null,
    val batteryPct: Float? = null,
    val evRangeKm: Int? = null,
    val fuelPct: Float? = null,
    val fuelRangeKm: Int? = null,
    val odometerKm: Int? = null,
    val outsideTempC: Float? = null,
    val tyresKpa: List<Float?> = emptyList(), // FL, FR, RL, RR
    val climate: ClimateState = ClimateState(),
) {
    enum class Source { NONE, BYD, DEMO }

    val totalRangeKm: Int?
        get() = when {
            evRangeKm == null && fuelRangeKm == null -> null
            else -> (evRangeKm ?: 0) + (fuelRangeKm ?: 0)
        }
}

data class ClimateState(
    val on: Boolean? = null,
    val driverTempC: Float? = null,
    val passengerTempC: Float? = null,
    val fanLevel: Int? = null,
    val fanMax: Int = 7,
    val compressorOn: Boolean? = null,
    val recirculation: Boolean? = null,
)

/** Something that can read the car and (optionally) change the climate. */
interface VehicleSource {
    val kind: VehicleState.Source
    fun read(): VehicleState

    fun setClimatePower(on: Boolean) {}
    fun setTemperature(driver: Boolean, celsius: Float) {}
    fun setFanLevel(level: Int) {}
    fun setCompressor(on: Boolean) {}
    fun setRecirculation(on: Boolean) {}
}
