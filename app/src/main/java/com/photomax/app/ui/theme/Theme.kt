package com.photomax.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PhotomaxColors = darkColorScheme(
    primary = Chalk,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Chalk,
    surface = Color.Black,
    onSurface = Chalk,
    onSurfaceVariant = Fog,
    surfaceContainer = RaisedBarrel,
    outline = Pewter,
    error = Coral,
    onError = Color.Black,
)

/** Tema único y siempre oscuro: la app se usa mirando la imagen, no la interfaz. */
@Composable
fun PhotomaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PhotomaxColors, typography = PhotomaxTypography, content = content)
}
