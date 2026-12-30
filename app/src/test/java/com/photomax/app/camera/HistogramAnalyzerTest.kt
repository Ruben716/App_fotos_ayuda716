package com.photomax.app.camera

import androidx.camera.core.ImageProxy.PlaneProxy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class HistogramAnalyzerTest {

    @Test
    fun `lo negro queda a la izquierda y lo blanco a la derecha`() {
        val black = grayHistogram { _, _ -> 0 }
        val white = grayHistogram { _, _ -> 255 }

        for (bars in listOf(black.red, black.green, black.blue)) assertEquals(listOf(0), bars.used())
        for (bars in listOf(white.red, white.green, white.blue)) assertEquals(listOf(LAST), bars.used())
        assertEquals(1f, black.red.first())
        assertEquals(1f, white.red.last())
    }

    @Test
    fun `un gris cae en el mismo sitio en los tres colores`() {
        val gray = grayHistogram { _, _ -> 128 }

        for (bars in listOf(gray.red, gray.green, gray.blue)) assertEquals(listOf(32), bars.used())
    }

    @Test
    fun `cada color va a su canal`() {
        // Rojo, verde y azul puros en JFIF.
        val red = histogram(y = { _, _ -> 76 }, u = { _, _ -> 85 }, v = { _, _ -> 255 })
        val green = histogram(y = { _, _ -> 150 }, u = { _, _ -> 44 }, v = { _, _ -> 21 })
        val blue = histogram(y = { _, _ -> 29 }, u = { _, _ -> 255 }, v = { _, _ -> 107 })

        assertEquals(listOf(listOf(LAST), listOf(0), listOf(0)), red.usedBars())
        assertEquals(listOf(listOf(0), listOf(LAST), listOf(0)), green.usedBars())
        assertEquals(listOf(listOf(0), listOf(0), listOf(LAST)), blue.usedBars())
    }

    @Test
    fun `lo quemado no aplasta el resto`() {
        // Nueve de cada diez puntos en blanco puro y los demás en un gris.
        val burned = grayHistogram { _, column -> if (column % 20 < 18) 255 else 100 }

        assertEquals(1f, burned.green[25])
        assertEquals(1f, burned.green.last())
    }

    @Test
    fun `unos puntos sueltos no parecen un pico`() {
        val almostBlack = grayHistogram { row, column -> if (row == 0 && column < 8) 100 else 0 }

        assertTrue("${almostBlack.green[25]}", almostBlack.green[25] in 0.001f..0.1f)
    }

    @Test
    fun `el relleno de las filas y los colores intercalados no cambian la cuenta`() {
        val scene = { row: Int, column: Int -> (row * 3 + column * 5) % 256 }
        val packed = histogram(scene, scene, scene)
        val padded = histogram(scene, scene, scene, padding = 32, colorStride = 2)

        assertArrayEquals(packed.red, padded.red, 0f)
        assertArrayEquals(packed.green, padded.green, 0f)
        assertArrayEquals(packed.blue, padded.blue, 0f)
    }

    private fun Histogram.usedBars() = listOf(red.used(), green.used(), blue.used())

    private fun FloatArray.used(): List<Int> = indices.filter { this[it] > 0f }

    private fun grayHistogram(y: (row: Int, column: Int) -> Int) = histogram(y, u = { _, _ -> 128 }, v = { _, _ -> 128 })

    private fun histogram(
        y: (row: Int, column: Int) -> Int,
        u: (row: Int, column: Int) -> Int,
        v: (row: Int, column: Int) -> Int,
        padding: Int = 0,
        colorStride: Int = 1,
    ) = histogramOf(
        y = FakePlane(WIDTH, HEIGHT, padding, pixelStride = 1, y),
        u = FakePlane(WIDTH / 2, HEIGHT / 2, padding, colorStride, u),
        v = FakePlane(WIDTH / 2, HEIGHT / 2, padding, colorStride, v),
        width = WIDTH,
        height = HEIGHT,
    )

    /** Un plano como los de la cámara. Lo que no es imagen vale 77, para que se note si alguien lo lee. */
    private class FakePlane(
        width: Int,
        height: Int,
        padding: Int,
        override val pixelStride: Int,
        value: (row: Int, column: Int) -> Int,
    ) : PlaneProxy {
        override val rowStride = width * pixelStride + padding
        private val bytes = ByteArray(rowStride * height) { 77 }

        init {
            for (row in 0 until height) {
                for (column in 0 until width) bytes[row * rowStride + column * pixelStride] = value(row, column).toByte()
            }
        }

        override val buffer: ByteBuffer = ByteBuffer.wrap(bytes)
    }

    private companion object {
        const val WIDTH = 160
        const val HEIGHT = 120
        const val LAST = 63
    }
}
