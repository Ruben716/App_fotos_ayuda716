package com.photomax.app.camera

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** El histograma con la cámara de verdad. Se salta en los equipos que no pueden calcularlo. */
class LiveHistogramTest : EngineTest() {

    /** Que el equipo diga que soporta la combinación no basta: hay que enlazarla y tomar una foto con ella. */
    @Test
    fun theHistogramWorksWithEveryFormatThatOffersIt() = runBlocking<Unit> {
        val engine = engineWithViewfinder()
        val formats = engine.lenses().getValue(Lens.BACK).histogramFormats
        assumeTrue("La cámara no permite analizar la imagen", formats.isNotEmpty())
        openCamera(engine, Lens.BACK)
        engine.awaitReady()
        assertNull(engine.histogram.value)

        for (format in formats) {
            var previous: Histogram? = null
            onMain {
                previous = engine.histogram.value
                engine.applyOutputs(CameraOutputs(format, histogram = true))
            }
            val histogram = engine.histogram.await { it != null && it !== previous }!!
            assertEquals(1f, maxOf(histogram.red.max(), histogram.green.max(), histogram.blue.max()))
            shoot(engine)
        }

        onMain { engine.applyOutputs(CameraOutputs()) }
        assertNull(engine.histogram.value)
    }
}
