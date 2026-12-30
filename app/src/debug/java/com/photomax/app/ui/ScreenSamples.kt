package com.photomax.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.FocusRange
import com.photomax.app.camera.Histogram
import com.photomax.app.camera.Lens
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.Light
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.camera.WhiteBalance
import com.photomax.app.ui.components.FocusMark
import com.photomax.app.ui.components.FocusPhase
import com.photomax.app.ui.components.FocusTouch
import com.photomax.app.ui.components.Thumbnail
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.theme.PhotomaxTheme
import kotlin.math.exp

// Muestras de las pantallas, para verlas sin celular. No van en la app publicada.

@Preview(name = "S21 Ultra", device = "spec:width=411dp,height=914dp,dpi=420")
@Preview(name = "Chico", device = "spec:width=360dp,height=640dp,dpi=320")
@Preview(name = "Letra al 200", device = "spec:width=411dp,height=914dp,dpi=420", fontScale = 2f)
private annotation class ScreenPreviews

private val Capabilities = LensCapabilities(
    iso = 50..3200,
    exposureNanos = 83_000L..30_000_000_000L,
    focus = FocusRange(nearestDiopters = 10f, isCalibrated = true),
    lights = Light.entries.toSet(),
    formats = PhotoFormat.entries.toSet(),
    histogramFormats = setOf(PhotoFormat.JPEG, PhotoFormat.RAW),
)

private val Ready = CameraUiState(
    status = CameraStatus.Ready,
    lenses = Lens.entries.associateWith { LensOptions(Capabilities) },
    readings = CameraReadings(iso = 160, exposureNanos = 8_000_000, focusDiopters = 0.55f),
)

@ScreenPreviews
@Composable
private fun AutoSample() = Sample(Ready, FocusPhase.FOCUSED)

@ScreenPreviews
@Composable
private fun IsoSample() = Sample(
    Ready.copy(
        settings = CaptureSettings(iso = 800, exposureNanos = 1_000_000_000L / 30),
        activeControl = Control.ISO,
        choices = UserChoices(PhotoFormat.RAW, grid = true, histogram = true),
    ),
)

@ScreenPreviews
@Composable
private fun FocusSample() = Sample(
    Ready.copy(
        settings = CaptureSettings(focusDiopters = 2f, whiteBalance = WhiteBalance.Preset(Light.CLOUDY)),
        activeControl = Control.FOCUS,
        choices = UserChoices(PhotoFormat.RAW_JPEG),
        zoomRatio = 3f,
    ),
    threeButtons = true,
)

@ScreenPreviews
@Composable
private fun WhiteBalanceSample() = Sample(
    Ready.copy(
        settings = CaptureSettings(whiteBalance = WhiteBalance.Preset(Light.WARM_FLUORESCENT)),
        activeControl = Control.WHITE_BALANCE,
        message = CameraMessage.STORAGE_FAILED,
    ),
)

@ScreenPreviews
@Composable
private fun LongExposureSample() = Sample(
    Ready.copy(
        settings = CaptureSettings(iso = 100, exposureNanos = 8_000_000_000L),
        isCapturing = true,
        longExposureMillis = 8_000,
    ),
)

@ScreenPreviews
@Composable
private fun DarkerPreviewSample() =
    Sample(Ready.copy(settings = CaptureSettings(iso = 100, exposureNanos = 8_000_000_000L)), FocusPhase.MISSED)

@ScreenPreviews
@Composable
private fun WithoutControlsSample() =
    Sample(Ready.copy(lenses = mapOf(Lens.FRONT to LensOptions(LensCapabilities())), lens = Lens.FRONT), lastPhoto = null)

@ScreenPreviews
@Composable
private fun InUseSample() =
    Sample(Ready.copy(status = CameraStatus.Unavailable(CameraProblem.IN_USE), readings = CameraReadings()), lastPhoto = null)

@ScreenPreviews
@Composable
private fun DeniedSample() = PhotomaxTheme {
    PermissionScreen(CameraPermission.DENIED, onRequest = {}, onOpenSettings = {}, systemBars = Gestures)
}

@ScreenPreviews
@Composable
private fun DeniedForeverSample() = PhotomaxTheme {
    PermissionScreen(CameraPermission.DENIED_FOREVER, onRequest = {}, onOpenSettings = {}, systemBars = ThreeButtons)
}

// Las vistas previas no traen barras del sistema.
private val Gestures = PaddingValues(top = 32.dp, bottom = 24.dp)
private val ThreeButtons = PaddingValues(top = 32.dp, bottom = 48.dp)

@Composable
private fun Sample(
    state: CameraUiState,
    focus: FocusPhase? = null,
    threeButtons: Boolean = false,
    lastPhoto: Thumbnail? = remember { sampleThumbnail() },
) = PhotomaxTheme {
    CameraScreen(
        state = state,
        histogram = { SampleHistogram },
        lastPhoto = lastPhoto,
        actions = CameraActions(),
        systemBars = if (threeButtons) ThreeButtons else Gestures,
    ) { slot ->
        Box(slot) {
            Canvas(Modifier.fillMaxSize()) { drawScene() }
            focus?.let { FocusMark(FocusTouch(Offset(480f, 700f), it), onFinished = {}) }
        }
    }
}

private val SampleHistogram = Histogram(red = hill(0.62f), green = hill(0.5f), blue = hill(0.4f))

private fun hill(center: Float) = FloatArray(64) { index ->
    val tone = index / 63f
    exp(-((tone - center) / 0.13f).let { it * it }) * 0.8f + exp(-((tone - 0.07f) / 0.035f).let { it * it }) * 0.7f
}

/** Un paisaje con zonas muy claras y muy oscuras, para juzgar el contraste de lo que va encima. */
private fun DrawScope.drawScene() {
    drawRect(Brush.verticalGradient(0f to Color(0xFF3F6E9E), 0.45f to Color(0xFFD9C3B5), 0.6f to Color(0xFFF6DDB5)))
    drawCircle(Color(0xFFFFF6D6), radius = size.width * 0.07f, center = Offset(size.width * 0.72f, size.height * 0.44f))
    drawRidge(Color(0xFF8E8196), 0.56f, 0.44f, 0.52f, 0.48f, 0.55f)
    drawRidge(Color(0xFF55566F), 0.62f, 0.57f, 0.64f, 0.56f, 0.66f)
    drawRidge(Color(0xFF232B3A), 0.78f, 0.72f, 0.76f, 0.8f, 0.71f)
}

private fun DrawScope.drawRidge(color: Color, vararg heights: Float) = drawPath(
    Path().apply {
        moveTo(0f, size.height)
        heights.forEachIndexed { index, height -> lineTo(size.width * index / heights.lastIndex, size.height * height) }
        lineTo(size.width, size.height)
    },
    color,
)

private fun sampleThumbnail(): Thumbnail {
    val image = ImageBitmap(200, 200)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(200f, 200f)) { drawScene() }
    return Thumbnail("content://muestra", image)
}
