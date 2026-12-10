package dev.smoreg.raa.mission

import android.graphics.Bitmap
import android.util.Log
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

/** A barcode as read: the exact text a tag must match, and its kind, shown to the user. */
data class Scan(val text: String, val format: BarcodeFormat)

/**
 * One analysed camera frame. [look] is the frame's embedding when asked for (things), [picture] the
 * upright centre square when asked for (photos of new tags); both cost time, so they are opt-in.
 */
class Frame(val code: Scan?, val look: FloatArray?, val picture: Bitmap?)

/**
 * Back camera preview that reports every analysed frame. [torch] helps in a dark bathroom.
 * [mirror] reads with the front camera and shows nothing: the screen is busy showing the code to
 * the mirror. Frames go in at HD (full HD for the mirror): a product's DataMatrix is a centimetre
 * across and does not read at the default 640×480. [look] and [picture] may change while scanning.
 * [onUnavailable] fires when the camera cannot be opened (missing, or held by another app):
 * a ringing alarm must fall back to another task, not crash.
 */
@Composable
fun QrScanner(
    onFrame: (Frame) -> Unit,
    torch: Boolean,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    look: Boolean = false,
    picture: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val frame by rememberUpdatedState(onFrame)
    val wantLook by rememberUpdatedState(look)
    val wantPicture by rememberUpdatedState(picture)
    val unavailable by rememberUpdatedState(onUnavailable)
    var camera by remember { mutableStateOf<Camera?>(null) }
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // The default SurfaceView stays black over the lock screen until the next layout pass.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycle) {
        val executor = Executors.newSingleThreadExecutor()
        val decoder = BarcodeDecoder()
        // Loaded on the analysis thread the first time a frame needs a look, closed there too.
        var sight: Sight? = null
        var sightTried = false
        val main = ContextCompat.getMainExecutor(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            val p = try {
                future.get()
            } catch (e: Exception) {
                Log.w(TAG, "camera provider failed", e)
                unavailable()
                return@addListener
            }
            provider = p
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(if (mirror) FULL_HD else HD)
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val result = proxy.use {
                    val code = decoder.decode(it)
                    val square = if (wantLook || wantPicture) it.squarePicture() else null
                    if (wantLook && !sightTried) {
                        sightTried = true
                        sight = Sight.open(context)
                    }
                    val look = if (wantLook && square != null) sight?.embed(square) else null
                    Frame(code, look, if (wantPicture) square else null)
                }
                main.execute { if (!disposed) frame(result) }
            }
            p.unbindAll()
            camera = try {
                if (mirror) {
                    p.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                } else {
                    val usePreview = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
                    p.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, usePreview, analysis)
                }
            } catch (e: IllegalArgumentException) {
                // No camera matches the selector, although the device may still claim to have one.
                Log.w(TAG, "no camera to bind", e)
                unavailable()
                null
            } catch (e: IllegalStateException) {
                Log.w(TAG, "camera bind failed", e)
                unavailable()
                null
            }
        }, main)
        onDispose {
            disposed = true
            provider?.unbindAll()
            camera = null
            executor.execute { sight?.close() }
            executor.shutdown()
        }
    }
    LaunchedEffect(camera, torch) { camera?.cameraControl?.enableTorch(torch) }

    if (!mirror) AndroidView({ preview }, modifier)
}

private const val TAG = "QrScanner"

private val HD = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
    .build()

private val FULL_HD = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
    .build()

/**
 * ZXing on the luminance plane of a camera frame. Frames arrive in sensor orientation, which in a
 * portrait app is sideways, so a one-dimensional barcode also gets a try rotated by 90°.
 * No Code 39 and only 14-digit ITF: both have no real checksum and "read" the small print and the
 * dot pattern of a DataMatrix as barcodes, which made the right code look wrong.
 */
internal class BarcodeDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC,
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                    BarcodeFormat.CODE_128, BarcodeFormat.ITF,
                ),
                DecodeHintType.ALLOWED_LENGTHS to intArrayOf(14),
            ),
        )
    }

    fun decode(image: ImageProxy): Scan? {
        val plane = image.planes[0]
        val w = image.width
        val h = image.height
        val stride = plane.rowStride
        val buffer = plane.buffer.apply { rewind() }
        val luma = ByteArray(w * h)
        for (row in 0 until h) {
            buffer.position(row * stride)
            buffer.get(luma, row * w, w)
        }
        return decode(luma, w, h)
    }

    /** [luma] is one byte of brightness per pixel, row by row. */
    fun decode(luma: ByteArray, w: Int, h: Int): Scan? = read(luma, w, h) ?: read(rotate(luma, w, h), h, w)

    private fun read(luma: ByteArray, w: Int, h: Int): Scan? = try {
        val source = PlanarYUVLuminanceSource(luma, w, h, 0, 0, w, h, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).let { Scan(it.text, it.barcodeFormat) }
    } catch (_: NotFoundException) {
        null
    } finally {
        reader.reset()
    }

    private fun rotate(src: ByteArray, w: Int, h: Int): ByteArray {
        val out = ByteArray(src.size)
        for (y in 0 until h) for (x in 0 until w) out[x * h + (h - 1 - y)] = src[y * w + x]
        return out
    }
}
