package com.photomax.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupportedSettingsTest {

    private val lens = LensCapabilities(
        iso = 100..1600,
        exposureNanos = 10_000L..10_000_000_000L,
        focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
        lights = setOf(Light.DAYLIGHT, Light.SHADE),
    )
    private val android16 = lens.copy(canFixIsoAlone = true, canFixExposureAlone = true, kelvin = 2_000..8_000)

    @Test
    fun keepsWhatTheLensSupports() {
        val settings = CaptureSettings(
            iso = 400,
            exposureNanos = SECOND / 100,
            focusDiopters = 2.5f,
            whiteBalance = WhiteBalance.Preset(Light.SHADE),
        )

        assertEquals(settings, settings.supportedBy(lens))
    }

    @Test
    fun valuesOutOfRangeStopAtTheLimit() {
        val tooMuch = CaptureSettings(
            iso = 6400,
            exposureNanos = 30 * SECOND,
            focusDiopters = 20f,
            whiteBalance = WhiteBalance.Kelvin(12_000),
        )
        val tooLittle = CaptureSettings(
            iso = 50,
            exposureNanos = 1,
            focusDiopters = -1f,
            whiteBalance = WhiteBalance.Kelvin(1_000),
        )

        assertEquals(
            CaptureSettings(1600, 10 * SECOND, 10f, WhiteBalance.Kelvin(8_000)),
            tooMuch.supportedBy(android16),
        )
        assertEquals(CaptureSettings(100, 10_000L, 0f, WhiteBalance.Kelvin(2_000)), tooLittle.supportedBy(android16))
    }

    @Test
    fun whatTheLensLacksStaysAutomatic() {
        val settings = CaptureSettings(
            iso = 400,
            exposureNanos = SECOND / 100,
            focusDiopters = 2.5f,
            whiteBalance = WhiteBalance.Kelvin(5_000),
        )

        assertEquals(CaptureSettings(), settings.supportedBy(LensCapabilities()))
        val twilight = CaptureSettings(whiteBalance = WhiteBalance.Preset(Light.TWILIGHT))
        assertEquals(CaptureSettings(), twilight.supportedBy(lens))
    }

    @Test
    fun fixingOnlyOneExposureValueNeedsAPriorityMode() {
        val isoOnly = CaptureSettings(iso = 400)
        val timeOnly = CaptureSettings(exposureNanos = SECOND / 100)

        assertEquals(CaptureSettings(), isoOnly.supportedBy(lens))
        assertEquals(CaptureSettings(), timeOnly.supportedBy(lens))
        assertEquals(isoOnly, isoOnly.supportedBy(android16))
        assertEquals(timeOnly, timeOnly.supportedBy(android16))
    }

    @Test
    fun onlyAnExposureWithBothValuesIsComplete() {
        assertEquals(Exposure(400, SECOND), CaptureSettings(iso = 400, exposureNanos = SECOND).exposure)
        assertNull(CaptureSettings(iso = 400).exposure)
        assertNull(CaptureSettings(exposureNanos = SECOND).exposure)
    }

    @Test
    fun thePreviewShortensLongExposuresAndNothingElse() {
        val long = CaptureSettings(iso = 100, exposureNanos = SECOND / 5, focusDiopters = 1f)
        val short = long.copy(exposureNanos = SECOND / 30)

        assertEquals(long.copy(iso = 300, exposureNanos = SECOND / 15), long.forPreview(lens))
        assertEquals(short, short.forPreview(lens))
    }

    @Test
    fun aLongTimeWithAutomaticIsoKeepsItAutomaticInThePreview() {
        val long = CaptureSettings(exposureNanos = SECOND)

        assertEquals(CaptureSettings(exposureNanos = SECOND / 15), long.forPreview(android16))
    }

    @Test
    fun aLongPhotoKeepsWhatTheCameraWasUsing() {
        val now = CameraReadings(iso = 800, exposureNanos = SECOND / 20, focusDiopters = 3f)

        // 800 × 1/20 s da la misma luz que 160 × 1/4 s.
        assertEquals(
            CaptureSettings(iso = 160, exposureNanos = SECOND / 4, focusDiopters = 3f),
            CaptureSettings(exposureNanos = SECOND / 4).fixedAt(now, android16),
        )
        val chosen = CaptureSettings(iso = 200, exposureNanos = SECOND, focusDiopters = 0.5f)
        assertEquals(chosen, chosen.fixedAt(now, android16))
    }

    @Test
    fun theIsoOfALongPhotoStaysInRangeEvenWithoutReadings() {
        val long = CaptureSettings(exposureNanos = 2 * SECOND)
        val bright = CameraReadings(iso = 100, exposureNanos = SECOND / 1000)

        assertEquals(100, long.fixedAt(bright, android16).iso)
        assertEquals(100, long.fixedAt(CameraReadings(), android16).iso)
    }

    @Test
    fun aFixedFocusLensIsNotAskedToFocus() {
        val fixedFocus = lens.copy(focus = null)
        val long = CaptureSettings(iso = 100, exposureNanos = SECOND)

        assertEquals(long, long.fixedAt(CameraReadings(focusDiopters = 0.3f), fixedFocus))
    }

    @Test
    fun aFormatTheLensLacksBecomesJpeg() {
        val rawLens = lens.copy(formats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW))

        assertEquals(CameraOutputs(PhotoFormat.RAW), CameraOutputs(PhotoFormat.RAW).supportedBy(rawLens))
        assertEquals(CameraOutputs(PhotoFormat.JPEG), CameraOutputs(PhotoFormat.RAW_JPEG).supportedBy(rawLens))
    }

    @Test
    fun theHistogramDependsOnTheFormatThatIsReallyUsed() {
        val rawLens = lens.copy(
            formats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW),
            histogramFormats = setOf(PhotoFormat.JPEG),
        )

        fun hasHistogram(format: PhotoFormat) =
            CameraOutputs(format, histogram = true).supportedBy(rawLens).histogram

        assertEquals(true, hasHistogram(PhotoFormat.JPEG))
        assertEquals(false, hasHistogram(PhotoFormat.RAW))
        assertEquals(true, hasHistogram(PhotoFormat.RAW_JPEG))
    }

    private companion object {
        const val SECOND = 1_000_000_000L
    }
}
