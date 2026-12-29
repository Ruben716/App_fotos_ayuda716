package com.photomax.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

/** Fuente del sistema con cifras de ancho fijo, para que los números no bailen al cambiar. */
private val Tabular = TextStyle(fontFeatureSettings = "tnum")

/** Títulos de dos líneas parejas, sin una palabra suelta en la segunda. */
private val Heading = Tabular.copy(fontWeight = FontWeight.SemiBold, lineBreak = LineBreak.Heading)

/** Solo los estilos que usa la app. */
internal val PhotomaxTypography = Typography(
    // Valores de la cámara
    displaySmall = Tabular.copy(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium),
    // Títulos
    headlineSmall = Heading.copy(fontSize = 24.sp, lineHeight = 30.sp),
    // Lectura
    bodyLarge = Tabular.copy(fontSize = 18.sp, lineHeight = 26.sp),
    // Botones
    labelLarge = Tabular.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
)
