package com.photomax.app.camera

import android.hardware.camera2.CameraMetadata
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureRequestsTest {

    @Test
    fun anAutomaticCameraIsSettledWhenItHasMeasuredLightAndColor() {
        assertTrue(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_CONVERGED))
        assertTrue(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED))
        assertFalse(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_INACTIVE))
        assertFalse(isSettled(aeState = CameraMetadata.CONTROL_AE_STATE_SEARCHING))
        assertFalse(isSettled(awbState = CameraMetadata.CONTROL_AWB_STATE_SEARCHING))
    }

    @Test
    fun whatThePersonFixedDoesNotNeedMeasuring() {
        assertTrue(
            isSettled(
                aeMode = CameraMetadata.CONTROL_AE_MODE_OFF,
                aeState = CameraMetadata.CONTROL_AE_STATE_INACTIVE,
                awbMode = CameraMetadata.CONTROL_AWB_MODE_SHADE,
                awbState = CameraMetadata.CONTROL_AWB_STATE_INACTIVE,
            ),
        )
    }

    @Test
    fun manualFocusWaitsForTheLensToArrive() {
        val moving = CameraMetadata.LENS_STATE_MOVING

        assertFalse(isSettled(afMode = CameraMetadata.CONTROL_AF_MODE_OFF, lensState = moving))
        assertTrue(isSettled(afMode = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE, lensState = moving))
    }

    /** Un cuadro ya asentado, salvo por lo que cambie cada prueba. */
    private fun isSettled(
        aeMode: Int = CameraMetadata.CONTROL_AE_MODE_ON,
        aeState: Int = CameraMetadata.CONTROL_AE_STATE_CONVERGED,
        awbMode: Int = CameraMetadata.CONTROL_AWB_MODE_AUTO,
        awbState: Int = CameraMetadata.CONTROL_AWB_STATE_CONVERGED,
        afMode: Int = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
        lensState: Int = CameraMetadata.LENS_STATE_STATIONARY,
    ) = com.photomax.app.camera.isSettled(aeMode, aeState, awbMode, awbState, afMode, lensState)
}
