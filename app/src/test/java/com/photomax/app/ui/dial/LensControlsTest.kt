package com.photomax.app.ui.dial

import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.Light
import com.photomax.app.camera.WhiteBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LensControlsTest {

    private val readings = CameraReadings(iso = 437, exposureNanos = 11_500_000L, focusDiopters = 0.52f)

    @Test
    fun aCameraWithoutManualControlsOffersNone() {
        assertEquals(emptyList<ControlState>(), LensControls(LensCapabilities()).states(CaptureSettings(), readings))
    }

    @Test
    fun hidesOnlyWhatTheCameraDoesNotSupport() {
        val controls = LensControls(LensCapabilities(focus = FocusRange(8f, isCalibrated = true)))

        assertEquals(listOf(Control.FOCUS), controls.states(CaptureSettings(), readings).map { it.control })
    }

    @Test
    fun inAutoEachControlShowsWhatTheCameraMeasured() {
        val states = LensControls(PHONE).states(CaptureSettings(), readings)

        assertTrue(states.none { it.isManual })
        assertEquals(listOf("400", "1/80", "2 m"), states.take(3).map { it.mark?.text })
        assertEquals(Engraving.Automatic, states.last().mark?.engraving)
    }

    @Test
    fun withoutReadingsThereIsNothingToShowYet() {
        assertNull(LensControls(PHONE).states(CaptureSettings(), CameraReadings()).first().mark)
    }

    @Test
    fun fixingTheIsoAlsoFixesTheMeasuredShutter() {
        val settings = LensControls(PHONE).turn(CaptureSettings(), readings, Control.ISO, index = 0)

        assertEquals(CaptureSettings(iso = 50, exposureNanos = 1_000_000_000L / 80), settings)
    }

    @Test
    fun fixingTheShutterAlsoFixesTheMeasuredIso() {
        val settings = LensControls(PHONE).turn(CaptureSettings(), readings, Control.SHUTTER, index = 0)

        assertEquals(CaptureSettings(iso = 400, exposureNanos = 1_000_000_000L / 8000), settings)
    }

    @Test
    fun turningOneExposureValueRespectsTheOneAlreadyFixed() {
        val fixed = CaptureSettings(iso = 3200, exposureNanos = 1_000_000_000L / 8000)

        assertEquals(fixed.copy(iso = 50), LensControls(PHONE).turn(fixed, readings, Control.ISO, index = 0))
    }

    @Test
    fun withoutPriorityIsoAndShutterGoBackToAutoTogether() {
        val fixed = CaptureSettings(iso = 100, exposureNanos = 8_000_000L, focusDiopters = 2f)
        val controls = LensControls(PHONE)

        assertEquals(CaptureSettings(focusDiopters = 2f), controls.backToAuto(fixed, Control.ISO))
        assertEquals(CaptureSettings(focusDiopters = 2f), controls.backToAuto(fixed, Control.SHUTTER))
    }

    @Test
    fun withPriorityEachOneIsFixedAndReleasedAlone() {
        val controls = LensControls(PHONE.copy(canFixIsoAlone = true, canFixExposureAlone = true))

        val onlyIso = controls.turn(CaptureSettings(), readings, Control.ISO, index = 0)
        assertEquals(CaptureSettings(iso = 50), onlyIso)
        val both = controls.turn(onlyIso, readings, Control.SHUTTER, index = 0)
        assertEquals(CaptureSettings(iso = 50, exposureNanos = 125_000L), both)
        assertEquals(CaptureSettings(exposureNanos = 125_000L), controls.backToAuto(both, Control.ISO))
    }

    @Test
    fun whiteBalanceIsManualOnlyAwayFromAuto() {
        val controls = LensControls(PHONE)
        val sunny = controls.turn(CaptureSettings(), readings, Control.WHITE_BALANCE, index = 1)

        assertEquals(WhiteBalance.Preset(Light.DAYLIGHT), sunny.whiteBalance)
        assertTrue(controls.states(sunny, readings).last().isManual)
        assertFalse(controls.states(controls.backToAuto(sunny, Control.WHITE_BALANCE), readings).last().isManual)
    }

    @Test
    fun holdingKeepsWhatTheCameraWasUsing() {
        val controls = LensControls(PHONE)

        assertEquals(CaptureSettings(focusDiopters = 0.5f), controls.hold(CaptureSettings(), readings, Control.FOCUS))
        assertEquals(CaptureSettings(iso = 400, exposureNanos = 12_500_000L), controls.hold(CaptureSettings(), readings, Control.ISO))
        assertEquals(
            CaptureSettings(whiteBalance = WhiteBalance.Preset(Light.DAYLIGHT)),
            controls.hold(CaptureSettings(), readings, Control.WHITE_BALANCE),
        )
    }

    @Test
    fun holdingDoesNothingUntilTheCameraReportsAValue() {
        assertEquals(CaptureSettings(), LensControls(PHONE).hold(CaptureSettings(), CameraReadings(), Control.FOCUS))
    }

    private companion object {
        val PHONE = LensCapabilities(
            iso = 50..3200,
            exposureNanos = 120_000L..30_000_000_000L,
            focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
            lights = setOf(Light.DAYLIGHT, Light.CLOUDY),
        )
    }
}
