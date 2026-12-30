package com.photomax.app.camera

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.ImageProxy.PlaneProxy

private const val BARS = 64
private const val TONES_PER_BAR = 256 / BARS

/** Entrega el histograma de lo que se ve, como mucho quince veces por segundo: más no se nota y gasta batería. */
internal class HistogramAnalyzer(private val onHistogram: (Histogram) -> Unit) : ImageAnalysis.Analyzer {
    private var lastAt = 0L

    override fun analyze(image: ImageProxy) {
        image.use {
            val now = SystemClock.elapsedRealtime()
            if (now - lastAt < INTERVAL_MILLIS) return
            lastAt = now
            val (y, u, v) = image.planes
            onHistogram(histogramOf(y, u, v, image.width, image.height))
        }
    }

    private companion object {
        const val INTERVAL_MILLIS = 66L
    }
}

/**
 * Cuenta los tonos de una imagen YUV_420_888 como la entrega la cámara: BT.601 con todo el rango, de 0 a 255 (JFIF).
 *
 * Mira un punto de cada cuatro, los mismos de los que la imagen guarda el color.
 */
internal fun histogramOf(y: PlaneProxy, u: PlaneProxy, v: PlaneProxy, width: Int, height: Int): Histogram {
    val light = Samples(y)
    val blueness = Samples(u)
    val redness = Samples(v)
    val red = IntArray(BARS)
    val green = IntArray(BARS)
    val blue = IntArray(BARS)
    for (row in 0 until height / 2) {
        for (column in 0 until width / 2) {
            val tone = light[row * 2, column * 2]
            val towardsBlue = blueness[row, column] - 128
            val towardsRed = redness[row, column] - 128
            red.count(tone + 1.402f * towardsRed)
            green.count(tone - 0.344f * towardsBlue - 0.714f * towardsRed)
            blue.count(tone + 1.772f * towardsBlue)
        }
    }

    // Los extremos no entran en la escala: un cielo quemado dejaría todo lo demás a ras del suelo. Y la escala no baja
    // del promedio, para que unos pocos puntos sueltos no parezcan un pico.
    val tallest = listOf(red, green, blue).maxOf { counts -> counts.slice(1 until BARS - 1).max() }
    val scale = maxOf(tallest, width / 2 * (height / 2) / BARS, 1)
    fun IntArray.toBars() = FloatArray(BARS) { (this[it].toFloat() / scale).coerceAtMost(1f) }
    return Histogram(red.toBars(), green.toBars(), blue.toBars())
}

private fun IntArray.count(tone: Float) {
    this[tone.toInt().coerceIn(0, 255) / TONES_PER_BAR]++
}

/** Los valores de un plano. Sus datos se guardan aparte: pedírselos a la imagen en cada punto sería lento. */
private class Samples(plane: PlaneProxy) {
    private val bytes = plane.buffer
    private val rowStride = plane.rowStride
    private val pixelStride = plane.pixelStride

    operator fun get(row: Int, column: Int): Int = bytes.get(row * rowStride + column * pixelStride).toInt() and 0xFF
}
