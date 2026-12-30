package com.photomax.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import com.photomax.app.R

/** Trazo parejo y puntas redondas, como los números fresados en el barril de un lente. */
private val NationalPark = FontFamily(
    Font(R.font.national_park_medium, FontWeight.Medium),
    Font(R.font.national_park_semibold, FontWeight.SemiBold),
    Font(R.font.national_park_bold, FontWeight.Bold),
)

/** Lo que ocupa a lo alto una línea de esta letra, en veces su tamaño: 1,33 y un poco por el redondeo. */
internal const val LINE_HEIGHT_RATIO = 1.36f

/** Con cifras de ancho fijo, para que los números no bailen al cambiar. */
private val Base = TextStyle(fontFamily = NationalPark, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

/** Solo los estilos que usa la app. */
internal val PhotomaxTypography = Typography(
    // El valor del control activo
    displaySmall = Base.copy(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold),
    // Valores de la tira y cuenta regresiva
    titleLarge = Base.copy(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    // Números del anillo
    titleMedium = Base.copy(fontSize = 15.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = Base.copy(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        lineBreak = LineBreak.Heading,
    ),
    bodyLarge = Base.copy(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = Base.copy(fontSize = 15.sp, lineHeight = 20.sp),
    // Botones con texto
    labelLarge = Base.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    // Nombres de los controles
    labelMedium = Base.copy(fontSize = 13.sp, lineHeight = 16.sp),
    // AUTO, JPG, RAW
    labelSmall = Base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
)
