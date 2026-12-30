package com.photomax.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.photomax.app.camera.Histogram

/** Cuadrícula de tercios. */
@Composable
internal fun ThirdsGrid(modifier: Modifier = Modifier) = Canvas(modifier) {
    // Un filo oscuro por debajo la mantiene visible sobre un cielo claro.
    for ((color, width) in listOf(Color.Black.copy(alpha = 0.28f) to 2.5.dp, Color.White.copy(alpha = 0.7f) to 1.dp)) {
        for (third in 1..2) {
            val x = size.width * third / 3
            val y = size.height * third / 3
            drawLine(color, Offset(x, 0f), Offset(x, size.height), width.toPx())
            drawLine(color, Offset(0f, y), Offset(size.width, y), width.toPx())
        }
    }
}

private val HistogramRed = Color(0xFFE85A5A)
private val HistogramGreen = Color(0xFF4FCB74)
private val HistogramBlue = Color(0xFF5A8CF0)

/**
 * De negro a la izquierda a blanco a la derecha, con un color por canal; donde coinciden los tres se ve blanco.
 *
 * [histogram] se lee al dibujar: llega varias veces por segundo y no hace falta recomponer nada.
 */
@Composable
internal fun HistogramPanel(histogram: () -> Histogram?, modifier: Modifier = Modifier) = Spacer(
    modifier
        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
        .padding(horizontal = 8.dp, vertical = 8.dp)
        .size(width = 116.dp, height = 52.dp)
        // Capa propia, para que los colores se sumen entre sí y no con la imagen de atrás.
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawBehind {
            val shown = histogram() ?: return@drawBehind
            for ((bars, color) in listOf(
                shown.red to HistogramRed,
                shown.green to HistogramGreen,
                shown.blue to HistogramBlue,
            )) {
                val outline = Path().apply {
                    moveTo(0f, size.height)
                    bars.forEachIndexed { index, bar ->
                        // Un hilo de alto como mínimo: marca la base aunque no haya nada en ese tono.
                        val height = (bar * size.height).coerceAtLeast(1.dp.toPx())
                        lineTo(size.width * index / bars.lastIndex, size.height - height)
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(outline, color, blendMode = BlendMode.Plus)
            }
        },
)
