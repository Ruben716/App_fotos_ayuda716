package com.photomax.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.camera.CameraProblem
import com.photomax.app.ui.CameraMessage
import com.photomax.app.ui.theme.Amber
import com.photomax.app.ui.theme.Ash
import com.photomax.app.ui.theme.Paper
import kotlinx.coroutines.delay

private const val MessageMillis = 4_000L

/** Muestra [message] unos segundos y luego llama a [onShown]. */
@Composable
internal fun TemporaryMessage(message: CameraMessage?, onShown: () -> Unit, modifier: Modifier = Modifier) {
    // Android lo alarga para quien pidió más tiempo de lectura en los ajustes de accesibilidad.
    val timeout = LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(MessageMillis, containsText = true)
        ?: MessageMillis
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message != null) {
            delay(timeout)
            currentOnShown()
        }
    }
    Crossfade(message, modifier, label = "aviso") { shown ->
        if (shown != null) {
            Text(
                text = stringResource(shown.text),
                color = Paper,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .background(Color.Black, RoundedCornerShape(12.dp))
                    .padding(16.dp)
                    .problemMark(),
            )
        }
    }
}

/** Qué pasa con la cámara y qué se puede hacer. */
@Composable
internal fun ProblemExplanation(problem: CameraProblem, modifier: Modifier = Modifier) {
    Explanation(stringResource(problem.title), stringResource(problem.advice), modifier)
}

/** Ocupa el lugar de la imagen para contar por qué no hay imagen. [steps] dice cómo resolverlo. */
@Composable
internal fun Explanation(title: String, body: String, modifier: Modifier = Modifier, steps: String? = null) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = title,
            color = Paper,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.problemMark(),
        )
        Text(
            text = body,
            color = Ash,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 16.dp),
        )
        if (steps != null) {
            Text(
                text = steps,
                color = Paper,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

/** La marca de la regla en ámbar, a la izquierda del texto: algo salió mal. */
private fun Modifier.problemMark(): Modifier =
    drawBehind { drawRect(Amber, size = Size(4.dp.toPx(), size.height)) }.padding(start = 16.dp)

@get:StringRes
private val CameraMessage.text: Int
    get() = when (this) {
        CameraMessage.CAPTURE_FAILED -> R.string.capture_failed
        CameraMessage.STORAGE_FAILED -> R.string.storage_failed
    }

@get:StringRes
private val CameraProblem.title: Int
    get() = when (this) {
        CameraProblem.NO_CAMERA -> R.string.no_camera
        CameraProblem.IN_USE -> R.string.camera_in_use
        CameraProblem.DISABLED_BY_POLICY -> R.string.camera_disabled
        CameraProblem.UNKNOWN -> R.string.camera_unknown
    }

@get:StringRes
private val CameraProblem.advice: Int
    get() = when (this) {
        CameraProblem.NO_CAMERA -> R.string.no_camera_advice
        CameraProblem.IN_USE -> R.string.camera_in_use_advice
        CameraProblem.DISABLED_BY_POLICY -> R.string.camera_disabled_advice
        CameraProblem.UNKNOWN -> R.string.camera_unknown_advice
    }
