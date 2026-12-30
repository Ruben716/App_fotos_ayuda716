package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.os.Build
import androidx.camera.camera2.interop.applyCamera2InteropAsync
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.CameraControl
import androidx.camera.core.ImageCapture

/** Pide [settings] en cada cuadro desde ahora. Lo que esté en Auto vuelve a decidirlo la cámara. */
internal fun CameraControl.request(settings: CaptureSettings) {
    // Un solo bloque es una sola petición: nunca se ve un cuadro a medio cambiar. No hace falta esperar a que se
    // aplique, porque CameraX pone en la misma cola las fotos, y si llega otro cambio antes, solo vale el último.
    applyCamera2InteropAsync {
        clearAllCaptureRequestOptions()
        if (settings.exposure != null) {
            captureRequest[CaptureRequest.CONTROL_AE_MODE] = CameraMetadata.CONTROL_AE_MODE_OFF
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            if (settings.iso != null) {
                captureRequest[CaptureRequest.CONTROL_AE_PRIORITY_MODE] =
                    CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_SENSITIVITY_PRIORITY
            } else if (settings.exposureNanos != null) {
                captureRequest[CaptureRequest.CONTROL_AE_PRIORITY_MODE] =
                    CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY
            }
        }
        settings.iso?.let { captureRequest[CaptureRequest.SENSOR_SENSITIVITY] = it }
        settings.exposureNanos?.let { captureRequest[CaptureRequest.SENSOR_EXPOSURE_TIME] = it }
        settings.focusDiopters?.let {
            captureRequest[CaptureRequest.CONTROL_AF_MODE] = CameraMetadata.CONTROL_AF_MODE_OFF
            captureRequest[CaptureRequest.LENS_FOCUS_DISTANCE] = it
        }
        when (val balance = settings.whiteBalance) {
            WhiteBalance.Auto -> Unit
            is WhiteBalance.Preset -> captureRequest[CaptureRequest.CONTROL_AWB_MODE] = balance.light.awbMode
            is WhiteBalance.Kelvin -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                captureRequest[CaptureRequest.CONTROL_AWB_MODE] = CameraMetadata.CONTROL_AWB_MODE_OFF
                captureRequest[CaptureRequest.COLOR_CORRECTION_MODE] = CameraMetadata.COLOR_CORRECTION_MODE_CCT
                captureRequest[CaptureRequest.COLOR_CORRECTION_COLOR_TEMPERATURE] = balance.kelvin
            }
        }
    }
}

/** La foto se toma con [exposure] y todo lo demás, incluida la exposición automática apagada, como la vista previa. */
internal fun ImageCapture.Builder.expose(exposure: Exposure): ImageCapture.Builder = camera2Interop {
    stillCaptureRequest[CaptureRequest.SENSOR_SENSITIVITY] = exposure.iso
    stillCaptureRequest[CaptureRequest.SENSOR_EXPOSURE_TIME] = exposure.nanos
}

internal fun CaptureResult.toReadings(): CameraReadings {
    // Una parte de la ISO puede ponerla el procesador después del sensor. En las fotos cuenta el total.
    val boost = get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
    return CameraReadings(
        iso = get(CaptureResult.SENSOR_SENSITIVITY)?.let { it * boost / 100 },
        exposureNanos = get(CaptureResult.SENSOR_EXPOSURE_TIME),
        focusDiopters = get(CaptureResult.LENS_FOCUS_DISTANCE),
    )
}

/** Si en este cuadro la cámara ya había terminado de medir la luz y de llevar la lente a donde se le pidió. */
internal fun CaptureResult.isSettled(): Boolean = isSettled(
    aeMode = get(CaptureResult.CONTROL_AE_MODE),
    aeState = get(CaptureResult.CONTROL_AE_STATE),
    awbMode = get(CaptureResult.CONTROL_AWB_MODE),
    awbState = get(CaptureResult.CONTROL_AWB_STATE),
    afMode = get(CaptureResult.CONTROL_AF_MODE),
    lensState = get(CaptureResult.LENS_STATE),
)

/** El enfoque automático no cuenta: CameraX ya lo espera antes de cada foto. */
internal fun isSettled(
    aeMode: Int?,
    aeState: Int?,
    awbMode: Int?,
    awbState: Int?,
    afMode: Int?,
    lensState: Int?,
): Boolean {
    val isExposed = aeMode == CameraMetadata.CONTROL_AE_MODE_OFF || when (aeState) {
        CameraMetadata.CONTROL_AE_STATE_CONVERGED,
        CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED,
        CameraMetadata.CONTROL_AE_STATE_LOCKED,
        -> true
        else -> false
    }
    val isBalanced = awbMode != CameraMetadata.CONTROL_AWB_MODE_AUTO ||
        awbState == CameraMetadata.CONTROL_AWB_STATE_CONVERGED ||
        awbState == CameraMetadata.CONTROL_AWB_STATE_LOCKED
    val isLensStill = afMode != CameraMetadata.CONTROL_AF_MODE_OFF ||
        lensState != CameraMetadata.LENS_STATE_MOVING
    return isExposed && isBalanced && isLensStill
}
