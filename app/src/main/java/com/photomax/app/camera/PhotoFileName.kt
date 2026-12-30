package com.photomax.app.camera

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Los archivos que puede dejar una foto. */
internal enum class PhotoFile(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"),
    DNG("dng", "image/x-adobe-dng"),
}

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.ROOT)

/** Nombre con la hora local y milisegundos, para que dos fotos seguidas no choquen: `PMX_20261229_131415_123.jpg`. */
internal fun photoFileName(takenAt: Instant, zone: ZoneId, file: PhotoFile): String =
    "PMX_${TIMESTAMP.format(takenAt.atZone(zone))}.${file.extension}"
