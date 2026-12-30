package com.photomax.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.photomax.app.R
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.Lens
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.theme.PhotomaxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La pantalla con un estado de mentira: qué muestra y qué pide al tocarla. No necesita cámara. */
@RunWith(AndroidJUnit4::class)
class CameraScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val asked = mutableListOf<Any>()
    private var state by mutableStateOf(READY)

    private fun showScreen(first: CameraUiState = READY) {
        state = first
        compose.setContent {
            PhotomaxTheme {
                CameraScreen(
                    state = state,
                    histogram = { null },
                    lastPhoto = null,
                    actions = CameraActions(
                        onShutter = { asked += "foto" },
                        onSelectControl = { asked += it },
                        onBackToAuto = { asked += "auto" to it },
                        onToggleAuto = { asked += "cambiar auto" },
                        onFormat = { asked += it },
                        onGrid = { asked += "cuadrícula" to it },
                    ),
                    viewfinder = { Box(it) },
                )
            }
        }
    }

    @Test
    fun aTapSelectsAControlAndASecondOneReturnsItToAuto() {
        showScreen()

        tab(R.string.focus).performTouchInput { doubleClick() }

        assertEquals(listOf(Control.FOCUS, "auto" to Control.FOCUS), asked)
    }

    @Test
    fun theAutoButtonSaysWhoDecides() {
        showScreen()

        val auto = compose.onNode(isToggleable() and hasContentDescription(string(R.string.shutter_speed), substring = true))
        auto.assertIsOn().performClick()

        assertEquals(listOf<Any>("cambiar auto"), asked)
    }

    @Test
    fun theFormatMenuMarksTheCurrentOneAndChanges() {
        showScreen()

        described(string(R.string.format_button, string(R.string.format_jpeg))).performClick()
        compose.onNode(hasText(string(R.string.format_jpeg_detail))).assertIsSelected()
        compose.onNode(hasText(string(R.string.format_raw_detail))).performClick()

        assertEquals(listOf<Any>(PhotoFormat.RAW), asked)
        compose.onNode(hasText(string(R.string.format_raw_detail))).assertDoesNotExist()
    }

    @Test
    fun theHistogramExplainsWhyItIsNotAvailable() {
        showScreen(READY.copy(choices = UserChoices(PhotoFormat.RAW_JPEG, histogram = true)))

        described(string(R.string.aids_button)).performClick()
        compose.onNode(hasText(string(R.string.histogram_not_with_format))).assertIsDisplayed().assertIsNotEnabled()
        compose.onNode(hasText(string(R.string.grid))).performClick()

        assertEquals(listOf<Any>("cuadrícula" to true), asked)
    }

    @Test
    fun aLongExposureAsksToHoldStillAndCountsDown() {
        compose.mainClock.autoAdvance = false
        showScreen(
            READY.copy(
                settings = CaptureSettings(iso = 100, exposureNanos = 8_000_000_000),
                isCapturing = true,
                longExposureMillis = 8_000,
            ),
        )
        compose.mainClock.advanceTimeBy(500)

        compose.onNode(hasText(string(R.string.hold_still))).assertIsDisplayed()
        described(string(R.string.shutter)).assertIsNotEnabled()
    }

    @Test
    fun aProblemReplacesTheControls() {
        showScreen(READY.copy(status = CameraStatus.Unavailable(CameraProblem.IN_USE)))

        compose.onNode(hasText(string(R.string.camera_in_use), substring = true)).assertIsDisplayed()
        tab(R.string.focus).assertDoesNotExist()
        described(string(R.string.shutter)).assertIsNotEnabled()
    }

    @Test
    fun everythingIsBigEnoughForTheThumb() {
        showScreen()

        for (button in listOf(R.string.shutter, R.string.switch_to_front, R.string.aids_button)) {
            described(string(button)).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        tab(R.string.iso).assertHeightIsAtLeast(48.dp)
    }

    private fun tab(@StringRes name: Int) =
        compose.onNode(isSelectable() and hasContentDescription(string(name), substring = true))

    private fun described(description: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription(description))

    private fun string(@StringRes id: Int, vararg arguments: Any): String = context.getString(id, *arguments)

    private companion object {
        val READY = CameraUiState(
            status = CameraStatus.Ready,
            lenses = Lens.entries.associateWith {
                LensOptions(
                    LensCapabilities(
                        iso = 50..3200,
                        exposureNanos = 100_000L..30_000_000_000L,
                        focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
                        formats = PhotoFormat.entries.toSet(),
                        histogramFormats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW),
                    ),
                )
            },
            readings = CameraReadings(iso = 100, exposureNanos = 8_000_000, focusDiopters = 1f),
        )
    }
}
