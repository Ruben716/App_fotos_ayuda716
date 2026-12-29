package com.photomax.app.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Implementación de [CameraEngine] con CameraX. */
class CameraXEngine(context: Context) : CameraEngine {
    private val appContext = context.applicationContext

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    override val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    private val _status = MutableStateFlow<CameraStatus>(CameraStatus.Starting)
    override val status: StateFlow<CameraStatus> = _status.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1f)
    override val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    // Una sesión nueva espera a que la anterior termine de limpiar; si no, esta borraría lo que ya publicó la nueva.
    private val sessionLock = Mutex()

    /** Null cuando no hay sesión abierta. Solo se toca en el hilo principal. */
    private var imageCapture: ImageCapture? = null

    override suspend fun availableLenses(): Set<Lens> = withContext(Dispatchers.Main.immediate) {
        try {
            val provider = cameraProvider()
            Lens.entries.filter { provider.hasCamera(it.selector) }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo consultar qué cámaras hay", e)
            emptySet()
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
            holdSession(provider, owner, lens)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo abrir la cámara $lens", e)
            return CameraProblem.UNKNOWN
        }
    }

    private suspend fun holdSession(provider: ProcessCameraProvider, owner: LifecycleOwner, lens: Lens): Nothing {
        val preview = newPreview()
        val capture = newImageCapture()
        val session = SessionConfig.Builder(preview, capture)
            // La actividad está fija en vertical: la rotación de la foto tiene que salir del sensor de movimiento.
            .setAutoRotationEnabled(true)
            .build()
        try {
            val camera = provider.bindToLifecycle(owner, lens.selector, session)
            imageCapture = capture
            publishState(camera.cameraInfo)
        } finally {
            imageCapture = null
            provider.unbind(session)
            _surfaceRequest.value = null
            _zoomRatio.value = 1f
        }
    }

    /** Pasa a los flujos lo que informa CameraX, hasta la cancelación. */
    private suspend fun publishState(cameraInfo: CameraInfo): Nothing {
        val cameraState = cameraInfo.cameraState
        val zoomState = cameraInfo.zoomState
        // Al suscribirse, LiveData entrega en el acto el último valor que tenía. Es de la sesión anterior y puede decir
        // que la cámara está abierta, porque el cierre todavía va en camino: no cuenta.
        var subscribed = false
        val stateObserver = Observer<CameraState> { if (subscribed) onCameraState(it) }
        val zoomObserver = Observer<ZoomState> { _zoomRatio.value = it.zoomRatio }
        // Con observe(owner) no llegaría el cierre al pasar a segundo plano, porque el dueño ya estaría detenido.
        cameraState.observeForever(stateObserver)
        zoomState.observeForever(zoomObserver)
        subscribed = true
        try {
            awaitCancellation()
        } finally {
            cameraState.removeObserver(stateObserver)
            zoomState.removeObserver(zoomObserver)
        }
    }

    private fun onCameraState(state: CameraState) {
        val newStatus = cameraStatus(state, _status.value)
        // CameraX repite el mismo error en cada reintento; basta con registrarlo una vez.
        if (newStatus is CameraStatus.Unavailable && newStatus != _status.value) {
            Log.e(TAG, "Cámara no disponible: ${newStatus.problem}, $state", state.error?.cause)
        }
        _status.value = newStatus
    }

    override suspend fun takePhoto(onShutter: () -> Unit): PhotoResult = withContext(Dispatchers.Main.immediate) {
        // Sin la cámara abierta, CameraX guarda el pedido hasta que vuelva: esta llamada quedaría colgada.
        val capture = imageCapture.takeIf { _status.value == CameraStatus.Ready }
            ?: return@withContext PhotoResult.Failed(PhotoFailure.CAMERA)
        val fileName = photoFileName(Instant.now(), ZoneId.systemDefault())
        try {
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
            setSurfaceProvider(Dispatchers.Main.immediate.asExecutor()) { _surfaceRequest.value = it }
        }
    }

    private fun newImageCapture(): ImageCapture {
        val largestFourThree = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
        return ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(largestFourThree)
            .build()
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
        val PHOTOS: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val PHOTO_FOLDER = "${Environment.DIRECTORY_PICTURES}/Photomax/"
    }
}
