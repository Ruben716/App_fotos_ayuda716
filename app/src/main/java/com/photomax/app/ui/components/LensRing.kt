package com.photomax.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photomax.app.camera.Light
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.ControlState
import com.photomax.app.ui.dial.Engraving
import com.photomax.app.ui.dial.tappedIndex
import com.photomax.app.ui.theme.Chalk
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Hasta dónde se ven las marcas a cada lado del índice, en grados, y en cuántos se desvanecen. */
private const val VISIBLE_DEGREES = 98f
private const val FADE_DEGREES = 38f

/** Las estrías llegan más lejos, hasta perderse en el borde de abajo. */
private const val GRIP_DEGREES = 116f
private const val GRIP_SPACING = 1.9f

/** Lo que gira el grabado mientras aparece. */
private const val REVEAL_DEGREES = 24f

/**
 * El único dial de la app, dibujado como un lente visto de frente: el anillo lleva grabados los valores del control
 * activo y vale el que queda bajo el índice. Dos toques lo devuelven a Auto.
 *
 * Ocupa todo el espacio que le den, con el centro del lente a [RingSize.radius] del borde de arriba.
 */
@Composable
internal fun LensRing(
    dial: ControlState?,
    ringSize: RingSize,
    enabled: Boolean,
    onTurn: (Control, index: Int) -> Unit,
    onBackToAuto: (Control) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // Hasta que la cámara informa un valor no se sabe dónde poner el anillo: se ve liso.
    val target = dial?.angle
    val marks = dial?.marks.orEmpty()
    val ring = remember(marks, target == null) { target?.let { RingState(scope, marks, it) } }
    LaunchedEffect(ring, target, ring?.isTurning) { if (target != null) ring?.follow(target) }
    // Al cambiar de control, el impulso que llevaba el anillo se queda en el anterior.
    DisposableEffect(ring) { onDispose { ring?.stop() } }

    val haptics = LocalHapticFeedback.current
    val currentOnTurn by rememberUpdatedState(onTurn)
    val currentOnBackToAuto by rememberUpdatedState(onBackToAuto)
    val gestures = if (dial == null || ring == null || !enabled) Modifier else {
        val control = dial.control
        val onMark = { index: Int ->
            val isNumber = marks[index].engraving != null
            haptics.performHapticFeedback(
                if (isNumber) HapticFeedbackType.SegmentTick else HapticFeedbackType.SegmentFrequentTick,
            )
            currentOnTurn(control, index)
        }
        Modifier
            .pointerInput(ring, ringSize) {
                detectTapGestures(
                    onTap = { if (isOnRing(it, ringSize)) onMark(marks.tappedIndex(ring.angle + turnAt(it, ringSize))) },
                    onDoubleTap = { if (isOnRing(it, ringSize)) currentOnBackToAuto(control) },
                )
            }
            .pointerInput(ring, ringSize) { detectTurns(ring, ringSize, onMark) }
    }

    val semantics = if (dial == null) Modifier else {
        Modifier.sliderSemantics(stringResource(dial.control.fullName), dial.mark.readout(), dial, enabled, onTurn)
    }

    val strength by animateFloatAsState(if (enabled) 1f else 0.35f, label = "fuerza")
    val color by animateColorAsState(dial?.color ?: Chalk, label = "color")
    val engraving = rememberEngraving(dial.takeIf { ring != null }, ringSize)
    val reveal = remember(engraving) { Animatable(0f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(durationMillis = 380)) }

    Box(
        modifier
            .then(semantics)
            // Girar desde el borde de la pantalla no debe contar como el gesto de volver.
            .systemGestureExclusion()
            .then(gestures),
    ) {
        // En capas: al girar solo se redibuja el grabado.
        Canvas(Modifier.matchParentSize().graphicsLayer()) { drawBarrel(ringCenter(ringSize), ringSize) }
        Canvas(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, ringSize.radius.toPx() / size.height)
                    // Las estrías son iguales entre sí: basta con rotar lo que hay de una a la siguiente.
                    rotationZ = -(ring?.angle ?: 0f).mod(GRIP_SPACING)
                },
        ) { drawGrip(ringCenter(ringSize), ringSize) }
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val center = ringCenter(ringSize)
            if (ring != null) {
                drawEngraving(center, ringSize, engraving, ring.angle, color, reveal.value, strength)
                drawIndex(center, ringSize, color.copy(alpha = reveal.value * strength))
            }
            drawFadeToEdge(center)
        }
    }
}

/** Para el lector de pantalla el anillo es un control deslizante con un paso por marca. */
private fun Modifier.sliderSemantics(
    name: String,
    value: String,
    dial: ControlState,
    enabled: Boolean,
    onTurn: (Control, index: Int) -> Unit,
) = semantics {
    contentDescription = name
    stateDescription = value
    val index = dial.mark?.let(dial.marks::indexOf) ?: 0
    val range = 0f..dial.marks.lastIndex.toFloat()
    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), range, (dial.marks.size - 2).coerceAtLeast(0))
    if (enabled) {
        setProgress { target ->
            onTurn(dial.control, target.roundToInt().coerceIn(dial.marks.indices))
            true
        }
    } else {
        disabled()
    }
}

// Gestos

private fun PointerInputScope.isOnRing(point: Offset, ring: RingSize): Boolean {
    val distance = (point - Offset(size.width / 2f, ring.radius.toPx())).getDistance()
    // Un poco más ancho que lo dibujado, para el pulgar.
    return distance > (ring.glass - 6.dp).toPx() && distance < (ring.radius + 12.dp).toPx()
}

/** Grados desde el índice hasta [point], en el sentido del reloj. */
private fun PointerInputScope.turnAt(point: Offset, ring: RingSize): Float =
    atan2(point.x - size.width / 2f, ring.radius.toPx() - point.y).toDegrees()

private suspend fun PointerInputScope.detectTurns(ring: RingState, ringSize: RingSize, onMark: (index: Int) -> Unit) {
    val center = Offset(size.width / 2f, ringSize.radius.toPx())
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!isOnRing(down.position, ringSize)) return@awaitEachGesture
        // Un dedo encima detiene el anillo si todavía se estaba deslizando.
        val wasGliding = ring.isTurning
        if (wasGliding) {
            ring.grab()
            // Y solo lo detiene: no cuenta como toque en un número.
            down.consume()
        }
        var speed = 0f
        try {
            val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (start != null) {
                val tracker = VelocityTracker()
                var position = start.position
                if (!wasGliding) ring.grab()
                drag(start.id) { change ->
                    change.consume()
                    tracker.addPointerInputChange(change)
                    position = change.position
                    ring.turnBy(-degreesBetween(change.previousPosition - center, position - center), onMark)
                }
                // Levantar el dedo también cuenta: si antes se quedó quieto, no hay impulso.
                currentEvent.changes.find { it.changedToUpIgnoreConsumed() }?.let(tracker::addPointerInputChange)
                speed = degreesPerSecond(position - center, tracker.calculateVelocity().run { Offset(x, y) })
            }
        } finally {
            if (ring.isTurning) ring.release(-speed, onMark)
        }
    }
}

/** Giro de [from] a [to] alrededor del centro; positivo en el sentido del reloj. */
private fun degreesBetween(from: Offset, to: Offset): Float =
    atan2(from.x * to.y - from.y * to.x, from.x * to.x + from.y * to.y).toDegrees()

private fun degreesPerSecond(position: Offset, velocity: Offset): Float =
    ((position.x * velocity.y - position.y * velocity.x) / position.getDistanceSquared()).toDegrees()

private fun Float.toDegrees() = this * 180f / PI.toFloat()

private fun Float.toRadians() = this * PI.toFloat() / 180f

// Dibujo

private fun DrawScope.ringCenter(ring: RingSize) = Offset(size.width / 2, ring.radius.toPx())

private val Metal = arrayOf(
    0f to Color(0xFF101113),
    0.68f to Color(0xFF101113),
    0.85f to Color(0xFF191A1D),
    0.94f to Color(0xFF1E1F23),
    1f to Color(0xFF0C0D0E),
)

/** Brillo que no gira con el anillo: la luz viene siempre de arriba. Empieza en el índice y da la vuelta. */
private val Sheen = arrayOf(
    0f to 0f, 0.06f to 0.05f, 0.13f to 0.11f, 0.2f to 0.03f, 0.3f to 0f,
    0.7f to 0f, 0.78f to 0.02f, 0.86f to 0.09f, 0.94f to 0.045f, 1f to 0f,
).map { (turn, alpha) -> turn to Color.White.copy(alpha = alpha) }.toTypedArray()

private fun DrawScope.drawBarrel(center: Offset, ring: RingSize) {
    val radius = ring.radius.toPx()
    val glass = ring.glass.toPx()
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF0E0F11), Color(0xFF070708), Color(0xFF020202)), center, glass),
        glass,
        center,
    )
    val band = Stroke(radius - glass)
    val middle = (radius + glass) / 2
    drawCircle(Brush.radialGradient(*Metal, center = center, radius = radius), middle, center, style = band)
    rotate(-90f, center) { drawCircle(Brush.sweepGradient(*Sheen, center = center), middle, center, style = band) }

    val hairline = 1.dp.toPx()
    val groove = radius - ring.grip.toPx()
    drawCircle(Color.White.copy(alpha = 0.18f), radius - hairline / 2, center, style = Stroke(hairline))
    drawCircle(Color.Black, groove, center, style = Stroke(2 * hairline))
    drawCircle(Color.White.copy(alpha = 0.08f), groove - 1.5f * hairline, center, style = Stroke(hairline))
    drawCircle(Color.White.copy(alpha = 0.15f), glass, center, style = Stroke(hairline))
}

/** Estrías del borde, que brillan solo donde les da la luz. */
private fun DrawScope.drawGrip(center: Offset, ring: RingSize) {
    val outer = ring.radius.toPx() - 1.5.dp.toPx()
    val inner = (ring.radius - ring.grip).toPx() + 2.dp.toPx()
    var turn = -GRIP_DEGREES
    // Una de más, para que al rotar no falte ninguna.
    while (turn < GRIP_DEGREES + GRIP_SPACING) {
        val light = 0.12f + 0.24f * glint(turn + 34f, 6) + 0.18f * glint(turn - 46f, 8)
        val direction = Offset(sin(turn.toRadians()), -cos(turn.toRadians()))
        drawLine(
            color = Color.White.copy(alpha = light),
            start = center + direction * outer,
            end = center + direction * inner,
            strokeWidth = 1.3.dp.toPx(),
        )
        turn += GRIP_SPACING
    }
}

private fun glint(degrees: Float, sharpness: Int) = cos(degrees.toRadians()).coerceAtLeast(0f).pow(sharpness)

private class EngravedMark(val angle: Float, val number: TextLayoutResult?, val symbol: Painter?) {
    val isMajor = number != null || symbol != null
}

@Composable
private fun rememberEngraving(dial: ControlState?, ring: RingSize): List<EngravedMark> {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val base = MaterialTheme.typography.titleMedium
    val style = remember(density, base, ring) {
        // En un lente chico, o con letra grande, los números de al lado se tocarían.
        val largest = with(density) { (ring.radius * 0.087f).toSp() }
        base.copy(
            fontSize = min(base.fontSize.value, largest.value).sp,
            // Sin esto las cifras tiemblan al girar.
            textMotion = TextMotion.Animated,
        )
    }
    val symbols = Light.entries.associateWith { painterResource(it.icon) }
    return remember(dial?.marks, measurer, style) {
        dial?.marks.orEmpty().map { mark ->
            val text = when (val engraving = mark.engraving) {
                is Engraving.Number -> engraving.text
                Engraving.Automatic -> "A"
                else -> null
            }
            EngravedMark(
                angle = mark.angle,
                number = text?.let { measurer.measure(it, style) },
                symbol = (mark.engraving as? Engraving.Symbol)?.let { symbols.getValue(it.light) },
            )
        }
    }
}

private fun DrawScope.drawEngraving(
    center: Offset,
    ring: RingSize,
    marks: List<EngravedMark>,
    angle: Float,
    color: Color,
    reveal: Float,
    strength: Float,
) {
    for (mark in marks) {
        val turn = mark.angle - angle + (1 - reveal) * REVEAL_DEGREES
        if (abs(turn) >= VISIBLE_DEGREES) continue
        val alpha = ((VISIBLE_DEGREES - abs(turn)) / FADE_DEGREES).coerceAtMost(1f) * reveal * strength
        // Solo toma color la que está pasando bajo el índice.
        val closeness = (1 - abs(turn) / 5f).coerceAtLeast(0f)
        val tint = if (closeness > 0) lerp(Chalk, color, closeness) else Chalk
        rotate(turn, center) {
            val top = center.y - ring.tickStart.toPx()
            drawLine(
                color = tint.copy(alpha = alpha * if (mark.isMajor) 0.9f else 0.45f + 0.45f * closeness),
                start = Offset(center.x, top),
                end = Offset(center.x, top + ring.tickLength.toPx() * if (mark.isMajor) 1f else 0.6f),
                strokeWidth = if (mark.isMajor) 2.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val middle = Offset(center.x, center.y - ring.numbers.toPx())
            scale(1 + 0.14f * closeness, middle) {
                mark.number?.let {
                    drawText(it, tint, middle - Offset(it.size.width / 2f, it.size.height / 2f), alpha = alpha)
                }
                mark.symbol?.let {
                    val side = 21.dp.toPx()
                    translate(middle.x - side / 2, middle.y - side / 2) {
                        with(it) { draw(Size(side, side), alpha, ColorFilter.tint(tint)) }
                    }
                }
            }
        }
    }
}

/** El índice: un triángulo fijo en el vidrio que señala la marca que vale. */
private fun DrawScope.drawIndex(center: Offset, ring: RingSize, color: Color) {
    val tip = center.y - ring.glass.toPx() + 3.dp.toPx()
    val triangle = Path().apply {
        moveTo(center.x, tip)
        relativeLineTo(5.5.dp.toPx(), 8.dp.toPx())
        relativeLineTo(-11.dp.toPx(), 0f)
        close()
    }
    drawPath(triangle, color)
}

/** El lente se pierde en negro hacia el borde de abajo, donde van los botones del sistema. */
private fun DrawScope.drawFadeToEdge(center: Offset) {
    val start = center.y + 30.dp.toPx()
    if (size.height <= start) return
    drawRect(
        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), start, size.height),
        topLeft = Offset(0f, start),
        size = Size(size.width, size.height - start),
    )
}
