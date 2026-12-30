package com.photomax.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photomax.app.R
import com.photomax.app.camera.CameraProblem
import com.photomax.app.ui.CameraMessage
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.Coral
import com.photomax.app.ui.theme.Fog
import kotlinx.coroutines.delay

private const val MessageMillis = 4_000L
private const val LessonMillis = 8_000L

/** Una línea sobre la imagen. */
internal enum class Notice(@param:StringRes val text: Int, val isFailure: Boolean = false) {
    HOW_TO_TURN(R.string.how_to_turn),
    CAPTURE_FAILED(R.string.capture_failed, isFailure = true),
    STORAGE_FAILED(R.string.storage_failed, isFailure = true),
    EXPOSURE_FIXED_TOGETHER(R.string.exposure_fixed_together),
    FOCUS_FIXED(R.string.focus_fixed),
    HOLD_STILL(R.string.hold_still),
    PREVIEW_DARKER(R.string.preview_darker),
}

internal val CameraMessage.notice: Notice
    get() = when (this) {
        CameraMessage.HOW_TO_TURN -> Notice.HOW_TO_TURN
        CameraMessage.CAPTURE_FAILED -> Notice.CAPTURE_FAILED
        CameraMessage.STORAGE_FAILED -> Notice.STORAGE_FAILED
        CameraMessage.EXPOSURE_FIXED_TOGETHER -> Notice.EXPOSURE_FIXED_TOGETHER
        CameraMessage.FOCUS_FIXED -> Notice.FOCUS_FIXED
    }

/** Avisa con [onShown] cuando ya hubo tiempo de leer [message]. */
@Composable
internal fun MessageTimer(message: CameraMessage?, onShown: () -> Unit) {
    // Android lo alarga para quien pidió más tiempo de lectura en los ajustes de accesibilidad.
    val usual = if (message == CameraMessage.HOW_TO_TURN) LessonMillis else MessageMillis
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(usual, containsText = true) ?: usual
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message != null) {
            delay(timeout)
            currentOnShown()
        }
    }
}

@Composable
internal fun NoticeLabel(notice: Notice?, modifier: Modifier = Modifier) = AnimatedContent(
    targetState = notice,
    modifier = modifier,
    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) using SizeTransform(clip = false) },
    contentAlignment = Alignment.BottomCenter,
    label = "aviso",
) { shown ->
    if (shown != null) {
        Row(
            modifier = Modifier
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .background(OverlayBlack, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .widthIn(max = 320.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shown.isFailure) Icon(painterResource(R.drawable.ic_alert), contentDescription = null, tint = Coral)
            Text(stringResource(shown.text), color = Chalk, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Qué pasa con la cámara y qué se puede hacer. */
@Composable
internal fun ProblemExplanation(problem: CameraProblem, modifier: Modifier = Modifier) =
    Explanation(stringResource(problem.title), stringResource(problem.advice), modifier)

/** Ocupa el lugar de la imagen para contar por qué no hay imagen. */
@Composable
internal fun Explanation(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera_off),
            contentDescription = null,
            tint = Chalk,
            modifier = Modifier.padding(bottom = 6.dp).size(40.dp),
        )
        Text(title, color = Chalk, style = MaterialTheme.typography.headlineSmall)
        Text(body, color = Fog, style = MaterialTheme.typography.bodyLarge)
    }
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
