package com.photomax.app.camera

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

    /** Cámaras que existen en el equipo; vacío si no hay ninguna utilizable. */
    suspend fun availableLenses(): Set<Lens>

    /**
     * Abre [lens] y la mantiene abierta mientras viva la corrutina; al cancelarla, la suelta.
     *
     * No lanza por fallos de cámara: los publica en [status].
     */
    suspend fun runSession(owner: LifecycleOwner, lens: Lens)

    /**
     * Toma una foto y la guarda en la galería. [onShutter] se llama en el hilo principal cuando
     * empieza la exposición.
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
    /** [uri] es la dirección `content://` de la foto en la galería. */
    data class Saved(val uri: String) : PhotoResult

    data class Failed(val reason: PhotoFailure) : PhotoResult
}

enum class PhotoFailure { CAMERA, STORAGE }
