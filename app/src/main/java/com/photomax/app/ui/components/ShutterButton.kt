package com.photomax.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.EngravedBlue
import com.photomax.app.ui.theme.Pewter
import kotlin.math.ceil

private enum class ShutterLook(val discScale: Float) {
    READY(1f),
    PRESSED(0.88f),
    SAVING(0.7f),
    EXPOSING(0f),
    UNAVAILABLE(1f),
}

/**
 * Disparador, en el centro del lente. En una exposición larga el aro se va llenando y el número dice cuántos
 * segundos faltan; mientras se guarda la foto, el aro gira.
 */
@Composable
internal fun ShutterButton(
    enabled: Boolean,
    isCapturing: Boolean,
    longExposureMillis: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val isFocused by interactions.collectIsFocusedAsState()
    val exposed = longExposureProgress(longExposureMillis)
    val look = when {
        longExposureMillis != null && exposed < 1f -> ShutterLook.EXPOSING
        isCapturing -> ShutterLook.SAVING
        !enabled -> ShutterLook.UNAVAILABLE
        isPressed -> ShutterLook.PRESSED
        else -> ShutterLook.READY
    }
    val label = stringResource(R.string.shutter)
    val capturing = stringResource(R.string.shutter_capturing)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (isCapturing) stateDescription = capturing
            },
        contentAlignment = Alignment.Center,
    ) {
        ShutterFace(look, exposed, isFocused, Modifier.fillMaxSize())
        if (look == ShutterLook.EXPOSING && longExposureMillis != null) {
            val secondsLeft = ceil((1 - exposed) * longExposureMillis / 1000).toInt()
            Text(
                text = secondsLeft.toString(),
                color = Chalk,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** De 0 a 1 durante la exposición, con el reloj de verdad: las animaciones del sistema pueden estar apagadas. */
@Composable
private fun longExposureProgress(durationMillis: Int?): Float {
    var progress by remember(durationMillis) { mutableFloatStateOf(0f) }
    LaunchedEffect(durationMillis) {
        if (durationMillis == null) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (progress < 1f) {
            progress = ((withFrameMillis { it } - start).toFloat() / durationMillis).coerceAtMost(1f)
        }
    }
    return progress
}

@Composable
private fun ShutterFace(look: ShutterLook, exposed: Float, isFocused: Boolean, modifier: Modifier = Modifier) {
    val disc by animateFloatAsState(look.discScale, spring(stiffness = Spring.StiffnessMedium), label = "disco")
    val color by animateColorAsState(if (look == ShutterLook.UNAVAILABLE) Pewter else Chalk, label = "color")
    val isWaiting = look == ShutterLook.SAVING || look == ShutterLook.EXPOSING
    val ring by animateFloatAsState(if (isWaiting) 0.22f else 1f, label = "aro")
    val spin = if (look == ShutterLook.SAVING) savingSpin() else 0f
    Canvas(modifier) {
        val stroke = if (isWaiting) 4.5.dp.toPx() else 3.dp.toPx()
        drawCircle(color.copy(alpha = ring), radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
        drawCircle(color, radius = (size.minDimension / 2 - 7.dp.toPx()) * disc)
        when (look) {
            ShutterLook.EXPOSING -> drawRingArc(EngravedBlue, start = 0f, sweep = 360 * exposed, stroke)
            ShutterLook.SAVING -> drawRingArc(Chalk, start = spin, sweep = 90f, stroke)
            else -> Unit
        }
        if (isFocused) drawCircle(EngravedBlue, radius = size.minDimension / 2 - 5.dp.toPx(), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun savingSpin(): Float {
    val turn by rememberInfiniteTransition(label = "guardando").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "giro",
    )
    return turn
}

/** Un arco sobre el aro; [start] se cuenta desde arriba. */
private fun DrawScope.drawRingArc(color: Color, start: Float, sweep: Float, stroke: Float) = drawArc(
    color = color,
    startAngle = start - 90f,
    sweepAngle = sweep,
    useCenter = false,
    topLeft = Offset(stroke / 2, stroke / 2),
    size = Size(size.width - stroke, size.height - stroke),
    style = Stroke(stroke, cap = StrokeCap.Round),
)
