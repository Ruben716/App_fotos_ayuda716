package com.photomax.app.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/** Medidas del lente. Todo sale del radio, que depende del sitio que deje la pantalla. */
internal data class RingSize(val radius: Dp) {
    private val band = (radius * 0.31f).coerceIn(48.dp, 60.dp)
    val grip = band * 0.18f

    /** Radio del vidrio, donde van el valor y el disparador. */
    val glass = radius - band
    val tickStart = radius - band * 0.26f
    val tickLength = band * 0.18f
    val numbers = radius - band * 0.7f
}

/**
 * Reparto de la pantalla: la imagen en 3:4 arriba y, abajo, los ajustes y el lente. El lente crece hasta donde deje
 * la imagen; si la pantalla es tan baja que no llega a su tamaño mínimo, es la imagen la que se achica.
 *
 * @param height de la barra de estado para abajo, con la barra de navegación incluida
 * @param bottomInset lo que ocupa la barra de navegación
 */
internal class ScreenPlan(width: Dp, height: Dp, bottomInset: Dp) {
    val ring = RingSize(
        radius = (height - TABS_AREA - CENTER_TO_EDGE - bottomInset - width * 4 / 3)
            .coerceAtLeast(MIN_RADIUS)
            .coerceAtMost(min(MAX_RADIUS, width / 2 - 12.dp)),
    )

    /** Del borde de arriba de los ajustes al centro del lente. */
    val lensCenter = TABS_AREA + ring.radius

    /** De los ajustes al borde de la pantalla. */
    val deckHeight = lensCenter + CENTER_TO_EDGE + bottomInset

    val imageHeight = min(width * 4 / 3, height - deckHeight)

    val shutter = (ring.glass * 0.55f).coerceIn(62.dp, 74.dp)

    /** Lo que se mueven a cada lado del disparador los botones que van dentro del lente. */
    val sideButtons = (ring.glass + shutter / 2) / 2

    companion object {
        /** Los ajustes con su aire arriba y abajo. */
        val TABS_AREA = 66.dp

        /** Del centro del disparador a la barra de navegación. */
        private val CENTER_TO_EDGE = 48.dp
        private val MIN_RADIUS = 148.dp
        private val MAX_RADIUS = 200.dp
    }
}
