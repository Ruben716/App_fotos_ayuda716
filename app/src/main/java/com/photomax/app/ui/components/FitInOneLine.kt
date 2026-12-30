package com.photomax.app.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import kotlin.math.min

/**
 * Letra de tamaño [largest] o, si así el texto no cabe en una línea, la más grande con la que quepa.
 *
 * Mide una vez, o dos si no cabe. `TextAutoSize.StepBased` prueba unos siete tamaños con cada texto, y al girar el
 * anillo el valor cambia en cada marca: era lo más caro de cada cuadro.
 */
internal data class FitInOneLine(private val largest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val layout = performLayout(constraints, text, largest)
        if (!layout.hasVisualOverflow) return largest
        // Las medidas crecen parejo con la letra; el 2 % es por el redondeo.
        val line = layout.multiParagraph
        val fit = min(constraints.maxWidth / line.maxIntrinsicWidth, constraints.maxHeight / line.height)
        return (largest.toPx() * fit * 0.98f).toSp()
    }
}
