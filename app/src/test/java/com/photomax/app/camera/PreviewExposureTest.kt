package com.photomax.app.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewExposureTest {

    private val isoRange = 100..1600

    @Test
    fun upToTheLimitThePreviewUsesTheExposureOfThePhoto() {
        val photo = Exposure(iso = 100, nanos = SECOND / 15)

        assertEquals(photo, previewExposure(photo, isoRange))
    }

    @Test
    fun aLongPhotoIsShownEquallyBrightWithMoreIso() {
        assertEquals(
            Exposure(iso = 750, nanos = SECOND / 15),
            previewExposure(Exposure(iso = 100, nanos = SECOND / 2), isoRange),
        )
    }

    @Test
    fun theIsoOfThePreviewNeverLeavesTheRange() {
        assertEquals(
            Exposure(iso = 1600, nanos = SECOND / 15),
            previewExposure(Exposure(iso = 800, nanos = 30 * SECOND), isoRange),
        )
    }

    private companion object {
        const val SECOND = 1_000_000_000L
    }
}
