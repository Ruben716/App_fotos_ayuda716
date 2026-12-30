package com.photomax.app.ui.dial

import com.photomax.app.camera.Light
import kotlin.math.abs

/** Una posición del anillo. */
data class DialMark(
    /** Grados desde la primera posición. */
    val angle: Float,
    /** El valor como se lee fuera del anillo: «1/125», «0,35 m». Vacío en las luces, que se nombran en strings.xml. */
    val text: String,
    /** Lo que va grabado; `null` en las marcas intermedias. */
    val engraving: Engraving? = null,
)

sealed interface Engraving {
    data class Number(val text: String) : Engraving

    data class Symbol(val light: Light) : Engraving

    data object Automatic : Engraving
}

/** Los valores que ofrece un control y dónde queda cada uno en el anillo, de menor a mayor ángulo. */
class DialScale<out T>(val values: List<T>, val marks: List<DialMark>) {
    init {
        require(values.isNotEmpty() && values.size == marks.size)
    }
}

/** La marca más cercana a [angle]. */
fun List<DialMark>.nearestIndex(angle: Float): Int {
    val next = binarySearchBy(angle) { it.angle }.let { if (it >= 0) return it else -it - 1 }
    return when (next) {
        0 -> 0
        size -> lastIndex
        else -> if (angle - this[next - 1].angle < this[next].angle - angle) next - 1 else next
    }
}

/** Lo que se quiso tocar en [angle]: un número, si hay uno al alcance del dedo, o la marca más cercana. */
fun List<DialMark>.tappedIndex(angle: Float): Int {
    val number = indices.filter { this[it].engraving != null }.minByOrNull { abs(this[it].angle - angle) }
    return number?.takeIf { abs(this[it].angle - angle) < FINGER_DEGREES } ?: nearestIndex(angle)
}

private const val FINGER_DEGREES = 9f
