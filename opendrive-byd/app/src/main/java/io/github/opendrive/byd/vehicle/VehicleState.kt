package io.github.opendrive.byd.vehicle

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
    /** The drive so far (or the last one), counted by [TripTracker]. */
    val trip: Trip? = null,
    /** Body, comfort and drive values (windows, locks, seats...). Missing key = not readable. */
    val values: Map<Ctl, Int> = emptyMap(),
    /** Controls this car accepts commands for. */
    val writable: Set<Ctl> = emptySet(),
    /** The windows can be opened and closed from the screen. */
    val windowControl: Boolean = false,
    /** Parking sensors: 8 places, 1 clear, 2 green, 3 yellow, 4 red, 0 no reading; null when the car has none. */
    val radar: List<Int>? = null,
) {
    enum class Source { NONE, BYD, DEMO }

    val totalRangeKm: Int?
        get() = when {
            evRangeKm == null && fuelRangeKm == null -> null
            else -> (evRangeKm ?: 0) + (fuelRangeKm ?: 0)
        }

    val parked: Boolean get() = (speedKmh ?: 0f) < 1f && (gear == null || gear == "P" || gear == "N")

    operator fun get(c: Ctl): Int? = values[c]
    fun has(c: Ctl) = c in values || c in writable
}

data class ClimateState(
    val on: Boolean? = null,
    val driverTempC: Float? = null,
    val passengerTempC: Float? = null,
    val fanLevel: Int? = null,
    val fanMax: Int = 7,
    val compressorOn: Boolean? = null,
    val recirculation: Boolean? = null,
    /** Where the air goes, BYD numbering: 1 face, 2 face + feet, 3 feet, 4 feet + windscreen, 5 windscreen. */
    val windMode: Int? = null,
    /** Cabin temperature, when the car reports it. */
    val insideTempC: Float? = null,
)

/**
 * Every body, comfort and drive function the launcher can show or control.
 * [max] is the highest value: 1 for on/off, 3 for seat levels, 100 for percentages.
 * [moving] = false blocks the command while the car is moving.
 */
enum class Ctl(val max: Int, val moving: Boolean = true, val readOnly: Boolean = false) {
    WINDOW_FL(100), WINDOW_FR(100), WINDOW_RL(100), WINDOW_RR(100),
    SUNROOF(100), SUNSHADE(100),
    LOCK(1), TRUNK(1, moving = false), MIRROR_FOLD(1, moving = false),
    DOOR_FL(1, readOnly = true), DOOR_FR(1, readOnly = true), DOOR_RL(1, readOnly = true), DOOR_RR(1, readOnly = true),
    HOOD(1, readOnly = true),
    SEAT_HEAT_DRIVER(2), SEAT_HEAT_PASS(2), SEAT_VENT_DRIVER(2), SEAT_VENT_PASS(2),
    WHEEL_HEAT(1), DEFROST_FRONT(1), DEFROST_REAR(1), AC_AUTO(1),
    ENERGY_MODE(1), // 0 = EV, 1 = HEV
    DRIVE_MODE(2), // 0 = Eco, 1 = Normal, 2 = Sport
    REGEN(1), // 0 = Standard, 1 = High
    HEADLIGHTS(1, readOnly = true),
    INSIDE_TEMP(60, readOnly = true),
    VOLTAGE_12V(20, readOnly = true),
    CONSUMPTION(100, readOnly = true), // kWh per 100 km x10
    CHARGING(1, readOnly = true),
    CHARGE_POWER(400, readOnly = true), // kW
    ENGINE_RPM(9000, readOnly = true),
    /** Steering wheel angle in degrees, positive = turned left (when the car reports it). */
    STEERING(900, readOnly = true),
    TURN_LEFT(1, readOnly = true), TURN_RIGHT(1, readOnly = true),
    /** Power in kW: the engine's, and the electric motor's (negative while it recovers energy). */
    ENGINE_POWER(400, readOnly = true), MOTOR_POWER(400, readOnly = true),
    /** Minutes until the battery is charged, when the car works it out. */
    CHARGE_MINUTES(2000, readOnly = true),
    /** Rear parking sensors, left to right: distance in cm (0 = nothing detected). */
    RADAR_RL(255, readOnly = true), RADAR_RML(255, readOnly = true), RADAR_RMR(255, readOnly = true), RADAR_RR(255, readOnly = true),
    // energy & charging
    CHARGE_LIMIT(100), // % the battery charges to
    DISCHARGE(1, moving = false), // power devices from the car (V2L)
    CHARGE_PORT(1, moving = false), // charging flap open
    // lights & convenience (safety systems such as emergency braking are deliberately not here)
    AMBIENT(1), AMBIENT_LEVEL(10), AMBIENT_COLOR(7),
    FOLLOW_HOME(1), // headlights stay on for a while after locking
    MIRROR_AUTO_FOLD(1), // fold the mirrors when locking
    AUTO_LOCK(1), // lock the doors when driving off
    ;

    companion object {
        val windows = listOf(WINDOW_FL, WINDOW_FR, WINDOW_RL, WINDOW_RR)
        val doors = listOf(DOOR_FL, DOOR_FR, DOOR_RL, DOOR_RR)
        /** Everything that makes the door screen appear. */
        val openings = doors + listOf(TRUNK, HOOD)
        val radars = listOf(RADAR_RL, RADAR_RML, RADAR_RMR, RADAR_RR)
    }
}

/** Something that can read the car and send it commands. */
interface VehicleSource {
    val kind: VehicleState.Source
    fun read(): VehicleState

    fun setClimatePower(on: Boolean) {}
    fun setTemperature(driver: Boolean, celsius: Float) {}
    fun setFanLevel(level: Int) {}
    fun setCompressor(on: Boolean) {}
    fun setRecirculation(on: Boolean) {}
    fun setWindMode(mode: Int) {}

    /** Sends a body/comfort/drive command. Returns false if the car has no such function. */
    fun set(ctl: Ctl, value: Int): Boolean = false

    /** A window command: [index] 0 front left, 1 front right, 2 rear left, 3 rear right, null all; [cmd] see [WindowCmd]. */
    fun window(index: Int?, cmd: Int): Boolean = false
}

/** BYD's window commands. */
object WindowCmd { const val OPEN = 1; const val CLOSE = 2; const val STOP = 3; const val HALF = 4; const val VENT = 5 }
