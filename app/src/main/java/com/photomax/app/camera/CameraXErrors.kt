package com.photomax.app.camera

import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture

/** Traduce el estado que informa CameraX al del contrato. [current] es el último que se publicó. */
internal fun cameraStatus(state: CameraState, current: CameraStatus): CameraStatus {
    val error = state.error
        ?: return if (state.type == CameraState.Type.OPEN) CameraStatus.Ready else CameraStatus.Starting
    if (error.code == CameraState.ERROR_OTHER_RECOVERABLE_ERROR) {
        // Mientras reintenta, CameraX informa este código en lugar del error verdadero. Si ya se sabía cuál era, se
        // conserva; si no, el aviso parpadearía con cada intento.
        if (current is CameraStatus.Unavailable) return current
        // Puede que el reintento lo arregle. Si no, llegará otro estado que ya no es OPENING.
        if (state.type == CameraState.Type.OPENING) return CameraStatus.Starting
    }
    return CameraStatus.Unavailable(cameraProblem(error.code))
}

private fun cameraProblem(errorCode: Int): CameraProblem = when (errorCode) {
    CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> CameraProblem.IN_USE
    CameraState.ERROR_CAMERA_DISABLED -> CameraProblem.DISABLED_BY_POLICY
    CameraState.ERROR_CAMERA_REMOVED -> CameraProblem.NO_CAMERA
    else -> CameraProblem.UNKNOWN
}

/** Traduce el código de `ImageCaptureException`: FILE_IO es el que usa CameraX cuando no puede escribir la foto. */
internal fun photoFailure(captureError: Int): PhotoFailure =
    if (captureError == ImageCapture.ERROR_FILE_IO) PhotoFailure.STORAGE else PhotoFailure.CAMERA
