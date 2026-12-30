package com.photomax.app.camera

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhotoFileNameTest {

    @Test
    fun usesTheLocalTimeWithMilliseconds() {
        val takenAt = Instant.parse("2026-12-29T18:14:15.123Z")

        assertEquals("PMX_20261229_131415_123.jpg", nameOf(takenAt, "America/Bogota"))
        assertEquals("PMX_20261230_031415_123.jpg", nameOf(takenAt, "Asia/Tokyo"))
    }

    @Test
    fun padsEveryFieldSoNamesSortByDate() {
        val takenAt = Instant.parse("2027-01-02T03:04:05.006Z")

        assertEquals("PMX_20270102_030405_006.jpg", nameOf(takenAt, "UTC"))
    }

    @Test
    fun theTwoFilesOfAPhotoOnlyDifferInTheExtension() {
        val takenAt = Instant.parse("2027-01-02T03:04:05.006Z")

        assertEquals("PMX_20270102_030405_006.dng", nameOf(takenAt, "UTC", PhotoFile.DNG))
    }

    private fun nameOf(takenAt: Instant, zone: String, file: PhotoFile = PhotoFile.JPEG) =
        photoFileName(takenAt, ZoneId.of(zone), file)
}
