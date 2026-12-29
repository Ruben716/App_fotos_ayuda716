package com.photomax.app.ui.components

import androidx.camera.viewfinder.core.FocusState
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusTouchTest {

    private val first = Offset(10f, 20f)
    private val second = Offset(300f, 400f)

    @Test
    fun followsTheTouchUntilItsResult() {
        val searching = null.after(first, FocusState.STARTED)
        assertEquals(FocusTouch(first, FocusPhase.SEARCHING), searching)
        assertEquals(FocusTouch(first, FocusPhase.FOCUSED), searching.after(first, FocusState.FOCUSED))
        assertEquals(FocusTouch(first, FocusPhase.MISSED), searching.after(first, FocusState.NOT_FOCUSED))
        assertEquals(FocusTouch(first, FocusPhase.MISSED), searching.after(first, FocusState.FAILED))
    }

    @Test
    fun ignoresTheLateResultOfAnEarlierTouch() {
        val current = null.after(first, FocusState.STARTED).after(second, FocusState.STARTED)
        assertEquals(current, current.after(first, FocusState.FOCUSED))
        assertEquals(FocusTouch(second, FocusPhase.FOCUSED), current.after(second, FocusState.FOCUSED))
    }

    @Test
    fun showsNothingWhenTheMarkIsAlreadyGone() {
        assertNull(null.after(first, FocusState.FOCUSED))
        assertNull(null.after(first, FocusState.NOT_FOCUSED))
    }
}
