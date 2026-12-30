package com.photomax.app.ui.dial

import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.Light
import com.photomax.app.camera.WhiteBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScalesTest {

    @Test
    fun isoOffersOnlyStandardValuesInsideTheRange() {
        // Un rango real empieza y termina en números raros.
        assertEquals(listOf(50, 64, 80, 100, 125, 160, 200, 250, 320, 400), isoScale(44..449)!!.values)
    }

    @Test
    fun isoEngravesFullStopsEvenIfTheRangeStartsBetweenThem() {
        assertEquals(listOf("100", "200", "400"), isoScale(64..500)!!.marks.engraved())
    }

    @Test
    fun shutterGoesFromFractionsToSeconds() {
        val marks = shutterScale(100_000_000L..2_000_000_000L)!!.marks

        assertEquals(
            listOf("1/10", "1/8", "1/6", "1/5", "1/4", "0,3 s", "0,4 s", "0,5 s", "0,6 s", "0,8 s", "1 s", "1,3 s", "1,6 s", "2 s"),
            marks.map { it.text },
        )
        assertEquals(listOf("8", "4", "0,5″", "1″", "2″"), marks.engraved())
    }

    @Test
    fun shutterValuesAreTheTimesTheyAnnounce() {
        val scale = shutterScale(8_000_000L..8_000_000L)!!

        assertEquals("1/125", scale.marks.single().text)
        assertEquals(8_000_000L, scale.values.single())
    }

    @Test
    fun aRangeWithoutStandardValuesHasNoScale() {
        assertNull(isoScale(101..120))
        assertNull(shutterScale(1L..2L))
    }

    @Test
    fun calibratedFocusIsReadInMetersFromNearToInfinity() {
        val scale = focusScale(FocusRange(nearestDiopters = 10f, isCalibrated = true))

        assertEquals(10f, scale.values.first())
        assertEquals(0f, scale.values.last())
        assertEquals("0,10 m", scale.marks.first().text)
        assertEquals("∞", scale.marks.last().text)
        assertEquals("1 m", scale.marks[90].text)
        assertEquals(listOf("0,1", "0,12", "0,15", "0,2", "0,3", "0,5", "1", "∞"), scale.marks.engraved())
    }

    @Test
    fun uncalibratedFocusDoesNotPromiseMeters() {
        val marks = focusScale(FocusRange(nearestDiopters = 10f, isCalibrated = false)).marks

        assertEquals("0", marks.first().text)
        assertEquals("7,5", marks[75].text)
        assertEquals("10", marks.last().text)
        assertEquals((0..10).map { it.toString() }, marks.engraved())
    }

    @Test
    fun focusNumbersNeverOverlap() {
        for (nearest in listOf(0.8f, 2f, 3.3f, 8f, 14f, 20f)) {
            val numbers = focusScale(FocusRange(nearest, isCalibrated = true)).marks.filter { it.engraving != null }
            val gaps = numbers.zipWithNext { a, b -> b.angle - a.angle }
            assertTrue("con $nearest dioptrías: $gaps", gaps.all { it >= 15f })
        }
    }

    @Test
    fun whiteBalanceStartsInAutoAndSkipsMissingLights() {
        val scale = whiteBalanceScale(setOf(Light.CLOUDY, Light.INCANDESCENT), kelvin = null)

        assertEquals(
            listOf(WhiteBalance.Auto, WhiteBalance.Preset(Light.INCANDESCENT), WhiteBalance.Preset(Light.CLOUDY)),
            scale.values,
        )
    }

    @Test
    fun kelvinComesAfterTheLightsInRoundHundreds() {
        val scale = whiteBalanceScale(setOf(Light.DAYLIGHT), kelvin = 2650..3049)

        assertEquals(listOf(2700, 2800, 2900, 3000).map(WhiteBalance::Kelvin), scale.values.drop(2))
        assertEquals("3000 K", scale.marks.last().text)
        assertEquals(listOf("3000"), scale.marks.engraved())
    }

    @Test
    fun aMeasuredValueFallsBetweenItsNeighbours() {
        val scale = isoScale(100..400)!!
        val (iso200, iso250) = listOf(200, 250).map { scale.marks[scale.values.indexOf(it)].angle }

        assertEquals(iso200, scale.angleOfLight(200.0), 0.001f)
        // A mitad de camino en luz, no en números: la raíz de 200 × 250.
        assertEquals((iso200 + iso250) / 2, scale.angleOfLight(223.607), 0.01f)
    }

    @Test
    fun aMeasuredValueOutsideTheScaleStopsAtTheEnd() {
        val iso = isoScale(100..400)!!
        val focus = focusScale(FocusRange(nearestDiopters = 10f, isCalibrated = true))

        assertEquals(iso.marks.first().angle, iso.angleOfLight(40.0))
        assertEquals(iso.marks.last().angle, iso.angleOfLight(9000.0))
        assertEquals(focus.marks.first().angle, focus.angleOfFocus(12f))
        assertEquals(focus.marks.last().angle, focus.angleOfFocus(0f))
    }

    @Test
    fun theNearestMarkWins() {
        val marks = listOf(0f, 10f, 20f).map { DialMark(it, "") }

        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(-5f, 4f, 6f, 10f, 16f, 99f).map(marks::nearestIndex))
    }

    @Test
    fun aTapGoesToTheNumberWithinReach() {
        val scale = isoScale(100..800)!!
        fun isoAt(angle: Float) = scale.values[scale.marks.tappedIndex(angle)]
        val iso400 = scale.marks[scale.values.indexOf(400)].angle

        assertEquals(listOf(400, 400, 400), listOf(iso400 - 8, iso400, iso400 + 8).map(::isoAt))
        // Con números muy separados, lejos de ellos vale la marca tocada.
        val focus = focusScale(FocusRange(nearestDiopters = 10f, isCalibrated = false))
        val between = focus.marks[5].angle
        assertEquals(5, focus.marks.tappedIndex(between))
    }

    private fun List<DialMark>.engraved() = mapNotNull { (it.engraving as? Engraving.Number)?.text }
}
