package com.photomax.app.ui

enum class CameraPermission {
    GRANTED,

    /** Todavía no se pidió en esta sesión: hay que mostrar el diálogo del sistema. */
    NOT_ASKED,

    /** Negado, pero el sistema deja volver a preguntar. */
    DENIED,

    /** Negado y el sistema ya no pregunta: solo queda abrir Ajustes. */
    DENIED_FOREVER,
}

/**
 * @param granted el permiso está concedido ahora mismo
 * @param asked ya se mostró el diálogo en esta sesión y la respuesta fue que no
 * @param canAskAgain lo que devuelve `shouldShowRequestPermissionRationale`
 */
fun cameraPermission(granted: Boolean, asked: Boolean, canAskAgain: Boolean): CameraPermission = when {
    granted -> CameraPermission.GRANTED
    !asked -> CameraPermission.NOT_ASKED
    canAskAgain -> CameraPermission.DENIED
    else -> CameraPermission.DENIED_FOREVER
}
