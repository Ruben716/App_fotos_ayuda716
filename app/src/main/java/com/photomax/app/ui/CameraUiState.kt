package com.photomax.app.ui

import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.Lens

/** Todo lo que la pantalla de cámara necesita para dibujarse. */
data class CameraUiState(
    val status: CameraStatus = CameraStatus.Starting,
    val lens: Lens = Lens.BACK,
    val canSwitchLens: Boolean = false,
    val isCapturing: Boolean = false,
    /** Sube en uno cada vez que empieza una exposición; la pantalla lo usa para avisar del disparo. */
    val shutterTicks: Int = 0,
    val zoomRatio: Float = 1f,
    /** Dirección `content://` de la última foto de esta sesión. */
    val lastPhotoUri: String? = null,
    val message: CameraMessage? = null,
) {
    val canShoot: Boolean get() = status == CameraStatus.Ready && !isCapturing
}

/** Solo fallos: una foto guardada se nota en la miniatura, sin interrumpir. */
enum class CameraMessage { CAPTURE_FAILED, STORAGE_FAILED }
