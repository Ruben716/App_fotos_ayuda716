package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import androidx.camera.core.ImageCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LensTraitsTest {

    /** Todo lo que puede declarar un equipo con Android 16. */
    private val complete = LensTraits(
        capabilities = setOf(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
        aeModes = setOf(CameraMetadata.CONTROL_AE_MODE_OFF, CameraMetadata.CONTROL_AE_MODE_ON),
        aePriorityModes = setOf(
            CameraMetadata.CONTROL_AE_PRIORITY_MODE_OFF,
            CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_SENSITIVITY_PRIORITY,
            CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY,
        ),
        isoRange = 50..3200,
        exposureRange = 60_000L..10_000_000_000L,
        afModes = setOf(CameraMetadata.CONTROL_AF_MODE_OFF, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE),
        nearestDiopters = 10f,
        focusCalibration = CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED,
        awbModes = (0..8).toSet(),
        colorModes = setOf(CameraMetadata.COLOR_CORRECTION_MODE_FAST, CameraMetadata.COLOR_CORRECTION_MODE_CCT),
        kelvinRange = 2_000..10_000,
        outputFormats = setOf(
            ImageCapture.OUTPUT_FORMAT_JPEG,
            ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR,
            ImageCapture.OUTPUT_FORMAT_RAW,
            ImageCapture.OUTPUT_FORMAT_RAW_JPEG,
        ),
    )

    @Test
    fun aCompleteCameraOffersEverythingWithItsOwnRanges() {
        val expected = LensCapabilities(
            iso = 50..3200,
            exposureNanos = 60_000L..10_000_000_000L,
            canFixIsoAlone = true,
            canFixExposureAlone = true,
            focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
            lights = Light.entries.toSet(),
            kelvin = 2_000..10_000,
            formats = PhotoFormat.entries.toSet(),
        )

        assertEquals(expected, complete.toCapabilities())
    }

    @Test
    fun aCameraThatDeclaresNothingOffersNoControls() {
        assertEquals(LensCapabilities(), LensTraits().toCapabilities())
    }

    @Test
    fun exposureNeedsManualSensorAutoExposureOffAndBothRanges() {
        val incomplete = listOf(
            complete.copy(capabilities = emptySet()),
            complete.copy(aeModes = setOf(CameraMetadata.CONTROL_AE_MODE_ON)),
            complete.copy(isoRange = null),
            complete.copy(exposureRange = null),
        )

        incomplete.map { it.toCapabilities() }.forEach {
            assertNull(it.iso)
            assertNull(it.exposureNanos)
            assertEquals(false to false, it.canFixIsoAlone to it.canFixExposureAlone)
        }
    }

    @Test
    fun eachPriorityModeAllowsFixingOnlyItsOwnValue() {
        val isoOnly = complete.copy(
            aePriorityModes = setOf(CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_SENSITIVITY_PRIORITY),
        ).toCapabilities()
        val exposureOnly = complete.copy(
            aePriorityModes = setOf(CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY),
        ).toCapabilities()

        assertEquals(true to false, isoOnly.canFixIsoAlone to isoOnly.canFixExposureAlone)
        assertEquals(false to true, exposureOnly.canFixIsoAlone to exposureOnly.canFixExposureAlone)
    }

    @Test
    fun focusNeedsALensThatMovesAndManualControl() {
        val incomplete = listOf(
            complete.copy(nearestDiopters = 0f),
            complete.copy(nearestDiopters = null),
            complete.copy(afModes = setOf(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)),
            complete.copy(capabilities = emptySet()),
        )

        incomplete.forEach { assertNull(it.toCapabilities().focus) }
    }

    @Test
    fun onlyAnUncalibratedOrUnknownLensHasRelativeDiopters() {
        fun isCalibrated(calibration: Int?) =
            complete.copy(focusCalibration = calibration).toCapabilities().focus?.isCalibrated

        assertEquals(true, isCalibrated(CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE))
        assertEquals(false, isCalibrated(CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED))
        assertEquals(false, isCalibrated(null))
    }

    @Test
    fun onlyTheListedLightsAreOffered() {
        val lights = complete.copy(
            awbModes = setOf(
                CameraMetadata.CONTROL_AWB_MODE_OFF,
                CameraMetadata.CONTROL_AWB_MODE_AUTO,
                CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
                CameraMetadata.CONTROL_AWB_MODE_SHADE,
            ),
        ).toCapabilities().lights

        assertEquals(setOf(Light.INCANDESCENT, Light.SHADE), lights)
    }

    @Test
    fun kelvinNeedsItsOwnColorModeAndWhiteBalanceOff() {
        assertNull(complete.copy(colorModes = setOf(CameraMetadata.COLOR_CORRECTION_MODE_FAST)).toCapabilities().kelvin)
        assertNull(complete.copy(awbModes = setOf(CameraMetadata.CONTROL_AWB_MODE_AUTO)).toCapabilities().kelvin)
    }

    @Test
    fun aCameraMayGiveRawButNotBothFilesAtOnce() {
        val rawOnly = setOf(ImageCapture.OUTPUT_FORMAT_JPEG, ImageCapture.OUTPUT_FORMAT_RAW)

        assertEquals(
            setOf(PhotoFormat.JPEG, PhotoFormat.RAW),
            complete.copy(outputFormats = rawOnly).toCapabilities().formats,
        )
    }
}
