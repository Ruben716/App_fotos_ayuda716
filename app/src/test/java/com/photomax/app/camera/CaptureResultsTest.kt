package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureResultsTest {

    @Test
    fun anAutomaticCameraIsSettledOnceItHasMeasuredAndFocused() {
        assertTrue(isSettled())
        assertTrue(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED))
        assertTrue(isSettled(afState = CameraMetadata.CONTROL_AF_STATE_PASSIVE_UNFOCUSED))

        assertFalse(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_INACTIVE))
        assertFalse(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_SEARCHING))
        assertFalse(isSettled(awbState = CameraMetadata.CONTROL_AWB_STATE_SEARCHING))
        assertFalse(isSettled(afState = CameraMetadata.CONTROL_AF_STATE_PASSIVE_SCAN))
        assertFalse(isSettled(afState = CameraMetadata.CONTROL_AF_STATE_ACTIVE_SCAN))
    }

    @Test
    fun whatThePersonFixedDoesNotNeedMeasuring() {
        assertTrue(
            isSettled(
                aeMode = CameraMetadata.CONTROL_AE_MODE_OFF,
                aeState = CameraMetadata.CONTROL_AE_STATE_INACTIVE,
                awbMode = CameraMetadata.CONTROL_AWB_MODE_SHADE,
                awbState = CameraMetadata.CONTROL_AWB_STATE_INACTIVE,
                afMode = CameraMetadata.CONTROL_AF_MODE_OFF,
                afState = CameraMetadata.CONTROL_AF_STATE_INACTIVE,
            ),
        )
    }

    @Test
    fun manualFocusWaitsForTheLensToArrive() {
        val moving = CameraMetadata.LENS_STATE_MOVING

        assertFalse(isSettled(afMode = CameraMetadata.CONTROL_AF_MODE_OFF, lensState = moving))
        assertTrue(isSettled(afMode = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE, lensState = moving))
    }

    @Test
    fun aStateThePhoneDoesNotReportIsNotAwaited() {
        assertTrue(isSettled(aeState = null, awbState = null, afState = null, lensState = null))
    }

    /** Un cuadro ya asentado, salvo por lo que cambie cada prueba. */
    private fun isSettled(
        aeMode: Int = CameraMetadata.CONTROL_AE_MODE_ON,
        aeState: Int? = CameraMetadata.CONTROL_AE_STATE_CONVERGED,
        awbMode: Int = CameraMetadata.CONTROL_AWB_MODE_AUTO,
        awbState: Int? = CameraMetadata.CONTROL_AWB_STATE_CONVERGED,
        afMode: Int = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
        afState: Int? = CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED,
        lensState: Int? = CameraMetadata.LENS_STATE_STATIONARY,
    ) = com.photomax.app.camera.isSettled(aeMode, aeState, awbMode, awbState, afMode, afState, lensState)
}
