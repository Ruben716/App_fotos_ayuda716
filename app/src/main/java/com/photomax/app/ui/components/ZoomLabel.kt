package com.photomax.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.ui.theme.Chalk
import java.util.Locale

/** Fondo de lo que se lee encima de la imagen, sea cual sea la escena. */
internal val OverlayBlack = Color.Black.copy(alpha = 0.72f)

/** Valor del zoom sobre la vista previa; se retira solo al volver a 1. */
@Composable
internal fun ZoomLabel(zoomRatio: Float, modifier: Modifier = Modifier) {
    val zoom = formatZoom(zoomRatio)
    AnimatedVisibility(
        visible = zoom != formatZoom(1f),
        modifier = modifier,
        enter = fadeIn(tween(120)),
        // Se demora un momento para que se alcance a leer que volvió a 1.
        exit = fadeOut(tween(200, delayMillis = 500)),
    ) {
        val description = stringResource(R.string.zoom_description, zoom)
        Text(
            text = "$zoom×",
            color = Chalk,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            modifier = Modifier
                .semantics { contentDescription = description }
                .background(OverlayBlack, CircleShape)
                .padding(horizontal = 18.dp, vertical = 5.dp),
        )
    }
}

private val DecimalComma = Locale.forLanguageTag("es")

/** Un decimal y siempre con coma, aunque el celular use punto. */
internal fun formatZoom(zoomRatio: Float): String = "%.1f".format(DecimalComma, zoomRatio)
