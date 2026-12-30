package com.photomax.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.Fog
import com.photomax.app.ui.theme.RaisedBarrel

/** Una opción del menú: qué es, qué hace y, a la derecha, cómo está. */
@Composable
internal fun MenuRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) = Row(
    modifier = modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    leading?.invoke()
    Column(Modifier.weight(1f)) {
        Text(title, color = Chalk, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Text(detail, color = Fog, style = MaterialTheme.typography.bodyMedium)
    }
    Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.Center) { trailing() }
}

/** Crece desde el botón que lo abre, hacia arriba: así no tapa el disparador. */
@Composable
internal fun FloatingMenu(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    alignment: Alignment.Horizontal,
    content: @Composable () -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = isOpen
    if (visibility.isIdle && !visibility.currentState) return
    val density = LocalDensity.current
    val position = remember(alignment, density) {
        with(density) { AboveAnchor(alignment, gap = 8.dp.roundToPx(), margin = 10.dp.roundToPx()) }
    }
    Popup(position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val corner = TransformOrigin(if (alignment == Alignment.Start) 0.08f else 0.92f, 1f)
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(tween(120)) + scaleIn(tween(180), initialScale = 0.85f, transformOrigin = corner),
            exit = fadeOut(tween(100)),
        ) {
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(max = 320.dp)
                    .background(RaisedBarrel, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) { content() }
        }
    }
}

private class AboveAnchor(private val alignment: Alignment.Horizontal, private val gap: Int, private val margin: Int) :
    PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = anchorBounds.left + alignment.align(popupContentSize.width, anchorBounds.width, layoutDirection)
        val lastX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        return IntOffset(
            x = x.coerceIn(margin, lastX),
            y = (anchorBounds.top - gap - popupContentSize.height).coerceAtLeast(margin),
        )
    }
}
