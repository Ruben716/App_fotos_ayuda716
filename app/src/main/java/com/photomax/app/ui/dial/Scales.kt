package com.photomax.app.ui.dial

import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.Light
import com.photomax.app.camera.WhiteBalance
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Un tercio de paso de luz. Tres dejan sitio justo para un número de cinco cifras. */
private const val DEGREES_PER_THIRD = 6.5f
private const val DEGREES_PER_FOCUS_STEP = 2.4f
private const val DEGREES_PER_LIGHT = 23f
private const val DEGREES_PER_100_KELVIN = 4f

/** Entre dos números del anillo, para que no se encimen. */
private const val MIN_DEGREES_BETWEEN_NUMBERS = 15f

// Va antes que las listas: los textos del obturador se escriben al crearlas.
private val DecimalComma = Locale.forLanguageTag("es")

private val STANDARD_ISO = listOf(
    25, 32, 40, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 4000,
    5000, 6400, 8000, 10000, 12800, 16000, 20000, 25600, 32000, 40000, 51200,
)

private class ShutterSpeed(val nanos: Long, val text: String, val engraved: String)

// Como en cualquier cámara: hasta 1/4 s en fracciones, que se graban sin el «1/», y de ahí en segundos.
private val STANDARD_SHUTTER = listOf(
    32000, 25000, 20000, 16000, 13000, 10000, 8000, 6400, 5000, 4000, 3200, 2500, 2000, 1600, 1250, 1000, 800, 640, 500,
    400, 320, 250, 200, 160, 125, 100, 80, 60, 50, 40, 30, 25, 20, 15, 13, 10, 8, 6, 5, 4,
).map { ShutterSpeed(1_000_000_000L / it, "1/$it", "$it") } + listOf(
    0.3, 0.4, 0.5, 0.6, 0.8, 1.0, 1.3, 1.6, 2.0, 2.5, 3.2, 4.0, 5.0, 6.0, 8.0, 10.0, 13.0, 15.0, 20.0, 25.0, 30.0, 40.0,
    50.0, 60.0,
).map { ShutterSpeed((it * 1_000_000_000).roundToLong(), "${decimal(it)} s", "${decimal(it)}″") }

/** `null` si ningún valor estándar cae dentro del rango: no habría nada que elegir. */
fun isoScale(range: IntRange): DialScale<Int>? =
    thirdStops(STANDARD_ISO, isFullStop = { (it - STANDARD_ISO.indexOf(100)) % 3 == 0 }, inRange = { it in range }) {
        Written(it.toString(), it.toString())
    }

/** `null` si ningún valor estándar cae dentro del rango. */
fun shutterScale(rangeNanos: LongRange): DialScale<Long>? {
    // La lista empieza en un paso entero: 1/32000.
    val speeds = thirdStops(STANDARD_SHUTTER, isFullStop = { it % 3 == 0 }, inRange = { it.nanos in rangeNanos }) {
        Written(it.text, it.engraved)
    } ?: return null
    return DialScale(speeds.values.map { it.nanos }, speeds.marks)
}

private class Written(val text: String, val engraved: String)

private fun <T> thirdStops(
    standard: List<T>,
    isFullStop: (index: Int) -> Boolean,
    inRange: (T) -> Boolean,
    write: (T) -> Written,
): DialScale<T>? {
    val available = standard.withIndex().filter { inRange(it.value) }.ifEmpty { return null }
    return DialScale(
        values = available.map { it.value },
        marks = available.mapIndexed { position, (index, value) ->
            val written = write(value)
            DialMark(
                angle = position * DEGREES_PER_THIRD,
                text = written.text,
                engraving = Engraving.Number(written.engraved).takeIf { isFullStop(index) },
            )
        },
    )
}

/** De lo más cercano a infinito, en pasos iguales de dioptrías: cada uno mueve el foco lo mismo. */
fun focusScale(range: FocusRange): DialScale<Float> {
    val steps = (range.nearestDiopters * 10).roundToInt().coerceIn(40, 100)
    val diopters = List(steps + 1) { range.nearestDiopters * (steps - it) / steps }
    val numbers = if (range.isCalibrated) distanceNumbers(diopters) else relativeNumbers(steps)
    return DialScale(
        values = diopters,
        marks = diopters.mapIndexed { index, value ->
            DialMark(
                angle = index * DEGREES_PER_FOCUS_STEP,
                text = if (range.isCalibrated) distanceText(value) else decimal(index * 10.0 / steps),
                engraving = numbers[index]?.let(Engraving::Number),
            )
        },
    )
}

private const val INFINITY = "∞"

private fun distanceText(diopters: Float): String {
    val meters = 1f / diopters
    return when {
        meters > 20f -> INFINITY
        meters >= 1f -> "${decimal(meters.toDouble())} m"
        else -> "%.2f m".format(DecimalComma, meters)
    }
}

/** Distancias redondas en metros, grabadas en el paso más cercano. */
private fun distanceNumbers(diopters: List<Float>): Map<Int, String> = buildMap {
    put(diopters.lastIndex, INFINITY)
    var previous = diopters.lastIndex
    for (meters in listOf(5.0, 2.0, 1.0, 0.7, 0.5, 0.4, 0.3, 0.2, 0.15, 0.12, 0.1, 0.08, 0.07, 0.06, 0.05)) {
        if (1 / meters > diopters.first() + 0.05f) break
        val index = diopters.indices.minBy { abs(diopters[it] - 1 / meters) }
        if ((previous - index) * DEGREES_PER_FOCUS_STEP >= MIN_DEGREES_BETWEEN_NUMBERS) {
            put(index, decimal(meters))
            previous = index
        }
    }
}

/** Sin calibrar no hay metros: de 0, lo más cerca, a 10, lo más lejos. */
private fun relativeNumbers(steps: Int): Map<Int, String> =
    (0..10).associate { (it * steps / 10f).roundToInt() to it.toString() }

/** Auto, las luces que tenga el equipo y, si los admite, los kelvin. */
fun whiteBalanceScale(lights: Set<Light>, kelvin: IntRange?): DialScale<WhiteBalance> {
    val balances = mutableListOf<WhiteBalance>(WhiteBalance.Auto)
    val marks = mutableListOf(DialMark(0f, "", Engraving.Automatic))
    for (light in Light.entries.filter { it in lights }) {
        balances += WhiteBalance.Preset(light)
        marks += DialMark(marks.last().angle + DEGREES_PER_LIGHT, "", Engraving.Symbol(light))
    }
    if (kelvin != null) {
        val hundreds = (kelvin.first + 99) / 100..kelvin.last / 100
        val start = marks.last().angle + DEGREES_PER_LIGHT
        for ((position, hundred) in hundreds.withIndex()) {
            balances += WhiteBalance.Kelvin(hundred * 100)
            marks += DialMark(
                angle = start + position * DEGREES_PER_100_KELVIN,
                text = "${hundred * 100} K",
                engraving = Engraving.Number("${hundred * 100}").takeIf { hundred % 5 == 0 },
            )
        }
    }
    return DialScale(balances, marks)
}

/** Ángulo de un valor que cae entre dos marcas. La luz se cuenta en pasos, así que se reparte en logaritmo. */
internal fun DialScale<Number>.angleOfLight(value: Double): Float = angleBetween(value, values.map { it.toDouble() }, ::ln)

internal fun DialScale<Float>.angleOfFocus(diopters: Float): Float =
    angleBetween(diopters.toDouble(), values.map { it.toDouble() }) { it }

private fun DialScale<*>.angleBetween(value: Double, values: List<Double>, spread: (Double) -> Double): Float {
    // El enfoque va de más a menos dioptrías; la luz, de menos a más.
    val isAscending = values.first() <= values.last()
    val next = values.indexOfFirst { if (isAscending) it >= value else it <= value }
    if (next == 0) return marks.first().angle
    if (next < 0) return marks.last().angle
    val from = spread(values[next - 1])
    val fraction = (spread(value) - from) / (spread(values[next]) - from)
    return marks[next - 1].angle + (marks[next].angle - marks[next - 1].angle) * fraction.toFloat()
}

/** Sin decimales de más y siempre con coma, aunque el celular use punto. */
internal fun decimal(value: Double): String =
    if (value < 1) "%.2f".format(DecimalComma, value).trimEnd('0').trimEnd(',')
    else "%.1f".format(DecimalComma, value).removeSuffix(",0")
