package dev.smoreg.raa.mission

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import java.io.Closeable
import java.io.File

/**
 * Turns a picture into an embedding with MobileNetV3-small, on the phone. Two pictures of the same
 * thing give close embeddings even from another side; see [similarity] and [LookDetector].
 * Use from one thread; null from [open] when the model cannot run on this device.
 */
class Sight private constructor(private val embedder: ImageEmbedder, private var trial: File?) : Closeable {

    fun embed(picture: Bitmap): FloatArray? = try {
        embedder.embed(BitmapImageBuilder(picture).build()).embeddingResult().embeddings().firstOrNull()?.floatEmbedding()
            ?.also { trial = trial?.let { it.delete(); null } }
    } catch (e: RuntimeException) {
        Log.w(TAG, "embed failed", e)
        null
    }

    override fun close() {
        embedder.close()
        // Still alive: whatever happened, the model did not take the process down.
        trial?.delete()
    }

    companion object {
        private const val TAG = "Sight"
        private const val MODEL = "mobilenet_v3_small.tflite"
        private const val TRIAL = "sight.trial"

        /**
         * The model's native code can kill the process outright (an instruction the CPU claims and
         * lacks; seen on emulators). A mark is left on disk until the first picture is embedded:
         * found on the next start, it means this version died here, and the model is not tried again
         * until the app is updated. Otherwise a ringing alarm would crash, restart and crash again.
         */
        fun open(context: Context): Sight? {
            val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
            val trial = File(context.createDeviceProtectedStorageContext().filesDir, TRIAL)
            if (trial.exists() && trial.readText() == version) {
                Log.w(TAG, "the model crashed this version before; not trying again")
                return null
            }
            trial.writeText(version)
            return try {
                val options = ImageEmbedder.ImageEmbedderOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                    .setL2Normalize(true)
                    .setRunningMode(RunningMode.IMAGE)
                    .build()
                Sight(ImageEmbedder.createFromOptions(context, options), trial)
            } catch (e: RuntimeException) {
                Log.w(TAG, "model failed to load", e)
                trial.delete()
                null
            } catch (e: LinkageError) {
                // No native library for this CPU.
                Log.w(TAG, "native code failed to load", e)
                trial.delete()
                null
            }
        }
    }
}

/** Side of the square the camera box shows, scaled down: plenty for a 224 px model and a thumbnail. */
private const val PICTURE_SIDE = 480

/**
 * The centre square of a camera frame, upright, [PICTURE_SIDE] px: what the user sees in the square
 * camera box, so the thing they framed is what gets photographed and compared.
 */
fun ImageProxy.squarePicture(): Bitmap {
    val frame = toBitmap()
    val side = minOf(frame.width, frame.height)
    val scale = PICTURE_SIDE.toFloat() / side
    val m = Matrix().apply {
        postScale(scale, scale)
        postRotate(imageInfo.rotationDegrees.toFloat())
    }
    val square = Bitmap.createBitmap(frame, (frame.width - side) / 2, (frame.height - side) / 2, side, side, m, true)
    if (square !== frame) frame.recycle()
    return square
}
