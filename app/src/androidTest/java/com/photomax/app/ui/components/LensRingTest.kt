package com.photomax.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.LensControls
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El anillo con el dedo de verdad: qué valor deja cada gesto. No necesita cámara. */
@RunWith(AndroidJUnit4::class)
class LensRingTest {

    @get:Rule
    val compose = createComposeRule()

    private val controls = LensControls(LensCapabilities(iso = 100..3200, exposureNanos = 1_000L..1_000_000_000L))
    private val readings = CameraReadings(iso = 400, exposureNanos = 10_000_000)
    private var settings by mutableStateOf(CaptureSettings(iso = 400, exposureNanos = 10_000_000))
    private var enabled by mutableStateOf(true)
    private var active by mutableStateOf(Control.ISO)

    private fun showRing() = compose.setContent {
        LensRing(
            dial = controls.states(settings, readings).first { it.control == active },
            ringSize = RingSize(RADIUS.dp),
            enabled = enabled,
            onTurn = { control, index -> settings = controls.turn(settings, readings, control, index) },
            onBackToAuto = { settings = controls.backToAuto(settings, it) },
            modifier = Modifier.size(400.dp, 280.dp).testTag("anillo"),
        )
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("anillo").performTouchInput(gesture)
        compose.waitForIdle()
    }

    private fun isoIndex(): Int = controls.states(settings, readings).first { it.control == Control.ISO }
        .run { marks.indexOf(mark) }

    @Test
    fun theRingFollowsTheFinger() {
        showRing()

        // Girar tres tercios de paso a la izquierda trae el número de la derecha. Los primeros 3 o 4 grados no
        // cuentan: Android los usa para distinguir un arrastre de un toque.
        touch { drag(from = 0f, to = -23.5f) }
        assertEquals(800, settings.iso)

        touch { drag(from = 26f, to = 49.5f) }
        assertEquals(400, settings.iso)
    }

    @Test
    fun aHalfTurnedRingFallsIntoTheNearestMark() {
        showRing()

        touch { drag(from = 0f, to = -11f) }

        assertEquals(500, settings.iso)
    }

    @Test
    fun theRingStopsAtTheLastValue() {
        showRing()

        repeat(3) { touch { drag(from = 45f, to = -45f) } }

        assertEquals(3200, settings.iso)
    }

    @Test
    fun aFlickTurnsFurtherThanTheFinger() {
        showRing()

        touch { flick() }

        assertTrue("quedó en ${settings.iso}", settings.iso!! > 1250)
    }

    @Test
    fun aFingerCatchesTheRingWhileItGlides() {
        showRing()
        compose.mainClock.autoAdvance = false
        touch { flick() }
        compose.mainClock.advanceTimeBy(50)

        touch { down(onRing(0f)) }
        val caught = isoIndex()
        // Tres tercios de paso hacia atrás, más los grados que Android usa para distinguir un arrastre de un toque.
        touch { drag(from = 0f, to = 23.5f, isDown = true) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertTrue("de $caught a ${isoIndex()}", caught - isoIndex() in 2..4)
    }

    @Test
    fun theImpulseOfOneControlDoesNotReachTheNext() {
        showRing()
        compose.mainClock.autoAdvance = false
        touch { flick() }
        compose.mainClock.advanceTimeBy(50)

        active = Control.SHUTTER
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(10_000_000L, settings.exposureNanos)
    }

    @Test
    fun twoTapsGoBackToAuto() {
        showRing()

        touch { doubleClick(onRing(-30f)) }

        assertEquals(CaptureSettings(), settings)
    }

    @Test
    fun aTapOnANumberGoesToIt() {
        showRing()

        touch { click(onRing(39f)) }
        letTheSecondTapTimeOut()

        assertEquals(1600, settings.iso)
    }

    @Test
    fun inAutoATapOnTheNumberUnderTheIndexFixesIt() {
        settings = CaptureSettings()
        showRing()

        touch { click(onRing(0f)) }
        letTheSecondTapTimeOut()

        assertEquals(400, settings.iso)
    }

    @Test
    fun theGlassDoesNotTurnTheRing() {
        showRing()

        touch { drag(from = 0f, to = -40f, radius = 90f) }

        assertEquals(400, settings.iso)
    }

    @Test
    fun aLockedRingDoesNotMove() {
        enabled = false
        showRing()

        touch { drag(from = 0f, to = -40f) }

        assertEquals(400, settings.iso)
    }

    @Test
    fun aScreenReaderCanMoveItToo() {
        showRing()

        compose.onNodeWithTag("anillo").performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        compose.waitForIdle()

        assertEquals(100, settings.iso)
    }

    private fun letTheSecondTapTimeOut() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** Un punto a [degrees] del índice, en el sentido del reloj. */
    private fun TouchInjectionScope.onRing(degrees: Float, radius: Float = RADIUS - 25): Offset {
        val turn = degrees * PI.toFloat() / 180
        return Offset(centerX + sin(turn) * radius * density, (RADIUS - cos(turn) * radius) * density)
    }

    private fun TouchInjectionScope.flick() = drag(from = 20f, to = -10f, stepMillis = 5)

    private fun TouchInjectionScope.drag(
        from: Float,
        to: Float,
        radius: Float = RADIUS - 25,
        stepMillis: Long = 20,
        isDown: Boolean = false,
    ) {
        val steps = 12
        if (!isDown) down(onRing(from, radius))
        for (step in 1..steps) moveTo(onRing(from + (to - from) * step / steps, radius), stepMillis)
        // Quieto un momento antes de soltar, para que no cuente como impulso.
        if (stepMillis >= 20) repeat(6) { move(30) }
        up()
    }

    private companion object {
        const val RADIUS = 190f
    }
}
