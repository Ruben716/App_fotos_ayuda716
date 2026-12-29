package com.photomax.app.ui.components

import androidx.annotation.StringRes
import androidx.camera.viewfinder.core.FocusState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.photomax.app.R
import com.photomax.app.ui.theme.Amber
import com.photomax.app.ui.theme.Mint
import com.photomax.app.ui.theme.Paper
import kotlinx.coroutines.delay

internal enum class FocusPhase(val color: Color, @param:StringRes val description: Int) {
    SEARCHING(Paper, R.string.focus_searching),
    FOCUSED(Mint, R.string.focus_done),
    MISSED(Amber, R.string.focus_missed),
}

/** Punto tocado para enfocar, en píxeles de la vista previa, y cómo va el enfoque. */
internal data class FocusTouch(val point: Offset, val phase: FocusPhase)

/** Lo que hay que mostrar tras un aviso de `CameraXViewfinder.onTapToFocus`. */
internal fun FocusTouch?.after(point: Offset, focusState: Int): FocusTouch? = when (focusState) {
    FocusState.STARTED -> FocusTouch(point, FocusPhase.SEARCHING)
    FocusState.FOCUSED -> resolved(point, FocusPhase.FOCUSED)
    FocusState.NOT_FOCUSED, FocusState.FAILED -> resolved(point, FocusPhase.MISSED)
    else -> this
}

// El resultado de un toque puede llegar cuando ya hay otro en curso: ese no cambia la marca.
private fun FocusTouch?.resolved(point: Offset, phase: FocusPhase): FocusTouch? =
    if (this?.point == point) FocusTouch(point, phase) else this

private val MarkSize = 80.dp
private const val SplitDp = 9f
private const val ResultMillis = 1_200L

// CameraX se rinde a los 5 s. Si otra orden canceló el enfoque no avisa, y la marca se retira igual.
private const val SearchLimitMillis = 5_500L

/**
 * Marca en el punto tocado, como un telémetro: la marca central aparece partida mientras busca y sus
 * mitades se alinean al enfocar. Si no lo logra quedan corridas y el aro se corta.
 *
 * Se retira sola y avisa con [onFinished].
 */
@Composable
internal fun FocusMark(touch: FocusTouch, onFinished: () -> Unit, modifier: Modifier = Modifier) = key(touch.point) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val split = remember { Animatable(SplitDp) }
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(touch.phase) {
        when (touch.phase) {
            FocusPhase.SEARCHING -> split.animateTo(-SplitDp, infiniteRepeatable(tween(450), RepeatMode.Reverse))
            FocusPhase.FOCUSED -> split.animateTo(0f, tween(150))
            FocusPhase.MISSED -> split.animateTo(SplitDp, tween(150))
        }
    }
    LaunchedEffect(touch.phase) {
        opacity.snapTo(1f)
        delay(if (touch.phase == FocusPhase.SEARCHING) SearchLimitMillis else ResultMillis)
        opacity.animateTo(0f, tween(200))
        currentOnFinished()
    }

    val description = stringResource(touch.phase.description)
    Canvas(
        modifier
            .offset { (touch.point - Offset(MarkSize.toPx() / 2, MarkSize.toPx() / 2)).round() }
            .size(MarkSize)
            .graphicsLayer { alpha = opacity.value }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = description
            },
    ) {
        drawFocusMark(touch.phase, split.value.dp.toPx())
    }
}

private fun DrawScope.drawFocusMark(phase: FocusPhase, split: Float) {
    val ring = Path().apply { addOval(Rect(center, 26.dp.toPx())) }
    val cuts = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.6.dp.toPx())).takeIf { phase == FocusPhase.MISSED }
    val halves = Path().apply {
        moveTo(center.x - split, center.y - 37.dp.toPx())
        relativeLineTo(0f, 25.dp.toPx())
        moveTo(center.x + split, center.y + 12.dp.toPx())
        relativeLineTo(0f, 25.dp.toPx())
    }
    // Un filo oscuro por debajo la mantiene visible sobre un cielo claro.
    val outline = Color.Black.copy(alpha = 0.6f)
    drawPath(ring, outline, style = Stroke(5.dp.toPx(), pathEffect = cuts))
    drawPath(halves, outline, style = Stroke(6.dp.toPx()))
    drawPath(ring, phase.color, style = Stroke(2.5.dp.toPx(), pathEffect = cuts))
    drawPath(halves, phase.color, style = Stroke(3.5.dp.toPx()))
}

@Preview
@Composable
private fun FocusMarkPreview() = Column {
    for (back in listOf(Color(0xFFCFE3EE), Color(0xFF26352F))) {
        Row(Modifier.background(back)) {
            for (phase in FocusPhase.entries) {
                Canvas(Modifier.size(MarkSize)) {
                    drawFocusMark(phase, if (phase == FocusPhase.FOCUSED) 0f else SplitDp.dp.toPx())
                }
            }
        }
    }
}
