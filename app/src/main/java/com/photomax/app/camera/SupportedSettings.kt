package com.photomax.app.camera

import kotlin.math.roundToInt

/** La exposición que decidió la persona, o `null` si alguna de las dos cosas la calcula la cámara. */
internal val CaptureSettings.exposure: Exposure?
    get() = if (iso != null && exposureNanos != null) Exposure(iso, exposureNanos) else null

/** Estos ajustes tal como los puede cumplir [lens]: lo que no soporta queda en Auto y lo que se pasa, en el límite. */
internal fun CaptureSettings.supportedBy(lens: LensCapabilities): CaptureSettings {
    val iso = iso?.let { wanted -> lens.iso?.let { wanted.coerceIn(it) } }
    val nanos = exposureNanos?.let { wanted -> lens.exposureNanos?.let { wanted.coerceIn(it) } }
    return CaptureSettings(
        // Si la cámara no sabe calcular una con la otra fija, hacen falta las dos.
        iso = iso.takeIf { nanos != null || lens.canFixIsoAlone },
        exposureNanos = nanos.takeIf { iso != null || lens.canFixExposureAlone },
        focusDiopters = focusDiopters?.let { wanted -> lens.focus?.let { wanted.coerceIn(0f, it.nearestDiopters) } },
        whiteBalance = when (val wanted = whiteBalance) {
            WhiteBalance.Auto -> null
            is WhiteBalance.Preset -> wanted.takeIf { it.light in lens.lights }
            is WhiteBalance.Kelvin -> lens.kelvin?.let { WhiteBalance.Kelvin(wanted.kelvin.coerceIn(it)) }
        } ?: WhiteBalance.Auto,
    )
}

/** Un formato que [lens] no tiene pasa a JPEG, y el histograma se apaga si no se puede calcular con ese formato. */
internal fun CameraOutputs.supportedBy(lens: LensCapabilities): CameraOutputs {
    val format = if (format in lens.formats) format else PhotoFormat.JPEG
    return CameraOutputs(format, histogram && format in lens.histogramFormats)
}

/** Los mismos ajustes con una exposición que aguante la vista previa; véase [previewExposure]. */
internal fun CaptureSettings.forPreview(lens: LensCapabilities): CaptureSettings {
    val nanos = exposureNanos ?: return this
    val isoRange = lens.iso ?: return this
    val shown = previewExposure(Exposure(iso ?: isoRange.first, nanos), isoRange)
    return copy(iso = iso?.let { shown.iso }, exposureNanos = shown.nanos)
}

/**
 * Los ajustes completos para una foto larga: lo que está en Auto se fija como lo tenía la vista previa.
 *
 * Tomarla obliga a abrir otra sesión de captura, donde la cámara volvería a medir y a enfocar desde cero.
 */
internal fun CaptureSettings.fixedAt(readings: CameraReadings, lens: LensCapabilities): CaptureSettings {
    val nanos = exposureNanos ?: return this
    val isoRange = lens.iso ?: return this
    return copy(
        iso = iso ?: readings.isoFor(nanos, isoRange),
        focusDiopters = focusDiopters ?: readings.focusDiopters.takeIf { lens.focus != null },
    )
}

/** La ISO con la que una foto de [nanos] sale tan clara como se ve ahora. */
private fun CameraReadings.isoFor(nanos: Long, isoRange: IntRange): Int {
    if (iso == null || exposureNanos == null) return isoRange.first
    val equivalent = iso.toDouble() * exposureNanos / nanos
    return equivalent.roundToInt().coerceIn(isoRange)
}
