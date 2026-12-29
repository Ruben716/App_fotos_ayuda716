package com.photomax.app.camera

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.ROOT)

/** Nombre con la hora local y milisegundos, para que dos fotos seguidas no choquen: `PMX_20261229_131415_123.jpg`. */
internal fun photoFileName(takenAt: Instant, zone: ZoneId): String =
    "PMX_${TIMESTAMP.format(takenAt.atZone(zone))}.jpg"
