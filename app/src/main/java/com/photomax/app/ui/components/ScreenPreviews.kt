package com.photomax.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.photomax.app.ui.theme.PhotomaxTheme

/** Una pantalla en el celular de prueba, en uno chico y con la letra más grande del sistema. */
@Preview(name = "S21 Ultra", device = "spec:width=411dp,height=914dp,dpi=420")
@Preview(name = "Chico", device = "spec:width=360dp,height=640dp,dpi=320")
@Preview(name = "Letra al 200", device = "spec:width=360dp,height=640dp,dpi=320", fontScale = 2f)
internal annotation class ScreenPreviews

/** Las vistas previas no traen barras del sistema: se les deja su lugar arriba y abajo. */
@Composable
internal fun PreviewScreen(content: @Composable () -> Unit) = PhotomaxTheme {
    Box(Modifier.fillMaxSize().background(Color.Black).padding(top = 32.dp, bottom = 40.dp)) { content() }
}

/** Un paisaje con zonas muy claras y muy oscuras, para juzgar el contraste de lo que va encima. */
internal fun DrawScope.drawSampleScene() {
    drawRect(Color(0xFFCFE3EE))
    drawCircle(Color(0xFFFFF6D6), radius = size.width * 0.09f, center = Offset(size.width * 0.74f, size.height * 0.2f))
    val ridge = Path().apply {
        moveTo(0f, size.height * 0.56f)
        lineTo(size.width * 0.3f, size.height * 0.34f)
        lineTo(size.width * 0.56f, size.height * 0.6f)
        lineTo(size.width * 0.76f, size.height * 0.46f)
        lineTo(size.width, size.height * 0.62f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(ridge, Color(0xFF5B7A70))
    drawRect(Color(0xFF26352F), topLeft = Offset(0f, size.height * 0.76f))
}

internal fun sampleThumbnail(): Thumbnail {
    val image = ImageBitmap(200, 200)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(200f, 200f)) { drawSampleScene() }
    return Thumbnail("content://muestra", image)
}
