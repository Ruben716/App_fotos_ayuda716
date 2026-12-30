package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import androidx.camera.camera2.interop.applyCamera2InteropAsync
import androidx.camera.core.CameraControl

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
