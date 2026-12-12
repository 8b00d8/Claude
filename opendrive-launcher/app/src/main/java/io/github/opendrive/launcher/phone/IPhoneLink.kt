package io.github.opendrive.launcher.phone

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import java.util.UUID

/**
 * Direct link to an iPhone over Bluetooth Low Energy, using Apple's published Notification
 * Center Service (ANCS) - the same open protocol smartwatches use. Once the iPhone pairs with
 * "OpenDrive" (iPhone Settings -> Bluetooth) and allows notifications, every message, call and
 * alert on the phone appears on the car screen, and calls can be answered or declined.
 *
 * Needs Android 12+ on the head unit (for the advertisement iOS looks for) and a Bluetooth chip
 * that can advertise. Everything fails quietly and shows a status instead.
 */
@SuppressLint("MissingPermission")
object IPhoneLink {

    enum class Status { OFF, NO_PERMISSION, UNSUPPORTED, BLUETOOTH_OFF, WAITING, CONNECTING, CONNECTED }

    private val _status = MutableStateFlow(Status.OFF)
    val status: StateFlow<Status> = _status
    private val _phoneName = MutableStateFlow<String?>(null)
    val phoneName: StateFlow<String?> = _phoneName

    private val ANCS = UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0")
    private val NOTIFICATION_SOURCE = UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
    private val CONTROL_POINT = UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")
    private val DATA_SOURCE = UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
    private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private const val TAG = "IPhoneLink"

    private val main = Handler(Looper.getMainLooper())
    private var ctx: Context? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var server: BluetoothGattServer? = null
    private var gatt: BluetoothGatt? = null
    private var cp: BluetoothGattCharacteristic? = null
    private val ops = ArrayDeque<() -> Boolean>()
    private var busy = false
    private val pending = ArrayDeque<Int>() // notification UIDs waiting for their text
    private val categories = HashMap<Int, Int>()
    private val flags = HashMap<Int, Int>()
    private val buffer = ByteArrayOutputStream()

    fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE) else emptyArray()

    fun hasPermissions(c: Context) = permissions().all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun start(context: Context) {
        val c = context.applicationContext
        if (ctx != null && _status.value >= Status.WAITING) return
        ctx = c
        try {
            if (Build.VERSION.SDK_INT < 31) { _status.value = Status.UNSUPPORTED; return }
            if (!hasPermissions(c)) { _status.value = Status.NO_PERMISSION; return }
            val bm = c.getSystemService(BluetoothManager::class.java)
            val adapter = bm?.adapter
            if (adapter == null) { _status.value = Status.UNSUPPORTED; return }
            if (!adapter.isEnabled) { _status.value = Status.BLUETOOTH_OFF; return }
            val adv = adapter.bluetoothLeAdvertiser
            if (adv == null) { _status.value = Status.UNSUPPORTED; return }

            // iOS only lists accessories that are connectable and ask ("solicit") for ANCS.
            server = bm.openGattServer(c, serverCallback)
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(true).setTimeout(0).build()
            val data = AdvertiseData.Builder().addServiceSolicitationUuid(ParcelUuid(ANCS)).build()
            val scan = AdvertiseData.Builder().setIncludeDeviceName(true).build()
            adv.startAdvertising(settings, data, scan, advertiseCallback)
            advertiser = adv
            _status.value = Status.WAITING
            ContextCompat.registerReceiver(c, bondReceiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)

            // Reconnect straight away to an iPhone that already paired with us.
            adapter.bondedDevices
                ?.firstOrNull { it.type != BluetoothDevice.DEVICE_TYPE_CLASSIC && looksLikeIPhone(it) }
                ?.let { connect(it) }
        } catch (t: Throwable) {
            Log.w(TAG, "start failed", t)
            _status.value = Status.UNSUPPORTED
        }
    }

    fun stop() {
        val c = ctx ?: return
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        runCatching { gatt?.disconnect(); gatt?.close() }
        runCatching { server?.close() }
        runCatching { c.unregisterReceiver(bondReceiver) }
        advertiser = null; gatt = null; server = null; cp = null
        ops.clear(); busy = false
        ctx = null
        _status.value = Status.OFF
        _phoneName.value = null
    }

    private fun looksLikeIPhone(d: BluetoothDevice) =
        runCatching { d.name?.contains("iPhone", true) == true }.getOrDefault(false)

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            Log.w(TAG, "advertise failed $errorCode")
            if (_status.value == Status.WAITING) _status.value = Status.UNSUPPORTED
        }
    }

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && gatt == null) main.post { connect(device) }
        }
    }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val state = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)
            val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
                i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            // After pairing, look for ANCS again: iOS only shows it to paired accessories.
            if (state == BluetoothDevice.BOND_BONDED && dev != null && dev.address == gatt?.device?.address) {
                main.postDelayed({ gatt?.discoverServices() }, 600)
            }
        }
    }

    private fun connect(device: BluetoothDevice) {
        val c = ctx ?: return
        _status.value = Status.CONNECTING
        _phoneName.value = runCatching { device.name }.getOrNull()
        gatt = device.connectGatt(c, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                main.post { g.discoverServices() }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                main.post {
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
                    cp = null; ops.clear(); busy = false
                    if (ctx != null) _status.value = Status.WAITING
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val svc = g.getService(ANCS)
            if (svc == null) {
                // Not paired yet: asking for a bond makes the iPhone show its pairing prompt.
                main.post { runCatching { if (g.device.bondState == BluetoothDevice.BOND_NONE) g.device.createBond() } }
                return
            }
            val ns = svc.getCharacteristic(NOTIFICATION_SOURCE) ?: return
            val ds = svc.getCharacteristic(DATA_SOURCE) ?: return
            cp = svc.getCharacteristic(CONTROL_POINT)
            main.post {
                // ANCS wants the Data Source subscribed before the Notification Source.
                enqueue { subscribe(g, ds) }
                enqueue { subscribe(g, ns) }
                _phoneName.value = runCatching { g.device.name }.getOrNull() ?: _phoneName.value
                _status.value = Status.CONNECTED
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post { if (status != BluetoothGatt.GATT_SUCCESS) Log.w(TAG, "cccd write $status"); next() }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            main.post { next() }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            val copy = value.copyOf()
            main.post { onData(c.uuid, copy) }
        }

        @Deprecated("Android 12 and older")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION") val v = c.value?.copyOf() ?: return
            main.post { onData(c.uuid, v) }
        }
    }

    // ---- one GATT operation at a time ----

    private fun enqueue(op: () -> Boolean) { ops.add(op); if (!busy) next() }

    private fun next() {
        busy = false
        while (ops.isNotEmpty()) {
            val op = ops.poll() ?: break
            if (runCatching(op).getOrDefault(false)) { busy = true; return }
        }
    }

    private fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(CCCD) ?: return false
        val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothGatt.GATT_SUCCESS
        else @Suppress("DEPRECATION") run { d.value = v; g.writeDescriptor(d) }
    }

    private fun writeCp(bytes: ByteArray): Boolean {
        val g = gatt ?: return false
        val c = cp ?: return false
        return if (Build.VERSION.SDK_INT >= 33)
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
        else @Suppress("DEPRECATION") run {
            c.value = bytes; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; g.writeCharacteristic(c)
        }
    }

    // ---- ANCS protocol ----

    private fun le32(b: ByteArray, o: Int) =
        (b[o].toInt() and 255) or ((b[o + 1].toInt() and 255) shl 8) or ((b[o + 2].toInt() and 255) shl 16) or ((b[o + 3].toInt() and 255) shl 24)

    private fun uidBytes(uid: Int) = byteArrayOf(uid.toByte(), (uid shr 8).toByte(), (uid shr 16).toByte(), (uid shr 24).toByte())

    private fun onData(uuid: UUID, v: ByteArray) {
        when (uuid) {
            NOTIFICATION_SOURCE -> if (v.size >= 8) {
                val event = v[0].toInt(); val flag = v[1].toInt(); val cat = v[2].toInt(); val uid = le32(v, 4)
                if (event == 2) { NoticeHub.remove("i:$uid"); return }
                categories[uid] = cat; flags[uid] = flag
                pending.add(uid)
                // Get Notification Attributes: app id, title (64), message (240)
                val cmd = byteArrayOf(0) + uidBytes(uid) + byteArrayOf(0, 1, 64, 0, 3, 240.toByte(), 0)
                enqueue { writeCp(cmd) }
            }
            DATA_SOURCE -> { buffer.write(v); parse() }
        }
    }

    /** Data Source replies can span several packets; parse once all three attributes are in. */
    private fun parse() {
        val b = buffer.toByteArray()
        if (b.size < 5 || b[0].toInt() != 0) { buffer.reset(); return }
        val uid = le32(b, 1)
        var i = 5
        val attrs = HashMap<Int, String>()
        while (attrs.size < 3) {
            if (i + 3 > b.size) return // wait for more
            val id = b[i].toInt() and 255
            val len = (b[i + 1].toInt() and 255) or ((b[i + 2].toInt() and 255) shl 8)
            if (i + 3 + len > b.size) return
            attrs[id] = String(b, i + 3, len, Charsets.UTF_8)
            i += 3 + len
        }
        buffer.reset()
        pending.remove(uid)
        val app = attrs[0].orEmpty()
        val cat = categories[uid] ?: 0
        val flag = flags[uid] ?: 0
        val call = cat == 1 // IncomingCall
        val actions = buildList {
            if (flag and 0x08 != 0) add(NoticeAction(if (call) "Answer" else "OK") { perform(uid, 0) })
            if (flag and 0x10 != 0) add(NoticeAction(if (call) "Decline" else "Clear") { perform(uid, 1) })
        }
        NoticeHub.post(
            Notice(
                id = "i:$uid", source = Notice.Source.IPHONE, app = app, appName = appName(app),
                title = attrs[1].orEmpty(), text = attrs[3].orEmpty(), time = System.currentTimeMillis(),
                call = call, actions = actions,
                dismiss = if (flag and 0x10 != 0 && !call) ({ perform(uid, 1) }) else null,
            ),
            banner = flag and 0x04 == 0, // no banner for notifications that were already there
        )
    }

    /** Perform Notification Action: 0 = positive (answer), 1 = negative (decline / clear). */
    private fun perform(uid: Int, action: Int) {
        main.post { enqueue { writeCp(byteArrayOf(2) + uidBytes(uid) + byteArrayOf(action.toByte())) } }
    }

    fun appName(bundle: String): String = when (bundle) {
        "com.apple.MobileSMS" -> "Messages"
        "com.apple.mobilephone" -> "Phone"
        "com.apple.facetime" -> "FaceTime"
        "com.apple.mobilemail" -> "Mail"
        "com.apple.mobilecal" -> "Calendar"
        "com.apple.reminders" -> "Reminders"
        "net.whatsapp.WhatsApp" -> "WhatsApp"
        "jp.naver.line" -> "LINE"
        "com.facebook.Messenger" -> "Messenger"
        "ph.telegra.Telegraph" -> "Telegram"
        "com.burbn.instagram" -> "Instagram"
        "com.google.Gmail" -> "Gmail"
        else -> bundle.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifEmpty { "iPhone" }
    }
}

/** The phone the car's own Bluetooth is connected to (for calls and music), with its battery level. */
object CarBluetooth {
    data class Phone(val name: String, val battery: Int?)

    @SuppressLint("MissingPermission")
    fun connectedPhone(c: Context): Phone? = try {
        if (Build.VERSION.SDK_INT >= 31 &&
            c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) null
        else {
            val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter
            adapter?.bondedDevices?.firstOrNull { d ->
                runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
            }?.let { d ->
                val level = runCatching { d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int }.getOrNull()
                Phone(d.name ?: "Phone", level?.takeIf { it in 0..100 })
            }
        }
    } catch (_: Throwable) {
        null
    }
}
