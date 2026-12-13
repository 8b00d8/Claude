package io.github.opendrive.byd

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val vehicle = VehicleRepository(app, prefs)
    val apps = AppRepository(app, prefs)
    val media = MediaRepository(app)
    /** Name of the phone connected to the car's Bluetooth. */
    val phoneName = MutableStateFlow<String?>(null)
    /** Door pictures found in the car's own BYD apps (null while still looking). */
    val doorArt = MutableStateFlow<DoorArt?>(null)
    private var phoneJob: Job? = null

    init {
        reloadApps()
        viewModelScope.launch(Dispatchers.IO) { doorArt.value = DoorArt.find(app) }
    }

    fun reloadApps() {
        viewModelScope.launch { apps.load() }
    }

    fun onResume() {
        vehicle.start(viewModelScope)
        media.start()
        phoneJob?.cancel()
        phoneJob = viewModelScope.launch {
            while (isActive) {
                phoneName.value = connectedPhone()
                delay(10_000)
            }
        }
    }

    fun onPause() {
        vehicle.stop()
        phoneJob?.cancel()
    }

    fun setDataMode(mode: Prefs.DataMode) {
        prefs.dataMode = mode
        vehicle.reloadSource()
    }

    @SuppressLint("MissingPermission")
    private fun connectedPhone(): String? = runCatching {
        val c = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 31 &&
            c.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return null
        c.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices?.firstOrNull { d ->
            runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
        }?.name
    }.getOrNull()

    override fun onCleared() {
        vehicle.stop()
        media.stop()
    }
}
