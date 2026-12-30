package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureResult

/** Lo que interesa saber de un cuadro de la vista previa. */
internal class Frame(val readings: CameraReadings, val isSettled: Boolean)

internal fun CaptureResult.toFrame() = Frame(
    readings = readings(),
    isSettled = isSettled(
        aeMode = get(CaptureResult.CONTROL_AE_MODE),
        aeState = get(CaptureResult.CONTROL_AE_STATE),
        awbMode = get(CaptureResult.CONTROL_AWB_MODE),
        awbState = get(CaptureResult.CONTROL_AWB_STATE),
        afMode = get(CaptureResult.CONTROL_AF_MODE),
        afState = get(CaptureResult.CONTROL_AF_STATE),
        lensState = get(CaptureResult.LENS_STATE),
    ),
)

private fun CaptureResult.readings(): CameraReadings {
    // Una parte de la ISO puede ponerla el procesador después del sensor. En las fotos cuenta el total.
    val boost = get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
    return CameraReadings(
        iso = get(CaptureResult.SENSOR_SENSITIVITY)?.let { it * boost / 100 },
        exposureNanos = get(CaptureResult.SENSOR_EXPOSURE_TIME),
        focusDiopters = get(CaptureResult.LENS_FOCUS_DISTANCE),
    )
}

/**
 * Si la cámara ya terminó de medir, enfocar y mover la lente. Lo que está fijo no se mide, así que no se espera; y
 * tampoco lo que el teléfono no informa.
 */
internal fun isSettled(
    aeMode: Int?,
    aeState: Int?,
    awbMode: Int?,
    awbState: Int?,
    afMode: Int?,
    afState: Int?,
    lensState: Int?,
): Boolean {
    val isExposed = aeMode == CameraMetadata.CONTROL_AE_MODE_OFF || when (aeState) {
        null,
        CameraMetadata.CONTROL_AE_STATE_CONVERGED,
        CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED,
        CameraMetadata.CONTROL_AE_STATE_LOCKED,
        -> true
        else -> false
    }
    val isBalanced = awbMode != CameraMetadata.CONTROL_AWB_MODE_AUTO || when (awbState) {
        null,
        CameraMetadata.CONTROL_AWB_STATE_CONVERGED,
        CameraMetadata.CONTROL_AWB_STATE_LOCKED,
        -> true
        else -> false
    }
    val isFocused = if (afMode == CameraMetadata.CONTROL_AF_MODE_OFF) {
        lensState != CameraMetadata.LENS_STATE_MOVING
    } else {
        when (afState) {
            null,
            CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED,
            CameraMetadata.CONTROL_AF_STATE_PASSIVE_UNFOCUSED,
            CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED,
            CameraMetadata.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED,
            -> true
            else -> false
        }
    }
    return isExposed && isBalanced && isFocused
}
