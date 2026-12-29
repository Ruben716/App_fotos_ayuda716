package com.photomax.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPermissionTest {

    @Test
    fun grantedNeedsNothingElse() {
        for (asked in listOf(false, true)) for (canAskAgain in listOf(false, true)) {
            assertEquals(CameraPermission.GRANTED, cameraPermission(granted = true, asked, canAskAgain))
        }
    }

    @Test
    fun firstTimeInTheSessionShowsTheSystemDialog() {
        // canAskAgain es falso si nunca se pidió y verdadero si se negó una vez en otra sesión.
        for (canAskAgain in listOf(false, true)) {
            assertEquals(CameraPermission.NOT_ASKED, cameraPermission(granted = false, asked = false, canAskAgain))
        }
    }

    @Test
    fun deniedOnceCanBeRequestedAgain() {
        assertEquals(CameraPermission.DENIED, cameraPermission(granted = false, asked = true, canAskAgain = true))
    }

    @Test
    fun deniedTwiceOnlyLeavesSettings() {
        assertEquals(
            CameraPermission.DENIED_FOREVER,
            cameraPermission(granted = false, asked = true, canAskAgain = false),
        )
    }
}
