package com.photomax.app.camera

/** Una exposición completa: las dos cosas que se le piden al sensor. */
data class Exposure(val iso: Int, val nanos: Long)

/** Con más tiempo que este por cuadro, la vista previa se ve a saltos. */
private const val LONGEST_PREVIEW_NANOS = 1_000_000_000L / 15

/**
 * Exposición de la vista previa para una foto que se tomará con [photo].
 *
 * Si la foto es larga, la vista previa se queda en 1/15 s y sube la ISO para verse igual de clara, hasta
 * donde dé [isoRange]; pasado ese límite se ve más oscura que la foto.
 */
fun previewExposure(photo: Exposure, isoRange: IntRange): Exposure {
    if (photo.nanos <= LONGEST_PREVIEW_NANOS) return photo
    val equivalentIso = photo.iso.toDouble() * photo.nanos / LONGEST_PREVIEW_NANOS
    return Exposure(equivalentIso.coerceAtMost(isoRange.last.toDouble()).toInt(), LONGEST_PREVIEW_NANOS)
}
