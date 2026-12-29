package com.photomax.app.camera

import androidx.camera.core.CameraState
import androidx.camera.core.CameraState.StateError
import androidx.camera.core.CameraState.Type
import androidx.camera.core.ImageCapture
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraXErrorsTest {

    @Test
    fun withoutErrorsOnlyAnOpenCameraIsReady() {
        val statuses = Type.entries.associateWith { cameraStatus(CameraState.create(it), CameraStatus.Starting) }

        assertEquals(setOf(Type.OPEN), statuses.filterValues { it == CameraStatus.Ready }.keys)
        assertEquals(Type.entries.toSet() - Type.OPEN, statuses.filterValues { it == CameraStatus.Starting }.keys)
    }

    @Test
    fun everyCameraErrorHasItsProblem() {
        val expected = mapOf(
            CameraState.ERROR_MAX_CAMERAS_IN_USE to CameraProblem.IN_USE,
            CameraState.ERROR_CAMERA_IN_USE to CameraProblem.IN_USE,
            CameraState.ERROR_OTHER_RECOVERABLE_ERROR to CameraProblem.UNKNOWN,
            CameraState.ERROR_STREAM_CONFIG to CameraProblem.UNKNOWN,
            CameraState.ERROR_CAMERA_DISABLED to CameraProblem.DISABLED_BY_POLICY,
            CameraState.ERROR_CAMERA_FATAL_ERROR to CameraProblem.UNKNOWN,
            CameraState.ERROR_CAMERA_REMOVED to CameraProblem.NO_CAMERA,
        )

        // PENDING_OPEN es donde CameraX se queda esperando cuando ya no reintenta.
        assertEquals(
            expected.mapValues { CameraStatus.Unavailable(it.value) },
            expected.mapValues { statusOf(Type.PENDING_OPEN, it.key) },
        )
    }

    @Test
    fun whileCameraXRetriesOnlyABusyCameraIsReported() {
        assertEquals(CameraStatus.Starting, statusOf(Type.OPENING, CameraState.ERROR_OTHER_RECOVERABLE_ERROR))
        assertEquals(
            CameraStatus.Unavailable(CameraProblem.IN_USE),
            statusOf(Type.OPENING, CameraState.ERROR_CAMERA_IN_USE),
        )
    }

    @Test
    fun aKnownProblemDoesNotBlinkWhileCameraXRetries() {
        // Las dos secuencias son las que entregó CameraX en el emulador, sin los reintentos repetidos.
        val blocked = CameraStatus.Unavailable(CameraProblem.DISABLED_BY_POLICY)
        assertEquals(
            listOf(CameraStatus.Starting) + List(4) { blocked } + listOf(CameraStatus.Starting, CameraStatus.Ready),
            published(
                CameraState.create(Type.OPENING),
                failure(Type.CLOSING, CameraState.ERROR_CAMERA_DISABLED),
                failure(Type.OPENING, CameraState.ERROR_OTHER_RECOVERABLE_ERROR),
                failure(Type.CLOSING, CameraState.ERROR_CAMERA_DISABLED),
                failure(Type.PENDING_OPEN, CameraState.ERROR_CAMERA_DISABLED),
                CameraState.create(Type.OPENING),
                CameraState.create(Type.OPEN),
            ),
        )
        val stolen = CameraStatus.Unavailable(CameraProblem.IN_USE)
        assertEquals(
            listOf(CameraStatus.Ready, stolen, stolen, stolen, CameraStatus.Ready),
            published(
                CameraState.create(Type.OPEN),
                failure(Type.PENDING_OPEN, CameraState.ERROR_CAMERA_IN_USE),
                failure(Type.PENDING_OPEN, CameraState.ERROR_OTHER_RECOVERABLE_ERROR),
                failure(Type.PENDING_OPEN, CameraState.ERROR_CAMERA_IN_USE),
                CameraState.create(Type.OPEN),
            ),
        )
    }

    @Test
    fun onlyFileErrorsAreStorageFailures() {
        val captureErrors = listOf(
            ImageCapture.ERROR_UNKNOWN,
            ImageCapture.ERROR_FILE_IO,
            ImageCapture.ERROR_CAPTURE_FAILED,
            ImageCapture.ERROR_CAMERA_CLOSED,
            ImageCapture.ERROR_INVALID_CAMERA,
        )

        assertEquals(
            listOf(ImageCapture.ERROR_FILE_IO),
            captureErrors.filter { photoFailure(it) == PhotoFailure.STORAGE },
        )
    }

    /** Aplica los estados uno tras otro, como hace el motor. */
    private fun published(vararg states: CameraState): List<CameraStatus> {
        var current: CameraStatus = CameraStatus.Starting
        return states.map { state -> cameraStatus(state, current).also { current = it } }
    }

    private fun failure(type: Type, errorCode: Int) = CameraState.create(type, StateError.create(errorCode))

    private fun statusOf(type: Type, errorCode: Int) = cameraStatus(failure(type, errorCode), CameraStatus.Starting)
}
