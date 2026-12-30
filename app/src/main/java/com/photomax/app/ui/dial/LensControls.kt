package com.photomax.app.ui.dial

import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.Light
import com.photomax.app.camera.WhiteBalance

enum class Control { ISO, SHUTTER, FOCUS, WHITE_BALANCE }

/** Un control tal como se muestra. */
data class ControlState(
    val control: Control,
    val marks: List<DialMark>,
    /** Dónde está el anillo: en lo elegido o, en Auto, en lo que midió la cámara. `null` si no lo informa. */
    val angle: Float?,
    val isManual: Boolean,
) {
    /** La marca bajo el índice. */
    val mark: DialMark? = angle?.let { marks[marks.nearestIndex(it)] }
}

/** Los controles que ofrece una cámara y las reglas para cambiarlos. */
class LensControls(private val capabilities: LensCapabilities) {
    private val iso = capabilities.iso?.let(::isoScale)
    private val shutter = capabilities.exposureNanos?.let(::shutterScale)
    private val focus = capabilities.focus?.let(::focusScale)
    private val whiteBalance = capabilities.run {
        if (lights.isEmpty() && kelvin == null) null else whiteBalanceScale(lights, kelvin)
    }

    fun states(settings: CaptureSettings, readings: CameraReadings): List<ControlState> = buildList {
        iso?.let { scale ->
            val shown = settings.iso ?: readings.iso
            add(ControlState(Control.ISO, scale.marks, shown?.let { scale.angleOfLight(it.toDouble()) }, settings.iso != null))
        }
        shutter?.let { scale ->
            val shown = settings.exposureNanos ?: readings.exposureNanos
            val angle = shown?.let { scale.angleOfLight(it.toDouble()) }
            add(ControlState(Control.SHUTTER, scale.marks, angle, settings.exposureNanos != null))
        }
        focus?.let { scale ->
            val shown = settings.focusDiopters ?: readings.focusDiopters
            add(ControlState(Control.FOCUS, scale.marks, shown?.let(scale::angleOfFocus), settings.focusDiopters != null))
        }
        whiteBalance?.let { scale ->
            val angle = scale.marks[scale.values.indexOf(settings.whiteBalance).coerceAtLeast(0)].angle
            add(ControlState(Control.WHITE_BALANCE, scale.marks, angle, settings.whiteBalance != WhiteBalance.Auto))
        }
    }

    /** Los ajustes tras girar el anillo de [control] hasta la marca [index]. */
    fun turn(settings: CaptureSettings, readings: CameraReadings, control: Control, index: Int): CaptureSettings =
        when (control) {
            Control.ISO -> settings.copy(iso = iso.at(index)).withBothExposureValues(readings)
            Control.SHUTTER -> settings.copy(exposureNanos = shutter.at(index)).withBothExposureValues(readings)
            Control.FOCUS -> settings.copy(focusDiopters = focus.at(index))
            Control.WHITE_BALANCE -> settings.copy(whiteBalance = whiteBalance.at(index) ?: WhiteBalance.Auto)
        }

    /** Pasa [control] a manual sin girarlo: se queda en lo que la cámara está usando. */
    fun hold(settings: CaptureSettings, readings: CameraReadings, control: Control): CaptureSettings {
        val current = states(settings, readings).find { it.control == control } ?: return settings
        val index = if (control == Control.WHITE_BALANCE) {
            // La cámara no dice qué luz midió; se empieza por la más común, y la primera marca es Auto.
            val daylight = Engraving.Symbol(Light.DAYLIGHT)
            current.marks.indexOfFirst { it.engraving == daylight }.coerceAtLeast(1)
        } else {
            current.marks.nearestIndex(current.angle ?: return settings)
        }
        return turn(settings, readings, control, index)
    }

    /** Devuelve [control] a la cámara. ISO y obturador vuelven juntos si el equipo no puede fijar uno solo. */
    fun backToAuto(settings: CaptureSettings, control: Control): CaptureSettings = when (control) {
        Control.ISO -> settings.copy(
            iso = null,
            exposureNanos = settings.exposureNanos.takeIf { capabilities.canFixExposureAlone },
        )
        Control.SHUTTER -> settings.copy(
            iso = settings.iso.takeIf { capabilities.canFixIsoAlone },
            exposureNanos = null,
        )
        Control.FOCUS -> settings.copy(focusDiopters = null)
        Control.WHITE_BALANCE -> settings.copy(whiteBalance = WhiteBalance.Auto)
    }

    /** Con la exposición automática apagada la cámara necesita los dos valores: el que falta queda como estaba. */
    private fun CaptureSettings.withBothExposureValues(readings: CameraReadings): CaptureSettings = copy(
        iso = iso ?: if (exposureNanos == null || capabilities.canFixExposureAlone) null
        else this@LensControls.iso?.nearestTo(readings.iso ?: FALLBACK_ISO),
        exposureNanos = exposureNanos ?: if (iso == null || capabilities.canFixIsoAlone) null
        else shutter?.nearestTo(readings.exposureNanos ?: FALLBACK_NANOS),
    )

    private fun <T> DialScale<T>?.at(index: Int): T? = this?.values?.getOrNull(index)

    private fun <T : Number> DialScale<T>.nearestTo(value: T): T =
        values[marks.nearestIndex(angleOfLight(value.toDouble()))]

    private companion object {
        // Solo si la cámara no informa lo que usa: una exposición razonable en interiores.
        const val FALLBACK_ISO = 400
        const val FALLBACK_NANOS = 1_000_000_000L / 60
    }
}
