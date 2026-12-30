package com.photomax.app.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPlanTest {

    /** Las alturas van sin la barra de estado. */
    private val s21Ultra = ScreenPlan(width = 411.dp, height = 878.dp, bottomInset = 24.dp)
    private val s21UltraWithButtons = ScreenPlan(width = 411.dp, height = 878.dp, bottomInset = 48.dp)
    private val small = ScreenPlan(width = 360.dp, height = 616.dp, bottomInset = 48.dp)
    private val tablet = ScreenPlan(width = 800.dp, height = 1256.dp, bottomInset = 24.dp)

    @Test
    fun theImageTakesTheWholeWidth() {
        assertEquals(548.dp, s21Ultra.imageHeight)
        assertEquals(548.dp, s21UltraWithButtons.imageHeight)
    }

    @Test
    fun theLensGivesWayToTheSystemButtons() {
        assertEquals(24.dp, s21Ultra.ring.radius - s21UltraWithButtons.ring.radius)
    }

    @Test
    fun onAShortScreenTheImageShrinksInsteadOfTheLens() {
        assertEquals(148.dp, small.ring.radius)
        assertTrue(small.imageHeight > 280.dp)
    }

    @Test
    fun everythingFits() {
        for ((plan, height) in listOf(s21Ultra to 878, s21UltraWithButtons to 878, small to 616, tablet to 1256)) {
            assertTrue(plan.imageHeight + plan.deckHeight <= height.dp)
            // Dentro del lente: los botones de al lado no tocan ni el disparador ni el anillo.
            assertTrue(plan.sideButtons - 24.dp > plan.shutter / 2)
            assertTrue(plan.sideButtons + 24.dp < plan.ring.glass)
        }
    }
}
