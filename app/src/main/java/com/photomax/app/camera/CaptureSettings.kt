package com.photomax.app.camera

/** Los ajustes que decidió la persona; en `null` o [WhiteBalance.Auto] decide la cámara. */
data class CaptureSettings(
    val iso: Int? = null,
    val exposureNanos: Long? = null,
    /** En dioptrías, como las cuenta Camera2: 0 es infinito y el número sube al acercarse. */
    val focusDiopters: Float? = null,
    val whiteBalance: WhiteBalance = WhiteBalance.Auto,
)

sealed interface WhiteBalance {
    data object Auto : WhiteBalance

    data class Preset(val light: Light) : WhiteBalance

    data class Kelvin(val kelvin: Int) : WhiteBalance
}

/** Las luces de `CONTROL_AWB_MODE`, más o menos de la más cálida a la más fría. */
enum class Light { INCANDESCENT, WARM_FLUORESCENT, FLUORESCENT, DAYLIGHT, CLOUDY, SHADE, TWILIGHT }

/** Lo que la cámara usó en el último cuadro; en Auto, lo que ella misma midió. `null` si no lo informa. */
data class CameraReadings(
    val iso: Int? = null,
    val exposureNanos: Long? = null,
    val focusDiopters: Float? = null,
)

/**
 * Qué se puede ajustar en una cámara. Sale siempre de lo que declara el equipo: en `null`, vacío o `false`
 * no lo soporta y la interfaz lo oculta.
 */
data class LensCapabilities(
    /** Se puede fijar, sola o junto con [exposureNanos]. */
    val iso: IntRange? = null,
    val exposureNanos: LongRange? = null,
    /** Android 16 o superior: con la ISO fija, la cámara sigue calculando el tiempo. */
    val canFixIsoAlone: Boolean = false,
    /** Android 16 o superior: con el tiempo fijo, la cámara sigue calculando la ISO. */
    val canFixExposureAlone: Boolean = false,
    val focus: FocusRange? = null,
    val lights: Set<Light> = emptySet(),
    /** Android 16 o superior. */
    val kelvin: IntRange? = null,
    val formats: Set<PhotoFormat> = setOf(PhotoFormat.JPEG),
    /** Formatos con los que el equipo soporta vista previa, captura y análisis a la vez. */
    val histogramFormats: Set<PhotoFormat> = emptySet(),
)

/**
 * @param nearestDiopters lo más cerca que enfoca la lente
 * @param isCalibrated si las dioptrías corresponden a metros de verdad; si no, solo sirven para comparar
 */
data class FocusRange(val nearestDiopters: Float, val isCalibrated: Boolean)

enum class PhotoFormat { JPEG, RAW, RAW_JPEG }

/** Lo que sale de la cámara además de la vista previa. */
data class CameraOutputs(val format: PhotoFormat = PhotoFormat.JPEG, val histogram: Boolean = false)

/** Reparto de los tonos, de negro a blanco: la altura de cada barra, entre 0 y 1, por color. */
class Histogram(val red: FloatArray, val green: FloatArray, val blue: FloatArray)
