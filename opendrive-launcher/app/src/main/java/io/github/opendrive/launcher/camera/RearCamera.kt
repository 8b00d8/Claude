package io.github.opendrive.launcher.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The car's cameras as Android sees them. On many head units the reversing camera is an ordinary
 * camera (often marked "external"); on others BYD keeps it to its own camera app, and then this
 * list is empty and the car's own camera screen shows instead.
 */
object Cameras {
    data class Cam(val id: String, val facing: String)

    fun list(context: Context): List<Cam> = runCatching {
        val m = context.getSystemService(CameraManager::class.java)
        m.cameraIdList.map { id ->
            val f = runCatching { m.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) }.getOrNull()
            Cam(
                id,
                when (f) {
                    CameraCharacteristics.LENS_FACING_BACK -> "back"
                    CameraCharacteristics.LENS_FACING_FRONT -> "front"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "external"
                    else -> "camera"
                },
            )
        }
    }.getOrDefault(emptyList())

    /** The chosen camera if it still exists, else the most likely rear camera. */
    fun pick(context: Context, preferred: String?): String? {
        val all = list(context)
        if (preferred != null && all.any { it.id == preferred }) return preferred
        return (all.firstOrNull { it.facing == "external" } ?: all.firstOrNull { it.facing == "back" } ?: all.firstOrNull())?.id
    }
}

/** A live picture from one camera. [onError] runs on the main thread. */
@Composable
fun CameraPreview(cameraId: String, modifier: Modifier = Modifier, onError: (String) -> Unit) {
    val holder = remember(cameraId) { arrayOfNulls<CameraHolder>(1) }
    AndroidView(
        factory = { ctx -> TextureView(ctx).also { holder[0] = CameraHolder(ctx, cameraId, it, onError) } },
        modifier = modifier,
    )
    DisposableEffect(cameraId) { onDispose { holder[0]?.close() } }
}

private class CameraHolder(
    context: Context,
    private val id: String,
    view: TextureView,
    private val onError: (String) -> Unit,
) : TextureView.SurfaceTextureListener {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val thread = HandlerThread("rear-camera").apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var device: CameraDevice? = null
    @Volatile private var session: CameraCaptureSession? = null
    @Volatile private var closed = false

    init {
        view.surfaceTextureListener = this
        view.surfaceTexture?.takeIf { view.isAvailable }?.let { open(it) }
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) = open(st)
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { close(); return true }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    private fun fail(msg: String) { main.post { if (!closed) onError(msg) } }

    @SuppressLint("MissingPermission") // the reverse screen asks for the camera permission first
    private fun open(st: SurfaceTexture) {
        if (closed || device != null) return
        try {
            val map = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val size = map?.getOutputSizes(SurfaceTexture::class.java)
                ?.filter { it.width <= 1920 && it.height <= 1080 }
                ?.maxByOrNull { it.width * it.height } ?: Size(1280, 720)
            st.setDefaultBufferSize(size.width, size.height)
            val surface = Surface(st)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (closed) { d.close(); return }
                    device = d
                    startPreview(d, surface)
                }
                override fun onDisconnected(d: CameraDevice) { d.close(); device = null; fail("disconnected") }
                override fun onError(d: CameraDevice, error: Int) { d.close(); device = null; fail("error $error") }
            }, handler)
        } catch (t: Throwable) {
            fail(t.message ?: t.javaClass.simpleName)
        }
    }

    @Suppress("DEPRECATION") // the list-of-surfaces form works on every Android version the app supports
    private fun startPreview(d: CameraDevice, surface: Surface) {
        try {
            d.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (closed) { s.close(); return }
                    session = s
                    runCatching {
                        val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }.build()
                        s.setRepeatingRequest(req, null, handler)
                    }.onFailure { fail(it.message ?: "preview") }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) = fail("configure failed")
            }, handler)
        } catch (t: Throwable) {
            fail(t.message ?: "session")
        }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { session?.close() }
        runCatching { device?.close() }
        session = null; device = null
        thread.quitSafely()
    }
}
