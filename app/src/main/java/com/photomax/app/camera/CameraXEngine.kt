package com.photomax.app.camera

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Implementación de [CameraEngine] con CameraX. Su estado solo se toca en el hilo principal. */
class CameraXEngine(context: Context) : CameraEngine {
    private val appContext = context.applicationContext
    private val mainExecutor = Dispatchers.Main.immediate.asExecutor()

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    override val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    private val _status = MutableStateFlow<CameraStatus>(CameraStatus.Starting)
    override val status: StateFlow<CameraStatus> = _status.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1f)
    override val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _readings = MutableStateFlow(CameraReadings())
    override val readings: StateFlow<CameraReadings> = _readings.asStateFlow()

    override val histogram: StateFlow<Histogram?> = MutableStateFlow(null)

    // Una sesión nueva espera a que la anterior termine de limpiar; si no, esta borraría lo que ya publicó la nueva.
    private val sessionLock = Mutex()
    private val photoLock = Mutex()

    /** `null` cuando no hay ninguna cámara abierta. */
    private var session: Session? = null

    private var settings = CaptureSettings()

    override fun applySettings(settings: CaptureSettings) {
        this.settings = settings
        session?.applySettings()
    }

    override fun applyOutputs(outputs: CameraOutputs) = Unit

    override suspend fun lenses(): Map<Lens, LensCapabilities> = withContext(Dispatchers.Main.immediate) {
        try {
            val provider = cameraProvider()
            Lens.entries.filter { provider.hasCamera(it.selector) }.associateWith { provider.capabilities(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo consultar qué cámaras hay", e)
            emptyMap()
        }
    }

    override suspend fun runSession(owner: LifecycleOwner, lens: Lens): Unit = withContext(Dispatchers.Main.immediate) {
        sessionLock.withLock {
            try {
                while (true) {
                    val problem = openCamera(owner, lens)
                    _status.value = CameraStatus.Unavailable(problem)
                    // Al volver a la app, CameraX solo reintenta lo que llegó a enlazarse; esto falló antes.
                    owner.lifecycle.awaitReturn()
                }
            } finally {
                _status.value = CameraStatus.Starting
            }
        }
    }

    /** Mantiene la cámara abierta hasta la cancelación. Solo vuelve si no se pudo abrir, y dice por qué. */
    private suspend fun openCamera(owner: LifecycleOwner, lens: Lens): CameraProblem {
        try {
            val provider = cameraProvider()
            if (!provider.hasCamera(lens.selector)) return CameraProblem.NO_CAMERA
            Session(provider, owner, lens).hold()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo abrir la cámara $lens", e)
            return CameraProblem.UNKNOWN
        }
    }

    override suspend fun takePhoto(onShutter: () -> Unit): PhotoResult = withContext(Dispatchers.Main.immediate) {
        photoLock.withLock { session?.takePhoto(onShutter) ?: PhotoResult.Failed(PhotoFailure.CAMERA) }
    }

    /** Una cámara abierta. Lo que tiene enlazado puede cambiar varias veces sin que se note desde fuera. */
    private inner class Session(
        private val provider: ProcessCameraProvider,
        private val owner: LifecycleOwner,
        private val lens: Lens,
    ) {
        private val capabilities = provider.capabilities(lens)
        private val preview = newPreview()

        private lateinit var camera: Camera
        private var binding: Binding? = null

        /** Falla si CameraX no acepta un enlace nuevo: el anterior ya no está y la sesión no puede seguir. */
        private val failure = CompletableDeferred<Nothing>()

        /** Los ajustes de la foto larga que se está tomando. Mientras tanto, la vista previa no sigue al dial. */
        private var longPhoto: CaptureSettings? = null

        /** Si la cámara ya midió y enfocó con lo que está enlazado. */
        private val isSettled = MutableStateFlow(false)
        private var firstFrameAt: Long? = null

        /** Mantiene la cámara abierta hasta la cancelación. */
        suspend fun hold(): Nothing {
            try {
                bind(longExposure = null)
                session = this
                publishState(camera.cameraInfo)
            } finally {
                session = null
                binding?.let { provider.unbind(it.config) }
                binding = null
                _surfaceRequest.value = null
                _zoomRatio.value = 1f
                _readings.value = CameraReadings()
            }
        }

        fun applySettings() {
            val wanted = longPhoto ?: settings.supportedBy(capabilities)
            camera.cameraControl.request(wanted.forPreview(capabilities))
        }

        suspend fun takePhoto(onShutter: () -> Unit): PhotoResult {
            if (_status.value != CameraStatus.Ready) return PhotoResult.Failed(PhotoFailure.CAMERA)
            val wanted = settings.supportedBy(capabilities)
            if (wanted != wanted.forPreview(capabilities)) {
                longPhoto = wanted.fixedAt(_readings.value, capabilities)
                applySettings()
            }
            try {
                val capture = prepareCapture(longPhoto?.exposure) ?: return PhotoResult.Failed(PhotoFailure.CAMERA)
                return savePhoto(capture, onShutter)
            } finally {
                if (longPhoto != null) {
                    longPhoto = null
                    if (session === this) applySettings()
                }
            }
        }

        /** Deja la cámara lista para una foto con esa exposición; `null` si mientras tanto dejó de estar disponible. */
        private suspend fun prepareCapture(longExposure: Exposure?): ImageCapture? {
            if (binding?.longExposure != longExposure) {
                try {
                    bind(longExposure)
                } catch (e: RuntimeException) {
                    failure.completeExceptionally(e)
                    return null
                }
            }
            combine(_status, isSettled) { status, settled -> settled || status != CameraStatus.Ready }.first { it }
            // Sin la cámara abierta, CameraX guardaría el pedido hasta que vuelva y la foto quedaría colgada.
            return binding?.capture.takeIf { _status.value == CameraStatus.Ready }
        }

        /** Enlaza un `ImageCapture` nuevo en lugar del que hubiera, con la misma vista previa. */
        private fun bind(longExposure: Exposure?) {
            val capture = newImageCapture(longExposure)
            // El sensor de movimiento tarda en dar la primera orientación: mientras tanto vale la que ya se sabía.
            binding?.let { capture.targetRotation = it.capture.targetRotation }
            val frames = FrameListener()
            val config = SessionConfig.Builder(preview, capture)
                // La actividad está fija en vertical: la rotación de la foto tiene que salir del sensor de movimiento.
                .setAutoRotationEnabled(true)
                .camera2Interop { repeatingCaptureCallback = frames }
                .build()
            val zoom = _zoomRatio.value
            binding = Binding(config, capture, longExposure, frames)
            unsettle()
            camera = provider.bindToLifecycle(owner, lens.selector, config)
            // CameraX vuelve a 1 al enlazar y puede traer los ajustes de una sesión anterior con esta misma cámara.
            camera.cameraControl.setZoomRatio(zoom)
            applySettings()
        }

        private fun unsettle() {
            isSettled.value = false
            firstFrameAt = null
        }

        /** Pasa a los flujos lo que informa CameraX, hasta la cancelación o el primer fallo al enlazar. */
        private suspend fun publishState(cameraInfo: CameraInfo): Nothing {
            val cameraState = cameraInfo.cameraState
            val zoomState = cameraInfo.zoomState
            // Al suscribirse, LiveData entrega en el acto el último valor que tenía. Es de la sesión anterior y puede
            // decir que la cámara está abierta, porque el cierre todavía va en camino: no cuenta.
            var subscribed = false
            val stateObserver = Observer<CameraState> { if (subscribed) onCameraState(it) }
            val zoomObserver = Observer<ZoomState> { _zoomRatio.value = it.zoomRatio }
            // Con observe(owner) no llegaría el cierre al pasar a segundo plano, porque el dueño ya estaría detenido.
            cameraState.observeForever(stateObserver)
            zoomState.observeForever(zoomObserver)
            subscribed = true
            try {
                failure.await()
            } finally {
                cameraState.removeObserver(stateObserver)
                zoomState.removeObserver(zoomObserver)
            }
        }

        private fun onCameraState(state: CameraState) {
            val newStatus = cameraStatus(state, _status.value)
            if (newStatus == CameraStatus.Starting) {
                val isVisible = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                // Al reenlazar, CameraX cierra la cámara y la abre otra vez: no es una pausa que haya que mostrar.
                if (_status.value == CameraStatus.Ready && !isSettled.value && isVisible) return
                unsettle()
            }
            // CameraX repite el mismo error en cada reintento; basta con registrarlo una vez.
            if (newStatus is CameraStatus.Unavailable && newStatus != _status.value) {
                Log.e(TAG, "Cámara no disponible: ${newStatus.problem}, $state", state.error?.cause)
            }
            // Al volver a abrir, CameraX repone los ajustes que había al cerrar, aunque hayan cambiado desde entonces.
            if (newStatus == CameraStatus.Ready) applySettings()
            _status.value = newStatus
        }

        private fun onFrame(readings: CameraReadings, hasSettled: Boolean) {
            _readings.value = readings
            if (isSettled.value) return
            val now = SystemClock.elapsedRealtime()
            val waitingSince = firstFrameAt ?: now.also { firstFrameAt = it }
            isSettled.value = hasSettled || now - waitingSince >= SETTLE_LIMIT_MILLIS
        }

        /** Mira los cuadros en el hilo de la cámara, para no despertar al principal con cada uno. */
        private inner class FrameListener : CameraCaptureSession.CaptureCallback() {
            private var lastReadingAt = 0L

            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult,
            ) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastReadingAt < READINGS_INTERVAL_MILLIS) return
                lastReadingAt = now
                val readings = result.toReadings()
                val hasSettled = result.isSettled()
                // Los últimos cuadros de lo que se acaba de soltar llegan tarde: ya no cuentan.
                mainExecutor.execute { if (binding?.frames === this) onFrame(readings, hasSettled) }
            }
        }
    }

    private class Binding(
        val config: SessionConfig,
        val capture: ImageCapture,
        /** La exposición de la foto, si la vista previa no puede llevar la misma. */
        val longExposure: Exposure?,
        val frames: CameraCaptureSession.CaptureCallback,
    )

    private suspend fun savePhoto(capture: ImageCapture, onShutter: () -> Unit): PhotoResult {
        val fileName = photoFileName(Instant.now(), ZoneId.systemDefault())
        return try {
            val saved = capture.takePicture(outputOptions(fileName), onCaptureStarted = onShutter)
            PhotoResult.Saved(checkNotNull(saved.savedUri).toString())
        } catch (e: ImageCaptureException) {
            Log.e(TAG, "No se pudo tomar la foto: código ${e.imageCaptureError}", e)
            val reason = photoFailure(e.imageCaptureError)
            if (reason == PhotoFailure.STORAGE) deleteBrokenPhoto(fileName)
            PhotoResult.Failed(reason)
        }
    }

    // Sin IS_PENDING: CameraX lo pone al crear la foto y lo quita al terminar de escribirla.
    private fun outputOptions(fileName: String): ImageCapture.OutputFileOptions {
        val details = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, PHOTO_FOLDER)
        }
        return ImageCapture.OutputFileOptions.Builder(appContext.contentResolver, PHOTOS, details).build()
    }

    /** CameraX publica la foto aunque la copia se corte a la mitad: con el disco lleno quedaría rota en la galería. */
    private suspend fun deleteBrokenPhoto(fileName: String) = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.delete(
                PHOTOS,
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(PHOTO_FOLDER, fileName),
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "No se pudo borrar la foto incompleta $fileName", e)
        }
    }

    private fun newPreview(): Preview {
        // Solo la proporción: si se fija también una ResolutionStrategy, CameraX deja de limitar la vista previa al
        // tamaño de la pantalla.
        val fourThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
        return Preview.Builder().setResolutionSelector(fourThree).build().apply {
            // El ejecutor por defecto encola la entrega, y el pedido podría llegar con la sesión ya cerrada.
            setSurfaceProvider(mainExecutor) { _surfaceRequest.value = it }
        }
    }

    private fun newImageCapture(longExposure: Exposure?): ImageCapture {
        val largestFourThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
        val builder = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(largestFourThree)
        longExposure?.let(builder::expose)
        return builder.build()
    }

    private suspend fun cameraProvider(): ProcessCameraProvider {
        // Cancelar esta espera mientras CameraX arranca cancelaría el arranque para todos los que lo estén esperando.
        val provider = withContext(NonCancellable) { ProcessCameraProvider.awaitInstance(appContext) }
        currentCoroutineContext().ensureActive()
        return provider
    }

    private fun ProcessCameraProvider.capabilities(lens: Lens): LensCapabilities =
        getCameraInfo(lens.selector).cameraCharacteristics.traits().toCapabilities()

    /** Suspende hasta que la app deje de verse y vuelva. */
    private suspend fun Lifecycle.awaitReturn() {
        currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) }
        currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
    }

    private val Lens.selector: CameraSelector
        get() = when (this) {
            Lens.BACK -> CameraSelector.DEFAULT_BACK_CAMERA
            Lens.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
        }

    private companion object {
        const val TAG = "CameraXEngine"
        val PHOTOS: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val PHOTO_FOLDER = "${Environment.DIRECTORY_PICTURES}/Photomax/"

        const val READINGS_INTERVAL_MILLIS = 100L

        /** Lo mismo que espera CameraX a que la cámara mida antes de una foto. */
        const val SETTLE_LIMIT_MILLIS = 1_000L
    }
}
