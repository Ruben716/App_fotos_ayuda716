package com.photomax.app.ui

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.Lens
import com.photomax.app.camera.PhotoFailure
import com.photomax.app.camera.PhotoResult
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
    private lateinit var viewModel: CameraViewModel
    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = CameraViewModel(engine)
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
        engine.lenses = setOf(Lens.FRONT)
        openScreen()

        viewModel.onSwitchLens()
        letTheCameraClose()

        assertEquals(listOf("open FRONT"), engine.sessions)
        assertEquals(Lens.FRONT, state.lens)
        assertFalse(state.canSwitchLens)
    }

    @Test
    fun withoutCamerasTheEngineStillGetsToReportTheProblem() = runTest {
        engine.lenses = emptySet()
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

    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    /** Lo que hace la pantalla al mostrarse; cancelar el trabajo devuelto equivale a cerrarla. */
    private fun TestScope.openScreen(): Job =
        backgroundScope.launch { viewModel.runCamera(owner) }.also { runCurrent() }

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
    }
}
