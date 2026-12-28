package app.printnest.core.camera

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/** Another app can take the camera away for a while. Some errors stay until the app is closed. */
enum class Trouble { NONE, USED, BROKEN }

/** Keeps preview, picture and page finder at the same shape, so that the frame on the screen fits the picture. */
fun cameraShape(): ResolutionSelector = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)).build()

/** The view that shows what the camera sees. [fill] cuts off what does not fit, otherwise all of it is shown. */
fun cameraView(context: Context, fill: Boolean = false): PreviewView = PreviewView(context).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    scaleType = if (fill) PreviewView.ScaleType.FILL_CENTER else PreviewView.ScaleType.FIT_CENTER
    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
}

/** The thread for the camera. The camera may still have something to say after its page was closed. Nobody waits for that any more, and it must not end the app. */
class CameraThread : Executor {
    private val thread = Executors.newSingleThreadExecutor()

    override fun execute(command: Runnable) = try {
        thread.execute(command)
    } catch (e: RejectedExecutionException) {
        Log.i("PrintNest", "The camera was closed already", e)
        Unit
    }

    fun close() = thread.shutdown()
}

/** Opens the camera for a page and closes it again. [front] prefers the camera on the side of the screen. */
class CameraLink(
    private val context: Context, private val owner: LifecycleOwner, private val view: PreviewView, private val uses: List<UseCase>, private val front: Boolean = false, private val onOpen: (Camera) -> Unit = {}, private val onTrouble: (Trouble) -> Unit,
) {
    private var provider: ProcessCameraProvider? = null
    private var closed = false
    private var camera: Camera? = null

    fun open() {
        val coming = ProcessCameraProvider.getInstance(context)
        coming.addListener({
            if (!closed) {
                try {
                    val p = coming.get()
                    provider = p
                    val preview = Preview.Builder().setResolutionSelector(cameraShape()).build().apply { surfaceProvider = view.surfaceProvider }
                    p.unbindAll()
                    val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val side = if (p.hasCamera(wanted)) wanted else if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                    camera = p.bindToLifecycle(owner, side, preview, *uses.toTypedArray()).also { c ->
                        c.cameraInfo.cameraState.observe(owner) { onTrouble(trouble(it)) }
                        onOpen(c)
                    }
                } catch (e: ExecutionException) {
                    broken(e)
                } catch (e: androidx.camera.core.CameraInfoUnavailableException) {
                    broken(e)
                } catch (e: IllegalArgumentException) {
                    broken(e)
                } catch (e: IllegalStateException) {
                    broken(e)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun broken(e: Exception) {
        Log.w("PrintNest", "The camera cannot be used", e)
        onTrouble(Trouble.BROKEN)
    }

    private fun trouble(state: CameraState): Trouble {
        val error = state.error ?: return Trouble.NONE
        Log.w("PrintNest", "The camera says ${error.code}", error.cause)
        return when {
            error.code == CameraState.ERROR_CAMERA_IN_USE || error.code == CameraState.ERROR_MAX_CAMERAS_IN_USE -> Trouble.USED
            error.type == CameraState.ErrorType.CRITICAL -> Trouble.BROKEN
            else -> Trouble.NONE
        }
    }

    fun close() {
        closed = true
        camera?.cameraInfo?.cameraState?.removeObservers(owner)
        provider?.unbindAll()
    }
}

/** Tells [onDone] the picture, or that there is none and whether only the camera was closed meanwhile. */
fun shoot(capture: ImageCapture, file: File, worker: Executor, onDone: (File?, Boolean) -> Unit) {
    capture.takePicture(
        ImageCapture.OutputFileOptions.Builder(file).build(), worker,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(results: ImageCapture.OutputFileResults) = onDone(file.takeIf { it.length() > 0 }, false)

            override fun onError(exception: ImageCaptureException) {
                Log.w("PrintNest", "No picture", exception)
                file.delete()
                onDone(null, exception.imageCaptureError == ImageCapture.ERROR_CAMERA_CLOSED)
            }
        },
    )
}
