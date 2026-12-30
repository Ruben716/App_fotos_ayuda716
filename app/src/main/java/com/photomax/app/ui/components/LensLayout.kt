package com.photomax.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Con la letra más grande que esto, los valores ya no caben en su sitio; siguen leyéndose bien. */
private const val MAX_DECK_FONT_SCALE = 1.3f

/**
 * La imagen arriba, en 3:4, y el lente con los controles abajo. La usan todas las pantallas, para que nada cambie
 * de lugar al dar el permiso o al fallar la cámara.
 *
 * @param systemBars lo que ocupan las barras del sistema
 */
@Composable
internal fun LensLayout(
    systemBars: PaddingValues,
    modifier: Modifier = Modifier,
    image: @Composable BoxScope.() -> Unit,
    deck: @Composable LensDeckScope.() -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize().background(Color.Black).padding(top = systemBars.calculateTopPadding())) {
    val plan = ScreenPlan(maxWidth, maxHeight, systemBars.calculateBottomPadding())
    Box(Modifier.fillMaxWidth().height(maxHeight - plan.deckHeight), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier.height(plan.imageHeight).aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)),
            content = image,
        )
    }
    val density = LocalDensity.current
    val deckDensity = Density(density.density, density.fontScale.coerceAtMost(MAX_DECK_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides deckDensity) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(plan.deckHeight)) {
            LensDeckScope(plan, this).deck()
        }
    }
}

/** La mitad de abajo de la pantalla. */
internal class LensDeckScope(val plan: ScreenPlan, box: BoxScope) : BoxScope by box {

    /** Centra algo a [x], [y] del centro del lente. */
    fun Modifier.fromLensCenter(x: Dp = 0.dp, y: Dp = 0.dp): Modifier = align(Alignment.TopCenter)
        .offset(x, plan.lensCenter + y)
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(placeable.width, placeable.height) { placeable.place(0, -placeable.height / 2) }
        }

    /** El lugar del anillo: de los ajustes para abajo, todo el ancho. */
    val ringSlot: Modifier get() = Modifier.padding(top = ScreenPlan.TABS_AREA).fillMaxSize()
}
