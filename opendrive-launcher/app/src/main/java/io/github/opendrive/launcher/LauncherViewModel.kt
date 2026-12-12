package io.github.opendrive.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.opendrive.launcher.apps.AppRepository
import io.github.opendrive.launcher.media.MediaRepository
import io.github.opendrive.launcher.phone.CarBluetooth
import io.github.opendrive.launcher.vehicle.VehicleRepository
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
    val carPhone = MutableStateFlow<CarBluetooth.Phone?>(null)
    private var phoneJob: Job? = null

    init {
        reloadApps()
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
                carPhone.value = CarBluetooth.connectedPhone(getApplication())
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

    override fun onCleared() {
        vehicle.stop()
        media.stop()
    }
}
