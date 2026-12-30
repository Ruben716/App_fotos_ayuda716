package com.photomax.app.camera

import android.media.ExifInterface
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.abs

/** Lo que se fija a mano tiene que llegar a la cámara y a la foto. Se saltan en los equipos sin controles manuales. */
class ManualControlsTest : EngineTest() {

    /** La cámara, por su cuenta, casi nunca elige un tiempo tan corto. */
    private val fixed = CaptureSettings(iso = 200, exposureNanos = SECOND / 2000)

    @Test
    fun fixedValuesReachThePhotoUntilTheyGoBackToAuto() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        val lens = openManualCamera(engine)
        val focus = lens.focus?.let { it.nearestDiopters / 2 }
        val light = lens.lights.firstOrNull()?.let(WhiteBalance::Preset) ?: WhiteBalance.Auto

        onMain { engine.applySettings(fixed.copy(focusDiopters = focus, whiteBalance = light)) }
        // La lente tarda en llegar, y tampoco se detiene justo donde se le pide.
        engine.readings.await { it.isFixed && (focus == null || abs(it.focusDiopters!! - focus) < 0.2f) }
        val exif = exifOf(shoot(engine))

        assertEquals(200, exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0))
        assertEquals(0.0005, exif.exposureSeconds, 0.0001)
        if (light != WhiteBalance.Auto) {
            assertEquals(
                ExifInterface.WHITEBALANCE_MANUAL,
                exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, ExifInterface.WHITEBALANCE_AUTO),
            )
        }

        onMain { engine.applySettings(CaptureSettings()) }
        engine.readings.await { !it.isFixed }
    }

    @Test
    fun aLongPhotoLeavesThePreviewAsItWas() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openManualCamera(engine)
        val orientation = exifOf(shoot(engine)).orientation
        onMain { engine.surfaceRequest.value!!.camera.cameraControl.setZoomRatio(2f) }
        engine.zoomRatio.await { it == 2f }
        onMain { engine.applySettings(CaptureSettings(iso = 100, exposureNanos = SECOND / 4)) }
        engine.readings.await { it.exposureNanos in LONGEST_PREVIEW }
        val previewTimes = mutableSetOf<Long?>()
        screen.launch { engine.readings.collect { previewTimes += it.exposureNanos } }

        val before = engine.surfaceRequest.value
        val first = exifOf(shoot(engine))
        val during = engine.surfaceRequest.value
        val second = exifOf(shoot(engine))

        listOf(first, second).forEach {
            assertEquals(0.25, it.exposureSeconds, 0.01)
            assertEquals(orientation, it.orientation)
        }
        assertNotSame(before, during)
        assertSame("La segunda no tenía que enlazar de nuevo", during, engine.surfaceRequest.value)
        assertEquals(CameraStatus.Ready, engine.status.value)
        assertEquals(2f, engine.zoomRatio.value)
        assertTrue("$previewTimes", previewTimes.all { it in LONGEST_PREVIEW })

        onMain { engine.applySettings(fixed) }
        engine.readings.await { it.isFixed }
    }

    @Test
    fun settingsChangedInTheBackgroundApplyOnReturn() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        openManualCamera(engine)

        moveOwnerTo(Lifecycle.State.CREATED)
        engine.status.await { it == CameraStatus.Starting }
        onMain { engine.applySettings(fixed) }
        moveOwnerTo(Lifecycle.State.RESUMED)

        engine.awaitReady()
        engine.readings.await { it.isFixed }
    }

    @Test
    fun aPhotoEndsIfTheCameraIsClosedInTheMiddle() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        val (lens, capabilities) = engine.lenses().maxBy { (_, it) -> it.exposureNanos?.last ?: 0 }
        val longest = capabilities.exposureNanos?.last ?: 0
        assumeTrue("Ninguna cámara expone un segundo", longest >= SECOND)
        val session = openCamera(engine, lens)
        engine.awaitReady()
        onMain { engine.applySettings(CaptureSettings(100, longest.coerceAtMost(5 * SECOND))) }

        val shutter = CompletableDeferred<Unit>()
        val photo = async { engine.takePhoto { shutter.complete(Unit) } }
        withTimeout(LIMIT) { shutter.await() }
        session.cancel()

        assertEquals(PhotoResult.Failed(PhotoFailure.CAMERA), withTimeout(LIMIT) { photo.await() })
    }

    private suspend fun openManualCamera(engine: CameraXEngine): LensCapabilities {
        val lens = engine.lenses().getValue(Lens.BACK)
        assumeTrue("La cámara no deja fijar la exposición", lens.exposureNanos != null)
        openCamera(engine, Lens.BACK)
        engine.awaitReady()
        return lens
    }

    /** Un sensor de verdad redondea el tiempo que se le pide. */
    private val CameraReadings.isFixed: Boolean
        get() = iso == 200 && exposureNanos in SECOND / 2200..SECOND / 1800

    private val ExifInterface.exposureSeconds: Double
        get() = getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)

    private val ExifInterface.orientation: Int
        get() = getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)

    private companion object {
        /** El límite de la vista previa, 1/15 s, con el mismo margen. */
        val LONGEST_PREVIEW = SECOND / 16..SECOND / 14
    }
}
