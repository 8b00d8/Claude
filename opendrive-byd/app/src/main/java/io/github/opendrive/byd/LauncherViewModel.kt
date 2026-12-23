package io.github.opendrive.byd

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.opendrive.byd.apps.AppRepository
import io.github.opendrive.byd.byd.DoorArt
import io.github.opendrive.byd.media.MediaRepository
import io.github.opendrive.byd.vehicle.VehicleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val vehicle = VehicleRepository.shared(app)
    /** The car as the screen shows it: at most about once a second, so the screen is not redrawn twice a second while driving. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val car: kotlinx.coroutines.flow.StateFlow<io.github.opendrive.byd.vehicle.VehicleState> = vehicle.state
        .sample(800)
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(2_000), vehicle.state.value)
    val apps = AppRepository(app, prefs)
    val media = MediaRepository(app)
    /** Name of the phone connected to the car's Bluetooth. */
    val phoneName = MutableStateFlow<String?>(null)
    /** Wi-Fi and mobile signal for the status icons at the top (the car's own bar is hidden). */
    val net = MutableStateFlow(io.github.opendrive.byd.ui.Net())
    /** The weather where the car is, from the internet (null until first fetched). */
    val weather = MutableStateFlow<io.github.opendrive.byd.weather.Weather?>(null)
    private var weatherAt = 0L
    /** Door pictures found in the car's own BYD apps (null while still looking). */
    val doorArt = MutableStateFlow<DoorArt?>(null)
    private var phoneJob: Job? = null

    init {
        reloadApps()
    }

    private var doorArtAsked = false
    /** Looks for the car's door pictures, once, and only when they may be shown (it reads through every BYD app). */
    fun findDoorArt() {
        if (doorArtAsked) return
        doorArtAsked = true
        viewModelScope.launch(Dispatchers.IO) { doorArt.value = DoorArt.find(getApplication()) }
    }

    fun reloadApps() {
        viewModelScope.launch { apps.load() }
    }

    /** The screen is up and reading the car. The background service counts on every start having exactly one stop. */
    private var reading = false

    fun onResume() {
        if (!reading) { reading = true; vehicle.start() }
        media.start()
        phoneJob?.cancel()
        phoneJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                phoneName.value = connectedPhone()
                net.value = readNet()
                // every 20 minutes (every minute until the first answer)
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - weatherAt > (if (weather.value == null) 60_000L else 20 * 60_000L) || weatherAt == 0L) {
                    weatherAt = now
                    launch {
                        io.github.opendrive.byd.weather.Weather.fetch(getApplication())?.let {
                            weather.value = it
                            android.util.Log.i("OpenDriveWeather", "${it.tempC}° ${it.words} at ${it.place}")
                        }
                    }
                }
                delay(10_000)
            }
        }
    }

    fun onPause() {
        if (reading) { reading = false; vehicle.stop() }
        media.pause()
        phoneJob?.cancel()
    }

    fun setDataMode(mode: Prefs.DataMode) {
        prefs.dataMode = mode
        viewModelScope.launch(Dispatchers.Default) { vehicle.reloadSource() }
    }

    @SuppressLint("MissingPermission")
    private fun readNet(): io.github.opendrive.byd.ui.Net {
        val c = getApplication<Application>()
        val wifi = runCatching {
            val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val wm = c.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            @Suppress("DEPRECATION")
            when {
                wm?.isWifiEnabled != true -> null
                caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ->
                    android.net.wifi.WifiManager.calculateSignalLevel(wm.connectionInfo.rssi, 5).coerceIn(1, 4)
                else -> 0 // on, not connected
            }
        }.getOrNull()
        val cell = runCatching {
            val tm = c.getSystemService(android.telephony.TelephonyManager::class.java)
            if (tm == null || tm.simState != android.telephony.TelephonyManager.SIM_STATE_READY) null
            else if (Build.VERSION.SDK_INT >= 28) tm.signalStrength?.level?.coerceIn(0, 4) else null
        }.getOrNull()
        return io.github.opendrive.byd.ui.Net(wifi, cell)
    }

    @SuppressLint("MissingPermission")
    private fun connectedPhone(): String? = runCatching {
        val c = getApplication<Application>()
        c.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices?.firstOrNull { d ->
            runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
        }?.name
    }.getOrNull()

    override fun onCleared() {
        onPause()
        media.stop()
    }
}
