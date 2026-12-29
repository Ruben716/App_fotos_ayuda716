package com.photomax.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.photomax.app.ui.theme.Graphite

/**
 * Esqueleto de todas las pantallas: la imagen en 3:4 pegada arriba y los controles abajo, donde llega
 * el pulgar. El espacio que sobra entre los dos es para el dial de los controles manuales.
 */
@Composable
internal fun ScreenFrame(
    image: @Composable BoxScope.() -> Unit,
    controls: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        verticalArrangement = ThumbReach,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(12.dp))
                .background(Graphite),
            content = image,
        )
        Row(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = controls,
        )
    }
}

/** La imagen arriba y los controles abajo, despegados del borde si sobra espacio. */
private object ThumbReach : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val spare = totalSize - sizes.sum()
        val lift = (spare / 4).coerceAtMost(48.dp.roundToPx())
        outPositions[0] = 0
        outPositions[1] = totalSize - sizes[1] - lift
    }
}
