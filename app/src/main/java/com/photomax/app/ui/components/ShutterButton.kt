package com.photomax.app.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.ui.theme.DeepMint
import com.photomax.app.ui.theme.Mint
import com.photomax.app.ui.theme.Paper
import com.photomax.app.ui.theme.PressedMint
import com.photomax.app.ui.theme.Steel
import kotlin.math.abs

private val PillSize = DpSize(128.dp, 72.dp)
private val EdgeWidth = 2.dp
private val MarkWidth = 4.dp
private val TickWidth = 3.dp
private val TickHeight = 14.dp
private val TickSpacing = 10.dp
private const val TicksPerSide = 5
private const val PulseMillis = 900

private enum class PillLook(val fill: Color, val edge: Color, val mark: Color, val markHeight: Dp) {
    READY(Mint, Mint, Color.Black, 32.dp),
    PRESSED(PressedMint, PressedMint, Color.Black, 72.dp),
    CAPTURING(DeepMint, DeepMint, Mint, 32.dp),
    UNAVAILABLE(Color.Black, Steel, Steel, 16.dp),
}

/**
 * Disparador: una píldora con una marca de regla en el centro.
 *
 * Mientras toma la foto, las demás marcas se encienden desde el centro hacia los lados.
 */
@Composable
internal fun ShutterButton(
    enabled: Boolean,
    isCapturing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val isFocused by interactions.collectIsFocusedAsState()
    val look = when {
        isCapturing -> PillLook.CAPTURING
        !enabled -> PillLook.UNAVAILABLE
        isPressed -> PillLook.PRESSED
        else -> PillLook.READY
    }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(isCapturing) {
        if (isCapturing) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, infiniteRepeatable(tween(PulseMillis, easing = LinearEasing)))
        }
    }

    val label = stringResource(R.string.shutter)
    val capturing = stringResource(R.string.shutter_capturing)
    Pill(
        look = look,
        isFocused = isFocused,
        pulse = { pulse.value },
        modifier = modifier
            .clip(CircleShape)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (isCapturing) stateDescription = capturing
            },
    )
}

@Composable
private fun Pill(look: PillLook, isFocused: Boolean, pulse: () -> Float, modifier: Modifier = Modifier) {
    val transition = updateTransition(look, label = "disparador")
    val fill by transition.animateColor(label = "relleno") { it.fill }
    val edge by transition.animateColor(label = "borde") { it.edge }
    val mark by transition.animateColor(label = "marca") { it.mark }
    val markHeight by transition.animateDp(label = "alto") { it.markHeight }
    val ticks by transition.animateFloat(label = "marcas") { if (it == PillLook.CAPTURING) 1f else 0f }
    Canvas(modifier.size(PillSize)) {
        drawPill(fill, edge)
        if (ticks > 0f) drawTicks(pulse(), alpha = ticks)
        drawMark(center.x, MarkWidth, markHeight, mark)
        if (isFocused) drawPill(Color.Transparent, Paper)
    }
}

private fun DrawScope.drawPill(fill: Color, edge: Color) {
    val stroke = EdgeWidth.toPx()
    drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
    drawRoundRect(
        color = edge,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius((size.height - stroke) / 2),
        style = Stroke(stroke),
    )
}

private fun DrawScope.drawTicks(pulse: Float, alpha: Float) {
    // El frente sigue de largo tras la última marca: así hay una pausa entre un pulso y el siguiente.
    val front = pulse * (TicksPerSide + 3)
    for (step in 1..TicksPerSide) {
        val glow = (1f - abs(step - front) / 2f).coerceIn(0.3f, 1f)
        val color = Mint.copy(alpha = glow * alpha)
        val offset = TickSpacing.toPx() * step
        drawMark(center.x - offset, TickWidth, TickHeight, color)
        drawMark(center.x + offset, TickWidth, TickHeight, color)
    }
}

private fun DrawScope.drawMark(x: Float, width: Dp, height: Dp, color: Color) {
    val mark = Size(width.toPx(), height.toPx())
    drawRect(color, topLeft = Offset(x - mark.width / 2, center.y - mark.height / 2), size = mark)
}

@Preview
@Composable
private fun PillPreview() = Column(
    modifier = Modifier.background(Color.Black).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    for (look in PillLook.entries) Pill(look, isFocused = false, pulse = { 0.35f })
    Pill(PillLook.READY, isFocused = true, pulse = { 0f })
}
