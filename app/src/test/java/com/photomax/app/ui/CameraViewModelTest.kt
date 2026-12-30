package com.photomax.app.ui

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.photomax.app.camera.CameraOutputs
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.Lens
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.PhotoFailure
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.camera.PhotoResult
import com.photomax.app.ui.dial.Control
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {

    private val engine = FakeCameraEngine()
    private val store = FakeChoiceStore()
    private lateinit var viewModel: CameraViewModel
    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = CameraViewModel(engine, store)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun opensTheBackCameraAndOffersTheFrontOne() = runTest {
        openScreen()

        assertEquals(listOf("open BACK"), engine.sessions)
        assertEquals(Lens.BACK, state.lens)
        assertTrue(state.canSwitchLens)
    }

    @Test
    fun withOnlyAFrontCameraOpensItAndCannotSwitch() = runTest {
        engine.lenses = mapOf(Lens.FRONT to LensCapabilities())
        openScreen()

        viewModel.onSwitchLens()
        letTheCameraClose()

        assertEquals(listOf("open FRONT"), engine.sessions)
        assertEquals(Lens.FRONT, state.lens)
        assertFalse(state.canSwitchLens)
    }

    @Test
    fun withoutCamerasTheEngineStillGetsToReportTheProblem() = runTest {
        engine.lenses = emptyMap()
        openScreen()

        assertEquals(CameraStatus.Unavailable(CameraProblem.NO_CAMERA), state.status)
        assertFalse(state.canSwitchLens)
    }

    @Test
    fun switchingClosesTheOldCameraBeforeOpeningTheNewOne() = runTest {
        openScreen()

        viewModel.onSwitchLens()
        letTheCameraClose()

        assertEquals(listOf("open BACK", "close BACK", "open FRONT"), engine.sessions)
        assertEquals(Lens.FRONT, state.lens)
    }

    @Test
    fun aRecreatedScreenKeepsTheChosenCameraAndWaitsForTheOldOneToClose() = runTest {
        val oldScreen = openScreen()
        viewModel.onSwitchLens()
        letTheCameraClose()

        oldScreen.cancel()
        openScreen()
        letTheCameraClose()

        assertEquals(
            listOf("open BACK", "close BACK", "open FRONT", "close FRONT", "open FRONT"),
            engine.sessions,
        )
        assertEquals(Lens.FRONT, state.lens)
    }

    @Test
    fun reflectsTheStatusAndZoomOfTheEngine() = runTest {
        engine.status.value = CameraStatus.Unavailable(CameraProblem.IN_USE)
        engine.zoomRatio.value = 2f
        runCurrent()

        assertEquals(CameraStatus.Unavailable(CameraProblem.IN_USE), state.status)
        assertEquals(2f, state.zoomRatio)
    }

    @Test
    fun theShutterDoesNothingUntilTheCameraIsReady() = runTest {
        for (status in listOf(CameraStatus.Starting, CameraStatus.Unavailable(CameraProblem.IN_USE))) {
            engine.status.value = status
            runCurrent()
            viewModel.onShutter()
            runCurrent()
        }

        assertEquals(0, engine.photosRequested)
    }

    @Test
    fun repeatedTapsDuringACaptureTakeASinglePhoto() = runTest {
        openScreen()

        viewModel.onShutter()
        viewModel.onShutter()
        runCurrent()
        viewModel.onShutter()
        runCurrent()
        assertEquals(1, engine.photosRequested)

        engine.finishPhoto(PhotoResult.Saved(PHOTO_1))
        runCurrent()
        viewModel.onShutter()
        runCurrent()
        assertEquals(2, engine.photosRequested)
    }

    @Test
    fun theCameraCannotBeSwitchedDuringACapture() = runTest {
        openScreen()
        viewModel.onShutter()
        runCurrent()

        viewModel.onSwitchLens()
        letTheCameraClose()
        assertEquals(listOf("open BACK"), engine.sessions)

        engine.finishPhoto(PhotoResult.Saved(PHOTO_1))
        runCurrent()
        viewModel.onSwitchLens()
        assertEquals(Lens.FRONT, state.lens)
    }

    @Test
    fun theShutterCueArrivesWhenTheExposureStarts() = runTest {
        openScreen()
        viewModel.onShutter()
        runCurrent()
        assertEquals(0, state.shutterTicks)

        engine.startExposure()
        assertEquals(1, state.shutterTicks)
    }

    @Test
    fun aFailureShowsItsReasonAndKeepsTheLastPhoto() = runTest {
        openScreen()
        takePhoto(PhotoResult.Saved(PHOTO_1))

        takePhoto(PhotoResult.Failed(PhotoFailure.CAMERA))
        assertEquals(CameraMessage.CAPTURE_FAILED, state.message)
        takePhoto(PhotoResult.Failed(PhotoFailure.STORAGE))
        assertEquals(CameraMessage.STORAGE_FAILED, state.message)
        assertEquals(PHOTO_1, state.lastPhotoUri)

        viewModel.onMessageShown()
        assertNull(state.message)
    }

    @Test
    fun aSavedPhotoBecomesTheLastOneAndClearsAnOldFailure() = runTest {
        openScreen()
        takePhoto(PhotoResult.Saved(PHOTO_1))
        takePhoto(PhotoResult.Failed(PhotoFailure.CAMERA))

        takePhoto(PhotoResult.Saved(PHOTO_2))

        assertEquals(PHOTO_2, state.lastPhotoUri)
        assertNull(state.message)
    }

    @Test
    fun anInterruptedCaptureDoesNotLeaveTheShutterStuck() = runTest {
        openScreen()
        viewModel.onShutter()
        runCurrent()

        engine.interruptPhoto()
        runCurrent()

        assertTrue(state.canShoot)
    }

    @Test
    fun turningTheDialSendsTheNewSettingsToTheCamera() = runTest {
        openPhone()

        viewModel.onDialTurned(Control.FOCUS, 0)

        assertEquals(CaptureSettings(focusDiopters = 10f), engine.settings)
        assertEquals(listOf(Control.FOCUS), state.controls.filter { it.isManual }.map { it.control })
    }

    @Test
    fun theDialMovesTheFirstAvailableControlIfTheChosenOneIsMissing() = runTest {
        engine.lenses = mapOf(Lens.BACK to LensCapabilities(focus = FocusRange(10f, isCalibrated = true)))
        openScreen()

        viewModel.onSelectControl(Control.ISO)

        assertEquals(Control.FOCUS, state.dial?.control)
    }

    @Test
    fun withoutControlsThereIsNoDial() = runTest {
        openScreen()

        assertNull(state.dial)
        viewModel.onDialTurned(Control.ISO, 3)
        viewModel.onToggleAuto()
        assertEquals(CaptureSettings(), engine.settings)
    }

    @Test
    fun explainsOnlyOnceThatIsoAndShutterAreFixedTogether() = runTest {
        openPhone()

        viewModel.onDialTurned(Control.ISO, 0)
        assertEquals(CameraMessage.EXPOSURE_FIXED_TOGETHER, state.message)
        assertEquals(listOf(Control.ISO, Control.SHUTTER), state.controls.filter { it.isManual }.map { it.control })

        viewModel.onMessageShown()
        viewModel.onBackToAuto(Control.ISO)
        viewModel.onDialTurned(Control.ISO, 1)
        assertNull(state.message)
    }

    @Test
    fun theAutoButtonHoldsTheCurrentValueAndThenReleasesIt() = runTest {
        openPhone()
        viewModel.onSelectControl(Control.SHUTTER)

        viewModel.onToggleAuto()
        assertEquals(CaptureSettings(iso = 200, exposureNanos = 10_000_000L), engine.settings)

        viewModel.onToggleAuto()
        assertEquals(CaptureSettings(), engine.settings)
    }

    @Test
    fun teachesHowToUseTheRingOnlyTheFirstTime() = runTest {
        openPhone()
        assertEquals(CameraMessage.HOW_TO_TURN, state.message)

        viewModel.onMessageShown()
        engine.status.value = CameraStatus.Starting
        runCurrent()
        engine.status.value = CameraStatus.Ready
        runCurrent()
        assertNull(state.message)
        assertTrue(store.saved.knowsRing)
    }

    @Test
    fun aCameraWithoutControlsHasNothingToTeach() = runTest {
        openScreen()

        assertNull(state.message)
        assertFalse(store.saved.knowsRing)
    }

    @Test
    fun theDialIsLockedUntilTheCameraIsReady() = runTest {
        openPhone()
        engine.status.value = CameraStatus.Starting
        runCurrent()

        viewModel.onDialTurned(Control.ISO, 0)

        assertEquals(CaptureSettings(), engine.settings)
    }

    @Test
    fun tappingTheImageWithAFixedFocusExplainsItAndKeepsTheFocus() = runTest {
        openPhone()
        viewModel.onDialTurned(Control.FOCUS, 0)

        viewModel.onTapWithFixedFocus()

        assertEquals(CameraMessage.FOCUS_FIXED, state.message)
        assertEquals(CaptureSettings(focusDiopters = 10f), engine.settings)
    }

    @Test
    fun eachCameraKeepsItsOwnSettings() = runTest {
        openPhone()
        viewModel.onDialTurned(Control.FOCUS, 0)

        viewModel.onSwitchLens()
        letTheCameraClose()
        assertEquals(CaptureSettings(), engine.settings)

        viewModel.onSwitchLens()
        letTheCameraClose()
        assertEquals(CaptureSettings(focusDiopters = 10f), engine.settings)
    }

    @Test
    fun aLongExposureShowsItsLengthFromTheMomentItStarts() = runTest {
        openPhone()
        turnTheShutterTo("2 s")

        viewModel.onShutter()
        runCurrent()
        assertNull(state.longExposureMillis)
        engine.startExposure()
        assertEquals(2_000, state.longExposureMillis)
        assertFalse(state.canTurnDial)

        engine.finishPhoto(PhotoResult.Saved(PHOTO_1))
        runCurrent()
        assertNull(state.longExposureMillis)
    }

    @Test
    fun warnsWhenThePreviewCannotBeAsBrightAsThePhoto() = runTest {
        openPhone()

        // Medio segundo a ISO 200 equivale a 1/15 s a ISO 1500: la vista previa todavía llega.
        turnTheShutterTo("0,5 s")
        assertFalse(state.isPreviewDarker)

        turnTheShutterTo("8 s")
        assertTrue(state.isPreviewDarker)
    }

    @Test
    fun choicesAreAppliedAndRemembered() = runTest {
        openPhone()

        viewModel.onFormat(PhotoFormat.RAW)
        viewModel.onHistogram(true)
        viewModel.onGrid(true)

        assertEquals(CameraOutputs(PhotoFormat.RAW, histogram = true), engine.outputs)
        assertEquals(UserChoices(PhotoFormat.RAW, grid = true, histogram = true, knowsRing = true), store.saved)
        assertEquals(store.saved, CameraViewModel(engine, store).uiState.value.choices)
    }

    @Test
    fun aCameraWithoutRawTakesJpegAndTheChoiceSurvives() = runTest {
        openPhone()
        viewModel.onFormat(PhotoFormat.RAW)

        viewModel.onSwitchLens()
        letTheCameraClose()
        assertEquals(PhotoFormat.JPEG, engine.outputs?.format)

        viewModel.onSwitchLens()
        letTheCameraClose()
        assertEquals(PhotoFormat.RAW, engine.outputs?.format)
    }

    @Test
    fun theHistogramTurnsOffWithAFormatThatDoesNotAllowIt() = runTest {
        openPhone()
        viewModel.onHistogram(true)

        viewModel.onFormat(PhotoFormat.RAW_JPEG)

        assertEquals(CameraOutputs(PhotoFormat.RAW_JPEG, histogram = false), engine.outputs)
        assertEquals(HistogramAvailability.NOT_WITH_THIS_FORMAT, state.histogramAvailability)
        viewModel.onFormat(PhotoFormat.JPEG)
        assertEquals(CameraOutputs(PhotoFormat.JPEG, histogram = true), engine.outputs)
    }

    @Test
    fun ifTheCameraListArrivesEmptyItIsAskedAgainWhenTheCameraOpens() = runTest {
        engine.lenses = emptyMap()
        openScreen()
        assertFalse(state.canSwitchLens)

        engine.lenses = mapOf(Lens.BACK to PHONE_BACK, Lens.FRONT to LensCapabilities())
        engine.status.value = CameraStatus.Ready
        runCurrent()

        assertTrue(state.canSwitchLens)
        assertEquals(Control.SHUTTER, state.dial?.control)
        assertEquals(listOf("open BACK"), engine.sessions)
    }

    /** La pantalla abierta en un celular con controles manuales en la cámara trasera. */
    private fun TestScope.openPhone() {
        engine.lenses = mapOf(Lens.BACK to PHONE_BACK, Lens.FRONT to LensCapabilities())
        openScreen()
        engine.readings.value = CameraReadings(iso = 200, exposureNanos = 10_000_000L, focusDiopters = 1f)
        runCurrent()
    }

    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    /** Lo que hace la pantalla al mostrarse; cancelar el trabajo devuelto equivale a cerrarla. */
    private fun TestScope.openScreen(): Job =
        backgroundScope.launch { viewModel.runCamera(owner) }.also { runCurrent() }

    private fun turnTheShutterTo(speed: String) {
        val marks = state.controls.first { it.control == Control.SHUTTER }.marks
        viewModel.onDialTurned(Control.SHUTTER, marks.indexOfFirst { it.text == speed })
    }

    private fun TestScope.letTheCameraClose() {
        advanceTimeBy(FakeCameraEngine.CLOSE_MILLIS)
        runCurrent()
    }

    private fun TestScope.takePhoto(result: PhotoResult) {
        viewModel.onShutter()
        runCurrent()
        engine.finishPhoto(result)
        runCurrent()
    }

    private companion object {
        const val PHOTO_1 = "content://media/1"
        const val PHOTO_2 = "content://media/2"
        val PHONE_BACK = LensCapabilities(
            iso = 50..3200,
            exposureNanos = 120_000L..30_000_000_000L,
            focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
            formats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW, PhotoFormat.RAW_JPEG),
            histogramFormats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW),
        )
    }
}
