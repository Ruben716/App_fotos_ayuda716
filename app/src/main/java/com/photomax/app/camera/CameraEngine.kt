package com.photomax.app.camera

import androidx.annotation.MainThread
import androidx.camera.core.SurfaceRequest
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.StateFlow

/**
 * Todo lo que la app le pide a la cámara.
 *
 * El ViewModel y la interfaz solo conocen este contrato: así la lógica se prueba sin un teléfono y
 * CameraX queda en un solo lugar, [CameraXEngine].
 */
interface CameraEngine {

    /**
     * Pedido de CameraX para dibujar la vista previa; `null` cuando no hay sesión abierta.
     *
     * Siempre que no sea `null` tiene que haber un visor en pantalla que lo atienda, aunque todavía no
     * haya imagen: CameraX espera la superficie 5 s y no vuelve a intentarlo hasta salir de la app.
     */
    val surfaceRequest: StateFlow<SurfaceRequest?>

    val status: StateFlow<CameraStatus>

    /** Zoom vigente según CameraX, que lo devuelve a 1 al cambiar de cámara o al pausar. */
    val zoomRatio: StateFlow<Float>

    /** Lo que la cámara está usando ahora mismo. Vuelve a estar vacío al cerrar la sesión. */
    val readings: StateFlow<CameraReadings>

    /** `null` si no se pidió en [applyOutputs] o si todavía no llegó ninguno. */
    val histogram: StateFlow<Histogram?>

    /** Cámaras que existen en el equipo y lo que permite cada una; vacío si no hay ninguna utilizable. */
    suspend fun lenses(): Map<Lens, LensCapabilities>

    /**
     * Abre [lens] y la mantiene abierta mientras viva la corrutina; al cancelarla, la suelta.
     *
     * No lanza por fallos de cámara: los publica en [status].
     */
    suspend fun runSession(owner: LifecycleOwner, lens: Lens)

    /**
     * Cambia los ajustes de la vista previa y de las próximas fotos, con la cámara abierta o antes de abrirla.
     *
     * Se puede llamar en cada paso del dial: si llegan más rápido de lo que la cámara los aplica, vale el último.
     */
    @MainThread
    fun applySettings(settings: CaptureSettings)

    /** Cambia el formato de las fotos y el histograma, con la cámara abierta o antes de abrirla. */
    @MainThread
    fun applyOutputs(outputs: CameraOutputs)

    /**
     * Toma una foto con los últimos ajustes y la guarda en la galería. [onShutter] se llama en el hilo
     * principal cuando empieza la exposición.
     *
     * No lanza por fallos de cámara ni de disco: los devuelve como [PhotoResult.Failed].
     */
    suspend fun takePhoto(onShutter: () -> Unit): PhotoResult
}

enum class Lens { BACK, FRONT }

sealed interface CameraStatus {
    /** Abriéndose, o en pausa porque la app no está en primer plano. */
    data object Starting : CameraStatus

    /** Lista para disparar. */
    data object Ready : CameraStatus

    data class Unavailable(val problem: CameraProblem) : CameraStatus
}

enum class CameraProblem { NO_CAMERA, IN_USE, DISABLED_BY_POLICY, UNKNOWN }

sealed interface PhotoResult {
    /** [uri] es la dirección `content://` de la foto en la galería; en RAW+JPEG, la del JPEG. */
    data class Saved(val uri: String) : PhotoResult

    data class Failed(val reason: PhotoFailure) : PhotoResult
}

enum class PhotoFailure { CAMERA, STORAGE }
