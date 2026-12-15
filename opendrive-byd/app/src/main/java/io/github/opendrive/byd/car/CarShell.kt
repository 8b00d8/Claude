package io.github.opendrive.byd.car

import android.content.Context
import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher

/**
 * Talks to the car's own system shell, on the car itself: DiLink keeps its debugging connection
 * listening inside the head unit (127.0.0.1:5555), the same way other DiLink launchers use it.
 * The first time, the car asks "Allow USB debugging?" on its screen; with "Always allow" ticked it
 * never asks again. No computer and no cable are involved.
 *
 * With it OpenDrive can do what BYD's settings pages refuse: make OpenDrive Home the home app
 * (and again after the car wakes, when DiLink puts its own home back), allow widgets, music and
 * message access, and drawing over other apps.
 *
 * This is a small client for the standard ADB wire protocol (CNXN, AUTH, OPEN, WRTE, OKAY, CLSE),
 * written here so nothing depends on desktop Java libraries.
 */
object CarShell {
    private const val HOST = "127.0.0.1"

    /** The port the car's debugging connection listens on: the car says it, 5555 when it does not (as Dudu reads it). */
    val port: Int get() = PORT
    /** The last answer of [isOpen] (read on the main thread without connecting again). */
    @Volatile var isOpenNow = false
    private val PORT: Int get() = listOf("service.adb.tcp.port", "persist.adb.tcp.port").firstNotNullOfOrNull { key ->
        runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as String
        }.getOrNull()?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 }
    } ?: 5555

    /** Whether the car's connection is switched on at all: answers at once (nothing listening is refused straight away). */
    fun isOpen(): Boolean = runCatching { Socket().use { it.connect(InetSocketAddress(HOST, PORT), 800); true } }.getOrDefault(false).also { isOpenNow = it }

    /** A root shell exists on this screen: looked for as a file first, so cars without one never wait. */
    private fun hasSu(): Boolean = listOf("/system/xbin/su", "/system/bin/su", "/sbin/su", "/su/bin/su", "/system/sbin/su", "/vendor/bin/su", "/debug_ramdisk/su")
        .any { java.io.File(it).exists() }

    private const val CNXN = 0x4e584e43
    private const val AUTH = 0x48545541
    private const val OPEN = 0x4e45504f
    private const val OKAY = 0x59414b4f
    private const val CLSE = 0x45534c43
    private const val WRTE = 0x45545257
    private const val VERSION = 0x01000001
    private const val MAX_DATA = 256 * 1024
    private const val AUTH_TOKEN = 1
    private const val AUTH_SIGNATURE = 2
    private const val AUTH_PUBLIC_KEY = 3

    sealed interface Outcome {
        data class Done(val output: String) : Outcome
        /** Nothing listens: this car has its internal debugging connection switched off. */
        data object Closed : Outcome
        /** The car's "Allow" question was not answered (or was refused). */
        data object NotAllowed : Outcome
        data class Failed(val why: String) : Outcome
    }

    /**
     * Runs [commands] one after another and returns everything they printed. Blocks (call it off
     * the main thread); waits up to [allowMs] for the person to answer the car's question.
     */
    fun run(c: Context, commands: List<String>, allowMs: Int = 60_000, onAsk: () -> Unit = {}): Outcome {
        val socket = Socket()
        try {
            try {
                socket.connect(InetSocketAddress(HOST, PORT), 1500)
            } catch (t: Throwable) {
                return Outcome.Closed
            }
            socket.soTimeout = 10_000
            val io = Wire(socket)
            val (key, pub) = keys(c)
            io.send(CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
            var signed = false
            var offered = false
            while (true) {
                val m = try { io.read() } catch (t: java.net.SocketTimeoutException) { return Outcome.NotAllowed }
                when (m.cmd) {
                    CNXN -> break
                    AUTH -> if (m.arg0 == AUTH_TOKEN) {
                        when {
                            !signed -> { io.send(AUTH, AUTH_SIGNATURE, 0, sign(key, m.data)); signed = true }
                            !offered -> {
                                // our key is new to the car: it now shows "Allow USB debugging?"
                                io.send(AUTH, AUTH_PUBLIC_KEY, 0, pub)
                                offered = true
                                socket.soTimeout = allowMs
                                onAsk()
                            }
                            else -> return Outcome.NotAllowed
                        }
                    }
                }
            }
            // an app install can take a while on the car
            socket.soTimeout = 90_000
            val out = StringBuilder()
            commands.forEachIndexed { i, cmd -> out.append("$ ").append(cmd).append('\n').append(io.shell(i + 1, cmd)).append('\n') }
            return Outcome.Done(out.toString())
        } catch (t: Throwable) {
            return Outcome.Failed(t.javaClass.simpleName + (t.message?.let { ": $it" } ?: ""))
        } finally {
            runCatching { socket.close() }
        }
    }

    private class Msg(val cmd: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private class Wire(s: Socket) {
        private val inp = DataInputStream(BufferedInputStream(s.getInputStream()))
        private val out = BufferedOutputStream(s.getOutputStream())

        fun send(cmd: Int, a0: Int, a1: Int, data: ByteArray = ByteArray(0)) {
            val h = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            h.putInt(cmd).putInt(a0).putInt(a1).putInt(data.size)
                .putInt(data.fold(0) { s, b -> s + (b.toInt() and 0xff) }).putInt(cmd.inv())
            out.write(h.array()); out.write(data); out.flush()
        }

        fun read(): Msg {
            val h = ByteArray(24)
            inp.readFully(h)
            val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
            val cmd = b.int; val a0 = b.int; val a1 = b.int; val len = b.int
            val d = ByteArray(len)
            inp.readFully(d)
            return Msg(cmd, a0, a1, d)
        }

        /** One "shell:" stream: everything the command prints, until the car closes it. */
        fun shell(local: Int, cmd: String): String {
            send(OPEN, local, 0, "shell:$cmd\u0000".toByteArray())
            val buf = ByteArrayOutputStream()
            while (true) {
                val m = read()
                if (m.arg1 != local) continue
                when (m.cmd) {
                    WRTE -> { buf.write(m.data); send(OKAY, local, m.arg0) }
                    CLSE -> { send(CLSE, local, m.arg0); break }
                }
            }
            return buf.toString(Charsets.UTF_8.name())
        }
    }

    // ---- OpenDrive's own key, made once and kept in its private files

    private fun keys(c: Context): Pair<PrivateKey, ByteArray> {
        val priv = File(c.filesDir, "car.key")
        val pub = File(c.filesDir, "car.pub")
        if (!priv.exists() || !pub.exists()) {
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
            priv.writeBytes(kp.private.encoded)
            pub.writeBytes(publicKey(kp.public as RSAPublicKey))
        }
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(priv.readBytes()))
        return key to pub.readBytes()
    }

    /** Android's format for an ADB public key: its RSAPublicKey struct, base64, then a name. */
    private fun publicKey(k: RSAPublicKey): ByteArray {
        val n = k.modulus
        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = r32.subtract(n.mod(r32).modInverse(r32)).mod(r32)
        val rr = BigInteger.ONE.shiftLeft(4096).mod(n)
        val b = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(64).putInt(n0inv.toInt())
        for (i in 0 until 64) b.putInt(n.shiftRight(32 * i).mod(r32).toLong().toInt())
        for (i in 0 until 64) b.putInt(rr.shiftRight(32 * i).mod(r32).toLong().toInt())
        b.putInt(k.publicExponent.toInt())
        val text = Base64.encodeToString(b.array(), Base64.NO_WRAP) + " opendrive@car\u0000"
        return text.toByteArray()
    }

    /** SHA-1 DigestInfo header: the token is signed as if it were a SHA-1 digest (PKCS#1 v1.5). */
    private val SHA1_INFO = byteArrayOf(
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
    )

    private fun sign(key: PrivateKey, token: ByteArray): ByteArray {
        val digestInfo = SHA1_INFO + token
        return runCatching {
            Signature.getInstance("NONEwithRSA").run { initSign(key); update(digestInfo); sign() }
        }.getOrElse {
            // the same bytes by hand: 00 01 FF..FF 00 DigestInfo, raw RSA with the private key
            val pad = ByteArray(256 - digestInfo.size)
            pad[0] = 0; pad[1] = 1
            for (i in 2 until pad.size - 1) pad[i] = 0xff.toByte()
            pad[pad.size - 1] = 0
            Cipher.getInstance("RSA/ECB/NoPadding").run { init(Cipher.ENCRYPT_MODE, key); doFinal(pad + digestInfo) }
        }
    }

    // ---- what OpenDrive asks the car for

    const val HOME_ADDON = "io.github.opendrive.byd.home"

    /** Make OpenDrive itself the car's Home, the way the car's own "default desktop" setting would. */
    fun home(pkg: String) = listOf(
        "cmd package set-home-activity $pkg/$pkg.Home 2>&1",
        "cmd role add-role-holder --user 0 android.app.role.HOME $pkg 2>&1",
    )

    /** Everything else BYD's settings pages refuse to open. */
    fun extras(pkg: String) = listOf(
        // the car's own data: every BYD permission OpenDrive declares that the car lets apps have
        "for p in \$(dumpsys package $pkg | grep -o 'android.permission.BYDAUTO_[A-Z_]*' | sort -u); do pm grant $pkg \$p 2>/dev/null; done; echo car data",
        // the old separate OpenDrive Home add-on is no longer needed: OpenDrive is the Home itself
        "pm uninstall $HOME_ADDON 2>&1",
        // widgets: Android's own "appwidget" tool (there is no "cmd appwidget")
        "appwidget grantbind --package $pkg --user 0 2>&1",
        // lets OpenDrive hide the car's bars itself, only while its home is on screen (see CarBars)
        "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>&1",
        // the weather where the car is (its position goes only to the weather service)
        "pm grant $pkg android.permission.ACCESS_FINE_LOCATION 2>&1; pm grant $pkg android.permission.ACCESS_COARSE_LOCATION 2>&1",
        // which app is in front: when the car starts and shows its own home, OpenDrive takes its place
        "appops set $pkg GET_USAGE_STATS allow 2>&1",
        // not put to sleep by Android, so it is there when the car starts
        "cmd deviceidle whitelist +$pkg 2>&1",
        "cmd notification allow_listener $pkg/$pkg.phone.NotificationListener 2>&1",
        "appops set $pkg SYSTEM_ALERT_WINDOW allow 2>&1",
        // and without Android's one-time "Viewing full screen" note
        "settings put secure immersive_mode_confirmations confirmed 2>&1",
    )

    /**
     * Screens whose debugging connection is off: many aftermarket head units (test-keys builds)
     * come with a root shell ("su") instead. Runs the same commands through it; null when there is none.
     */
    fun runRoot(commands: List<String>): Outcome? {
        if (!hasSu()) return null
        val check = runCatching {
            val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val done = p.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)
            val out = if (done) p.inputStream.bufferedReader().readText() else { p.destroy(); "" }
            out.contains("uid=0")
        }.getOrDefault(false)
        if (!check) return null
        val out = StringBuilder()
        for (cmd in commands) {
            out.append("# ").append(cmd).append('\n')
            runCatching {
                val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
                if (p.waitFor(90, java.util.concurrent.TimeUnit.SECONDS)) out.append(p.inputStream.bufferedReader().readText()).append('\n')
                else p.destroy()
            }
        }
        return Outcome.Done(out.toString())
    }
}
