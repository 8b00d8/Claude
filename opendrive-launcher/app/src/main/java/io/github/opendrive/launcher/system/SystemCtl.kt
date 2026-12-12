package io.github.opendrive.launcher.system

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings

/**
 * Wi-Fi for OpenDrive's own Wi-Fi page.
 *
 * Android limits what apps may do: on Android 10 and later an app cannot switch Wi-Fi on or off,
 * and connecting goes through Android's "save this network?" confirmation (shown once per network).
 * On Android 9 and older everything happens inside OpenDrive.
 */
object Wifi {
    data class Net(val ssid: String, val level: Int, val secure: Boolean, val saved: Boolean)

    private fun wm(c: Context) = c.applicationContext.getSystemService(WifiManager::class.java)

    fun enabled(c: Context) = runCatching { wm(c).isWifiEnabled }.getOrDefault(false)

    /** Android 9 and older let apps switch Wi-Fi. */
    val canToggle get() = Build.VERSION.SDK_INT < 29

    @Suppress("DEPRECATION")
    fun setEnabled(c: Context, on: Boolean): Boolean = canToggle && runCatching { wm(c).setWifiEnabled(on) }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun connectedSsid(c: Context): String? = runCatching {
        wm(c).connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }
    }.getOrNull()

    /** Whether the head unit is on a Wi-Fi network at all (works even when Android hides its name). */
    fun isConnected(c: Context): Boolean = runCatching {
        val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
        cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun scan(c: Context) { runCatching { wm(c).startScan() } }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun results(c: Context): List<Net> = runCatching {
        val saved = savedSsids(c)
        wm(c).scanResults
            .mapNotNull { r -> ssidOf(r)?.let { it to r } }
            .groupBy({ it.first }, { it.second })
            .map { (ssid, list) ->
                val best = list.maxBy { it.level }
                Net(ssid, WifiManager.calculateSignalLevel(best.level, 4), isSecure(best), ssid in saved)
            }
            .sortedByDescending { it.level }
    }.getOrDefault(emptyList())

    @Suppress("DEPRECATION")
    private fun ssidOf(r: ScanResult): String? =
        (if (Build.VERSION.SDK_INT >= 33) r.wifiSsid?.toString()?.trim('"') else r.SSID)?.takeIf { it.isNotBlank() }

    private fun isSecure(r: ScanResult) = r.capabilities.let { "WPA" in it || "WEP" in it || "SAE" in it || "PSK" in it || "EAP" in it }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun savedSsids(c: Context): Set<String> =
        if (Build.VERSION.SDK_INT < 29) runCatching { wm(c).configuredNetworks.mapNotNull { it.SSID?.trim('"') }.toSet() }.getOrDefault(emptySet())
        else emptySet()

    /**
     * Connects to a network. Returns an Intent when Android needs to show its own one-tap
     * confirmation (Android 11+), otherwise null.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun connect(c: Context, ssid: String, password: String?): Intent? {
        val pw = password?.takeIf { it.isNotEmpty() }
        if (Build.VERSION.SDK_INT < 29) {
            val conf = WifiConfiguration().apply {
                SSID = "\"$ssid\""
                if (pw == null) allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE) else preSharedKey = "\"$pw\""
            }
            val m = wm(c)
            val id = m.configuredNetworks?.firstOrNull { it.SSID == "\"$ssid\"" }?.networkId ?: m.addNetwork(conf)
            m.disconnect(); m.enableNetwork(id, true); m.reconnect()
            return null
        }
        val sug = WifiNetworkSuggestion.Builder().setSsid(ssid).apply { if (pw != null) setWpa2Passphrase(pw) }.build()
        if (Build.VERSION.SDK_INT >= 30) {
            return Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
                .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(sug))
        }
        runCatching { wm(c).addNetworkSuggestions(listOf(sug)) }
        return null
    }
}

/** Bluetooth for OpenDrive's own Bluetooth page. */
object Bt {
    data class Dev(val address: String, val name: String, val paired: Boolean, val connected: Boolean)

    fun adapter(c: Context): BluetoothAdapter? = c.getSystemService(BluetoothManager::class.java)?.adapter

    fun enabled(c: Context) = runCatching { adapter(c)?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun paired(c: Context): List<Dev> = runCatching {
        adapter(c)?.bondedDevices.orEmpty().map { d ->
            Dev(d.address, d.name ?: d.address, true, isConnected(d))
        }.sortedByDescending { it.connected }
    }.getOrDefault(emptyList())

    fun isConnected(d: BluetoothDevice): Boolean =
        runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun startScan(c: Context) { runCatching { adapter(c)?.let { if (it.isDiscovering) it.cancelDiscovery(); it.startDiscovery() } } }

    @SuppressLint("MissingPermission")
    fun stopScan(c: Context) { runCatching { adapter(c)?.cancelDiscovery() } }

    @SuppressLint("MissingPermission")
    fun pair(c: Context, address: String) {
        runCatching { adapter(c)?.cancelDiscovery(); adapter(c)?.getRemoteDevice(address)?.createBond() }
    }

    fun unpair(c: Context, address: String) {
        runCatching {
            val d = adapter(c)?.getRemoteDevice(address) ?: return
            d.javaClass.getMethod("removeBond").invoke(d)
        }
    }

    /** Android 13+ no longer lets apps switch Bluetooth directly; this asks with a small dialog. */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun setEnabled(c: Context, on: Boolean): Intent? {
        if (Build.VERSION.SDK_INT < 33) {
            runCatching { if (on) adapter(c)?.enable() else adapter(c)?.disable() }
            return null
        }
        return if (on) Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE) else null
    }
}

/** Volumes and screen brightness for the Sound & display page. */
object Sound {
    data class Stream(val type: Int, val label: Int)

    fun am(c: Context) = c.getSystemService(AudioManager::class.java)

    fun get(c: Context, stream: Int) = runCatching { am(c).getStreamVolume(stream) }.getOrDefault(0)
    fun max(c: Context, stream: Int) = runCatching { am(c).getStreamMaxVolume(stream) }.getOrDefault(15).coerceAtLeast(1)
    fun set(c: Context, stream: Int, v: Int) {
        runCatching { am(c).setStreamVolume(stream, v.coerceIn(0, max(c, stream)), AudioManager.FLAG_PLAY_SOUND) }
    }
}

object Display {
    /** Changing system brightness needs Android's "modify system settings" permission, given once. */
    fun canWrite(c: Context) = Settings.System.canWrite(c)

    fun brightness(c: Context): Int = runCatching { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
    fun setBrightness(c: Context, v: Int) {
        runCatching {
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v.coerceIn(5, 255))
        }
    }

    fun auto(c: Context): Boolean = runCatching {
        Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)
    fun setAuto(c: Context, on: Boolean) {
        runCatching {
            Settings.System.putInt(
                c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
        }
    }
}
