package com.photomax.app.camera

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Log
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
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
import kotlinx.coroutines.withTimeoutOrNull

/** Implementación de [CameraEngine] con CameraX. Su estado solo se toca en el hilo principal. */
class CameraXEngine(context: Context) : CameraEngine {
    private val appContext = context.applicationContext
    private val gallery = PhotoGallery(appContext.contentResolver)
    private val mainExecutor = Dispatchers.Main.immediate.asExecutor()

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    override val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    private val _status = MutableStateFlow<CameraStatus>(CameraStatus.Starting)
    override val status: StateFlow<CameraStatus> = _status.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1f)
    override val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _readings = MutableStateFlow(CameraReadings())
    override val readings: StateFlow<CameraReadings> = _readings.asStateFlow()

    private val _histogram = MutableStateFlow<Histogram?>(null)
    override val histogram: StateFlow<Histogram?> = _histogram.asStateFlow()

    // Una sesión nueva espera a que la anterior termine de limpiar; si no, esta borraría lo que ya publicó la nueva.
    private val sessionLock = Mutex()
    private val photoLock = Mutex()

    /** `null` cuando no hay ninguna cámara abierta. */
    private var session: Session? = null

    private var settings = CaptureSettings()
    private var outputs = CameraOutputs()

    // Lo que declara una cámara no cambia, y probar combinaciones tarda: se le pregunta una sola vez.
    private val capabilities = mutableMapOf<Lens, LensCapabilities>()

    override fun applySettings(settings: CaptureSettings) {
        this.settings = settings
        session?.applySettings()
    }

    override fun applyOutputs(outputs: CameraOutputs) {
        this.outputs = outputs
        // Enlazar de nuevo cortaría la foto que se esté tomando: en ese caso se hace al terminarla.
        if (!photoLock.isLocked) session?.refresh()
    }

    override suspend fun lenses(): Map<Lens, LensCapabilities> = withContext(Dispatchers.Main.immediate) {
        try {
            val provider = cameraProvider()
            Lens.entries.filter { provider.hasCamera(it.selector) }.associateWith {
                capabilitiesOf(it, provider.getCameraInfo(it.selector))
            }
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
        photoLock.withLock {
            try {
                session?.takePhoto(onShutter) ?: PhotoResult.Failed(PhotoFailure.CAMERA)
            } finally {
                session?.refresh()
            }
        }
    }

    /** Una cámara abierta. Lo que tiene enlazado puede cambiar varias veces sin que se note desde fuera. */
    private inner class Session(
        private val provider: ProcessCameraProvider,
        private val owner: LifecycleOwner,
        private val lens: Lens,
    ) {
        private val lensInfo = provider.getCameraInfo(lens.selector)
        private val capabilities = capabilitiesOf(lens, lensInfo)

        // El ejecutor por defecto encola la entrega, y el pedido podría llegar con la sesión ya cerrada.
        private val preview = newPreview().apply { setSurfaceProvider(mainExecutor) { _surfaceRequest.value = it } }

        private lateinit var camera: Camera
        private var binding: Binding? = null

        /** El último cuadro de lo que está enlazado ahora; `null` hasta que llega el primero. */
        private val lastFrame = MutableStateFlow<Frame?>(null)

        /** Los ajustes de la foto larga que se está tomando. Mientras tanto, la vista previa no sigue al dial. */
        private var longPhoto: CaptureSettings? = null

        /** Falla si CameraX no acepta un enlace nuevo: el anterior ya no está y la sesión no puede seguir. */
        private val failure = CompletableDeferred<Nothing>()

        private val isOpen = combine(_status, owner.lifecycle.currentStateFlow) { status, ownerState ->
            status == CameraStatus.Ready && ownerState.isAtLeast(Lifecycle.State.STARTED)
        }

        /** Mantiene la cámara abierta hasta la cancelación. */
        suspend fun hold(): Nothing {
            try {
                bind(Setup(outputs.supportedBy(capabilities), longExposure = null))
                session = this
                publishState(camera.cameraInfo)
            } finally {
                session = null
                binding?.let { provider.unbind(it.config) }
                binding = null
                _surfaceRequest.value = null
                _zoomRatio.value = 1f
                _readings.value = CameraReadings()
                _histogram.value = null
            }
        }

        fun applySettings() {
            val wanted = longPhoto ?: settings.supportedBy(capabilities)
            camera.cameraControl.request(wanted.forPreview(capabilities))
        }

        /** Pone al día lo enlazado con las salidas que se piden ahora. */
        fun refresh() = setUp(binding?.setup?.longExposure)

        suspend fun takePhoto(onShutter: () -> Unit): PhotoResult {
            if (!isOpen.first()) return PhotoResult.Failed(PhotoFailure.CAMERA)
            val wanted = settings.supportedBy(capabilities)
            if (wanted != wanted.forPreview(capabilities)) {
                longPhoto = wanted.fixedAt(_readings.value, capabilities)
                applySettings()
            }
            try {
                setUp(longPhoto?.exposure)
                // Sin la cámara abierta, CameraX guardaría el pedido hasta que vuelva y la foto quedaría colgada.
                val photo = if (awaitSettled()) binding?.photo else null
                return photo?.take(onShutter) ?: PhotoResult.Failed(PhotoFailure.CAMERA)
            } finally {
                if (longPhoto != null) {
                    longPhoto = null
                    if (session === this) applySettings()
                }
            }
        }

        /**
         * Espera a que la cámara termine de medir y enfocar, un segundo como mucho.
         *
         * Devuelve `false` si no está dando imagen: porque se cerró o porque no llega ningún cuadro.
         */
        private suspend fun awaitSettled(): Boolean {
            withTimeoutOrNull(FIRST_FRAME_LIMIT_MILLIS) { awaitFrame { true } } ?: return false
            withTimeoutOrNull(SETTLE_LIMIT_MILLIS) { awaitFrame { it.isSettled } }
            return isOpen.first()
        }

        private suspend fun awaitFrame(isEnough: (Frame) -> Boolean): Boolean =
            combine(isOpen, lastFrame) { open, frame -> !open || (frame != null && isEnough(frame)) }.first { it }

        /** Enlaza de nuevo solo si hace falta. */
        private fun setUp(longExposure: Exposure?) {
            val wanted = Setup(outputs.supportedBy(capabilities), longExposure)
            if (binding?.setup == wanted && binding?.photo?.isStuck != true) return
            try {
                bind(wanted)
            } catch (e: RuntimeException) {
                failure.completeExceptionally(e)
            }
        }

        /** Reemplaza lo que hubiera enlazado, con la misma vista previa. */
        private fun bind(setup: Setup) {
            val photo = PhotoCapture(setup.outputs.format, setup.longExposure, lensInfo.cameraCharacteristics, gallery)
            // El sensor de movimiento tarda en dar la primera orientación: mientras tanto vale la que ya se sabía.
            binding?.let { photo.useCase.targetRotation = it.photo.useCase.targetRotation }
            val analysis = if (setup.outputs.histogram) newAnalysis() else null
            if (analysis == null) _histogram.value = null
            val frames = FrameListener()
            val config = SessionConfig.Builder(listOfNotNull(preview, photo.useCase, analysis))
                // La actividad está fija en vertical: la rotación de la foto tiene que salir del sensor de movimiento.
                .setAutoRotationEnabled(true)
                .camera2Interop { repeatingCaptureCallback = frames }
                .build()
            val zoom = _zoomRatio.value
            binding = Binding(setup, config, photo, frames, analysis)
            lastFrame.value = null
            camera = provider.bindToLifecycle(owner, lens.selector, config)
            // CameraX vuelve a 1 al enlazar y puede traer los ajustes de una sesión anterior con esta misma cámara.
            camera.cameraControl.setZoomRatio(zoom)
            applySettings()
        }

        /** Cuenta los tonos en otro hilo; aquí solo llega el resultado. */
        private fun newAnalysis(): ImageAnalysis = ImageAnalysis.Builder().build().apply {
            val analyzer = HistogramAnalyzer { histogram ->
                mainExecutor.execute { if (binding?.analysis === this) _histogram.value = histogram }
            }
            setAnalyzer(Dispatchers.Default.asExecutor(), analyzer)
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
                // Al enlazar de nuevo, CameraX cierra la cámara y la vuelve a abrir: esa pausa no se muestra.
                if (_status.value == CameraStatus.Ready && lastFrame.value == null && isVisible) return
                lastFrame.value = null
            }
            // CameraX repite el mismo error en cada reintento; basta con registrarlo una vez.
            if (newStatus is CameraStatus.Unavailable && newStatus != _status.value) {
                Log.e(TAG, "Cámara no disponible: ${newStatus.problem}, $state", state.error?.cause)
            }
            // Al volver a abrir, CameraX repone los ajustes que había al cerrar, aunque hayan cambiado desde entonces.
            if (newStatus == CameraStatus.Ready) applySettings()
            _status.value = newStatus
        }

        /** Mira los cuadros en el hilo de la cámara, para no despertar al principal con cada uno. */
        private inner class FrameListener : CameraCaptureSession.CaptureCallback() {
            private var lastFrameAt = 0L

            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult,
            ) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastFrameAt < FRAME_INTERVAL_MILLIS) return
                lastFrameAt = now
                val frame = result.toFrame()
                mainExecutor.execute {
                    // Los últimos cuadros de lo que se acaba de soltar llegan tarde: ya no cuentan.
                    if (binding?.frames !== this) return@execute
                    lastFrame.value = frame
                    _readings.value = frame.readings
                }
            }
        }
    }

    /** Lo que solo se puede cambiar volviendo a enlazar. */
    private data class Setup(val outputs: CameraOutputs, val longExposure: Exposure?)

    private class Binding(
        val setup: Setup,
        val config: SessionConfig,
        val photo: PhotoCapture,
        val frames: CameraCaptureSession.CaptureCallback,
        val analysis: ImageAnalysis?,
    )

    private fun capabilitiesOf(lens: Lens, info: CameraInfo): LensCapabilities = capabilities.getOrPut(lens) {
        val declared = info.traits().toCapabilities()
        declared.copy(histogramFormats = declared.formats.filter { info.canAnalyzeWith(it) }.toSet())
    }

    /** Si el equipo soporta a la vez la vista previa, las fotos en [format] y el análisis. */
    private fun CameraInfo.canAnalyzeWith(format: PhotoFormat): Boolean {
        val photo = PhotoCapture(format, longExposure = null, cameraCharacteristics, gallery)
        return isSessionConfigSupported(SessionConfig(newPreview(), photo.useCase, ImageAnalysis.Builder().build()))
    }

    private fun newPreview(): Preview {
        // Solo la proporción: si se fija también una ResolutionStrategy, CameraX deja de limitar la vista previa al
        // tamaño de la pantalla.
        val fourThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
        return Preview.Builder().setResolutionSelector(fourThree).build()
    }

    private suspend fun cameraProvider(): ProcessCameraProvider {
        // Cancelar esta espera mientras CameraX arranca cancelaría el arranque para todos los que lo estén esperando.
        val provider = withContext(NonCancellable) { ProcessCameraProvider.awaitInstance(appContext) }
        currentCoroutineContext().ensureActive()
        return provider
    }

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

        const val FRAME_INTERVAL_MILLIS = 100L
        const val FIRST_FRAME_LIMIT_MILLIS = 15_000L
        const val SETTLE_LIMIT_MILLIS = 1_000L
    }
}
