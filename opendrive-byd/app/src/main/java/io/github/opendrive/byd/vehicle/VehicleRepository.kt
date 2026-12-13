package io.github.opendrive.byd.vehicle

import android.content.Context
import io.github.opendrive.byd.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Polls the active [VehicleSource] and publishes the latest [VehicleState]. */
class VehicleRepository(private val context: Context, private val prefs: Prefs) {

    private val _state = MutableStateFlow(VehicleState())
    val state: StateFlow<VehicleState> = _state.asStateFlow()

    @Volatile private var source: VehicleSource? = null
    private val commands = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var job: Job? = null

    fun reloadSource() {
        source = when (prefs.dataMode) {
            Prefs.DataMode.AUTO -> BydAutoSource.createIfAvailable(context) ?: DemoSource()
            Prefs.DataMode.BYD -> BydAutoSource.createIfAvailable(context)
            Prefs.DataMode.DEMO -> DemoSource()
        }
        refresh()
    }

    fun start(scope: CoroutineScope) {
        if (source == null) reloadSource()
        job?.cancel()
        job = scope.launch(Dispatchers.Default) {
            while (isActive) {
                refresh()
                delay(POLL_MS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun refresh() {
        val s = source
        _state.value = try {
            s?.read() ?: VehicleState()
        } catch (t: Throwable) {
            VehicleState()
        }
    }

    // ---- climate commands: optimistic update, then the next poll confirms ----

    private fun command(block: VehicleSource.() -> Unit, optimistic: (ClimateState) -> ClimateState) {
        val s = source ?: return
        _state.value = _state.value.copy(climate = optimistic(_state.value.climate))
        // one at a time and off the screen's thread: the car rejects commands sent too close together,
        // and a temperature change takes about a second
        commands.execute {
            try { s.block() } catch (_: Throwable) {}
            Thread.sleep(250)
        }
    }

    fun toggleClimate() {
        val on = !(state.value.climate.on ?: false)
        command({ setClimatePower(on) }) { it.copy(on = on) }
    }

    fun changeTemp(driver: Boolean, delta: Float) {
        val c = state.value.climate
        val cur = (if (driver) c.driverTempC else c.passengerTempC) ?: 22f
        val next = (cur + delta).coerceIn(17f, 32f)
        command({ setTemperature(driver, next) }) {
            if (driver) it.copy(driverTempC = next) else it.copy(passengerTempC = next)
        }
    }

    fun changeFan(delta: Int) {
        val c = state.value.climate
        val next = ((c.fanLevel ?: 0) + delta).coerceIn(1, c.fanMax)
        command({ setFanLevel(next) }) { it.copy(fanLevel = next) }
    }

    fun toggleCompressor() {
        val on = !(state.value.climate.compressorOn ?: false)
        command({ setCompressor(on) }) { it.copy(compressorOn = on) }
    }

    fun setWindMode(mode: Int) {
        command({ setWindMode(mode) }) { it.copy(windMode = mode) }
    }

    fun toggleRecirculation() {
        val on = !(state.value.climate.recirculation ?: false)
        command({ setRecirculation(on) }) { it.copy(recirculation = on) }
    }

    /**
     * Sends a body/comfort/drive command. Returns null on success, otherwise why it was refused.
     */
    fun set(ctl: Ctl, value: Int): Refusal? {
        val s = source ?: return Refusal.UNSUPPORTED
        val st = state.value
        if (ctl !in st.writable) return Refusal.UNSUPPORTED
        if (!ctl.moving && !st.parked) return Refusal.MOVING
        val v = value.coerceIn(0, ctl.max)
        _state.value = st.copy(values = st.values + (ctl to v))
        commands.execute { try { s.set(ctl, v) } catch (_: Throwable) {}; Thread.sleep(250) }
        return null
    }

    enum class Refusal { UNSUPPORTED, MOVING, FAILED }

    /** The BYD source, for the diagnostics screen (null in demo mode). */
    val byd: BydAutoSource? get() = source as? BydAutoSource

    companion object {
        const val POLL_MS = 500L
    }
}
