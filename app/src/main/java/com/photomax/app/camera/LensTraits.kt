package com.photomax.app.camera

import android.annotation.SuppressLint
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.os.Build
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageCapture

/** Lo que declara una cámara, en valores simples: así se prueba sin un teléfono qué se decide con ello. */
internal data class LensTraits(
    val capabilities: Set<Int> = emptySet(),
    val aeModes: Set<Int> = emptySet(),
    val aePriorityModes: Set<Int> = emptySet(),
    val isoRange: IntRange? = null,
    val exposureRange: LongRange? = null,
    val afModes: Set<Int> = emptySet(),
    val nearestDiopters: Float? = null,
    val focusCalibration: Int? = null,
    val awbModes: Set<Int> = emptySet(),
    val colorModes: Set<Int> = emptySet(),
    val kelvinRange: IntRange? = null,
    val outputFormats: Set<Int> = setOf(ImageCapture.OUTPUT_FORMAT_JPEG),
)

internal fun CameraInfo.traits(): LensTraits = cameraCharacteristics.traits().copy(
    outputFormats = ImageCapture.getImageCaptureCapabilities(this).supportedOutputFormats,
)

private fun CameraCharacteristics.traits(): LensTraits {
    val traits = LensTraits(
        capabilities = valuesOf(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),
        aeModes = valuesOf(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES),
        isoRange = get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { it.lower..it.upper },
        exposureRange = get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let { it.lower..it.upper },
        afModes = valuesOf(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),
        nearestDiopters = get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE),
        focusCalibration = get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION),
        awbModes = valuesOf(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES),
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return traits
    return traits.copy(
        aePriorityModes = valuesOf(CameraCharacteristics.CONTROL_AE_AVAILABLE_PRIORITY_MODES),
        colorModes = valuesOf(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_MODES),
        kelvinRange = get(CameraCharacteristics.COLOR_CORRECTION_COLOR_TEMPERATURE_RANGE)?.let { it.lower..it.upper },
    )
}

private fun CameraCharacteristics.valuesOf(key: CameraCharacteristics.Key<IntArray>): Set<Int> =
    get(key)?.toSet().orEmpty()

/** Qué se puede ajustar en una cámara así. */
@SuppressLint("InlinedApi") // Antes de Android 16 las listas donde se buscan esas constantes están vacías.
internal fun LensTraits.toCapabilities(): LensCapabilities {
    val isManual = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capabilities
    val fixesExposure = isManual && CameraMetadata.CONTROL_AE_MODE_OFF in aeModes &&
        isoRange != null && exposureRange != null
    val fixesFocus = isManual && CameraMetadata.CONTROL_AF_MODE_OFF in afModes
    val fixesKelvin = CameraMetadata.CONTROL_AWB_MODE_OFF in awbModes &&
        CameraMetadata.COLOR_CORRECTION_MODE_CCT in colorModes
    return LensCapabilities(
        iso = isoRange.takeIf { fixesExposure },
        exposureNanos = exposureRange.takeIf { fixesExposure },
        canFixIsoAlone = fixesExposure &&
            CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_SENSITIVITY_PRIORITY in aePriorityModes,
        canFixExposureAlone = fixesExposure &&
            CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY in aePriorityModes,
        // Una lente de foco fijo declara 0.
        focus = nearestDiopters?.takeIf { fixesFocus && it > 0 }?.let {
            val uncalibrated = CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED
            FocusRange(it, isCalibrated = focusCalibration != null && focusCalibration != uncalibrated)
        },
        lights = Light.entries.filter { it.awbMode in awbModes }.toSet(),
        kelvin = kelvinRange.takeIf { fixesKelvin },
        formats = PhotoFormat.entries.filter { it.outputFormat in outputFormats }.toSet(),
    )
}

internal val Light.awbMode: Int
    get() = when (this) {
        Light.INCANDESCENT -> CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT
        Light.WARM_FLUORESCENT -> CameraMetadata.CONTROL_AWB_MODE_WARM_FLUORESCENT
        Light.FLUORESCENT -> CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT
        Light.DAYLIGHT -> CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT
        Light.CLOUDY -> CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        Light.SHADE -> CameraMetadata.CONTROL_AWB_MODE_SHADE
        Light.TWILIGHT -> CameraMetadata.CONTROL_AWB_MODE_TWILIGHT
    }
