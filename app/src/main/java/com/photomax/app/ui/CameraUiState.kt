package com.photomax.app.ui

import com.photomax.app.camera.CameraOutputs
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.Exposure
import com.photomax.app.camera.Lens
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.camera.previewExposure
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.ControlState
import com.photomax.app.ui.dial.LensControls

/** Todo lo que la pantalla de cámara necesita para dibujarse. */
data class CameraUiState(
    val status: CameraStatus = CameraStatus.Starting,
    val lens: Lens = Lens.BACK,
    val lenses: Map<Lens, LensOptions> = emptyMap(),
    val settings: CaptureSettings = CaptureSettings(),
    val readings: CameraReadings = CameraReadings(),
    val activeControl: Control = Control.SHUTTER,
    val choices: UserChoices = UserChoices(),
    val isCapturing: Boolean = false,
    /** Cuánto dura la exposición en curso, solo si es tan larga que hay que esperarla quieto. */
    val longExposureMillis: Int? = null,
    /** Sube en uno cada vez que empieza una exposición; la pantalla lo usa para avisar del disparo. */
    val shutterTicks: Int = 0,
    val zoomRatio: Float = 1f,
    /** Dirección `content://` de la última foto de esta sesión. */
    val lastPhotoUri: String? = null,
    val message: CameraMessage? = null,
) {
    private val options = lenses[lens] ?: LensOptions.None

    val controls: List<ControlState> = options.controls.states(settings, readings)

    /** El control que mueve el dial; `null` si la cámara no tiene ninguno. */
    val dial: ControlState? = controls.find { it.control == activeControl } ?: controls.firstOrNull()

    val formats: Set<PhotoFormat> get() = options.capabilities.formats

    /** El elegido o, si esta cámara no lo tiene, JPEG. */
    val format: PhotoFormat = choices.format.takeIf { it in formats } ?: PhotoFormat.JPEG

    val histogramAvailability: HistogramAvailability = when {
        options.capabilities.histogramFormats.isEmpty() -> HistogramAvailability.NEVER
        format !in options.capabilities.histogramFormats -> HistogramAvailability.NOT_WITH_THIS_FORMAT
        else -> HistogramAvailability.AVAILABLE
    }

    val outputs = CameraOutputs(
        format = format,
        histogram = choices.histogram && histogramAvailability == HistogramAvailability.AVAILABLE,
    )

    val canSwitchLens: Boolean get() = lenses.size > 1
    val canShoot: Boolean get() = status == CameraStatus.Ready && !isCapturing
    val canTurnDial: Boolean get() = status == CameraStatus.Ready && longExposureMillis == null

    /** La foto larga saldrá con más luz de la que la vista previa alcanza a mostrar. */
    val isPreviewDarker: Boolean = options.capabilities.isPreviewDarker(settings)
}

/** Una cámara del equipo: lo que declara y los controles que salen de ahí, que se arman una sola vez. */
class LensOptions(val capabilities: LensCapabilities) {
    val controls = LensControls(capabilities)

    companion object {
        val None = LensOptions(LensCapabilities())
    }
}

enum class HistogramAvailability { AVAILABLE, NOT_WITH_THIS_FORMAT, NEVER }

private fun LensCapabilities.isPreviewDarker(settings: CaptureSettings): Boolean {
    val photo = Exposure(settings.iso ?: return false, settings.exposureNanos ?: return false)
    val preview = previewExposure(photo, iso ?: return false)
    // Hasta medio paso de luz no se nota a simple vista.
    return photo.light > preview.light * 1.4
}

private val Exposure.light: Double get() = iso.toDouble() * nanos

enum class CameraMessage { HOW_TO_TURN, CAPTURE_FAILED, STORAGE_FAILED, EXPOSURE_FIXED_TOGETHER, FOCUS_FIXED }
