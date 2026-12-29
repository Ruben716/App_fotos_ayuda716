package com.photomax.app.ui

import androidx.camera.core.SurfaceRequest
import androidx.lifecycle.LifecycleOwner
import com.photomax.app.camera.CameraEngine
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.Lens
import com.photomax.app.camera.PhotoResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Motor sin cámara: la prueba decide cuándo empieza la exposición y cómo termina cada foto. */
class FakeCameraEngine : CameraEngine {

    var lenses = setOf(Lens.BACK, Lens.FRONT)

    override val surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    override val status = MutableStateFlow<CameraStatus>(CameraStatus.Starting)
    override val zoomRatio = MutableStateFlow(1f)

    /** Aperturas y cierres, en el orden en que ocurrieron. */
    val sessions = mutableListOf<String>()

    var photosRequested = 0
        private set

    private var onExposure: () -> Unit = {}
    private var photo = CompletableDeferred<PhotoResult>()

    override suspend fun availableLenses(): Set<Lens> = lenses

    override suspend fun runSession(owner: LifecycleOwner, lens: Lens) {
        sessions += "open $lens"
        status.value = if (lens in lenses) CameraStatus.Ready else CameraStatus.Unavailable(CameraProblem.NO_CAMERA)
        try {
            awaitCancellation()
        } finally {
            status.value = CameraStatus.Starting
            // Soltar la cámara lleva un rato: así se nota si alguien abre la siguiente sin esperar.
            withContext(NonCancellable) { delay(CLOSE_MILLIS) }
            sessions += "close $lens"
        }
    }

    override suspend fun takePhoto(onShutter: () -> Unit): PhotoResult {
        photosRequested++
        onExposure = onShutter
        photo = CompletableDeferred()
        return photo.await()
    }

    fun startExposure() = onExposure()

    fun finishPhoto(result: PhotoResult) {
        photo.complete(result)
    }

    /** La captura se corta sin dar resultado, como si el motor cancelara su propio trabajo. */
    fun interruptPhoto() = photo.cancel()

    companion object {
        const val CLOSE_MILLIS = 300L
    }
}
