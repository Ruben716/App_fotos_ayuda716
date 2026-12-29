package com.photomax.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.SurfaceRequest
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photomax.app.R
import com.photomax.app.camera.CameraProblem
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.Lens
import com.photomax.app.ui.components.FocusMark
import com.photomax.app.ui.components.FocusPhase
import com.photomax.app.ui.components.FocusTouch
import com.photomax.app.ui.components.LastPhotoButton
import com.photomax.app.ui.components.LensSwitchButton
import com.photomax.app.ui.components.PreviewScreen
import com.photomax.app.ui.components.ProblemExplanation
import com.photomax.app.ui.components.ScreenFrame
import com.photomax.app.ui.components.ScreenPreviews
import com.photomax.app.ui.components.ShutterBlink
import com.photomax.app.ui.components.ShutterButton
import com.photomax.app.ui.components.TemporaryMessage
import com.photomax.app.ui.components.Thumbnail
import com.photomax.app.ui.components.ZoomLabel
import com.photomax.app.ui.components.after
import com.photomax.app.ui.components.drawSampleScene
import com.photomax.app.ui.components.rememberThumbnail
import com.photomax.app.ui.components.sampleThumbnail
import com.photomax.app.ui.theme.Graphite

/** Conecta el ViewModel con [CameraScreen] y mantiene viva la sesión de cámara. */
@Composable
fun CameraRoute(viewModel: CameraViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val surfaceRequest by viewModel.surfaceRequest.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    LaunchedEffect(viewModel, lifecycleOwner) { viewModel.runCamera(lifecycleOwner) }

    CameraScreen(
        state = state,
        onShutter = viewModel::onShutter,
        onSwitchLens = viewModel::onSwitchLens,
        onOpenLastPhoto = context::openPhoto,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
        viewfinder = { slot -> surfaceRequest?.let { LiveViewfinder(it, slot) } },
    )
}

/** Visor de CameraX con sus gestos: tocar enfoca y pellizcar acerca. */
@Composable
private fun LiveViewfinder(surfaceRequest: SurfaceRequest, modifier: Modifier = Modifier) {
    // Con cada cámara llega un pedido nuevo, y la marca de la anterior ya no vale.
    var focus by remember(surfaceRequest) { mutableStateOf<FocusTouch?>(null) }
    Box(modifier) {
        CameraXViewfinder(
            surfaceRequest = surfaceRequest,
            modifier = Modifier.fillMaxSize(),
            isTapToFocusEnabled = true,
            onTapToFocus = { point, focusState -> focus = focus.after(point, focusState) },
            isPinchToZoomEnabled = true,
        )
        focus?.let { FocusMark(it, onFinished = { focus = null }) }
    }
}

private fun Context.openPhoto(uri: String) {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri.toUri(), "image/jpeg")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(view)
    } catch (_: ActivityNotFoundException) {
        toastPhotoNotOpened()
    } catch (_: SecurityException) {
        // La foto se borró: ya no hay permiso que compartir.
        toastPhotoNotOpened()
    }
}

private fun Context.toastPhotoNotOpened() = Toast.makeText(this, R.string.open_photo_failed, Toast.LENGTH_SHORT).show()

/**
 * Pantalla de cámara sin dependencias de CameraX, para poder dibujarla en vistas previas.
 *
 * @param viewfinder ocupa el hueco 3:4 de la vista previa; [CameraRoute] pone ahí el visor real
 */
@Composable
fun CameraScreen(
    state: CameraUiState,
    onShutter: () -> Unit,
    onSwitchLens: () -> Unit,
    onOpenLastPhoto: (uri: String) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    viewfinder: @Composable (Modifier) -> Unit,
) {
    CameraLayout(
        state = state,
        lastPhoto = rememberThumbnail(state.lastPhotoUri),
        onShutter = onShutter,
        onSwitchLens = onSwitchLens,
        onOpenLastPhoto = onOpenLastPhoto,
        onMessageShown = onMessageShown,
        modifier = modifier,
        viewfinder = viewfinder,
    )
}

@Composable
private fun CameraLayout(
    state: CameraUiState,
    lastPhoto: Thumbnail?,
    onShutter: () -> Unit,
    onSwitchLens: () -> Unit,
    onOpenLastPhoto: (uri: String) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    viewfinder: @Composable (Modifier) -> Unit,
) {
    ScreenFrame(
        modifier = modifier,
        image = { ViewfinderLayers(state, onMessageShown, viewfinder) },
        controls = {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                LastPhotoButton(lastPhoto, onOpenLastPhoto)
            }
            ShutterButton(enabled = state.canShoot, isCapturing = state.isCapturing, onClick = onShutter)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (state.canSwitchLens) {
                    LensSwitchButton(state.lens, enabled = !state.isCapturing, onClick = onSwitchLens)
                }
            }
        },
    )
}

/** La vista previa y todo lo que se dibuja encima. */
@Composable
private fun BoxScope.ViewfinderLayers(
    state: CameraUiState,
    onMessageShown: () -> Unit,
    viewfinder: @Composable (Modifier) -> Unit,
) {
    val isReady = state.status == CameraStatus.Ready
    val description = stringResource(
        if (state.lens == Lens.BACK) R.string.viewfinder_back else R.string.viewfinder_front,
    )
    // Sigue puesta aunque haya un problema: CameraX necesita dónde dibujar para recuperarse.
    viewfinder(Modifier.fillMaxSize().semantics { if (isReady) contentDescription = description })

    // Sin cámara lista queda congelada la última imagen, o la de la otra cámara: se tapa con un fundido.
    val cover by animateFloatAsState(if (isReady) 0f else 1f, tween(200), label = "tapa")
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Graphite, alpha = cover) })

    ShutterBlink(state.shutterTicks, Modifier.fillMaxSize())
    ZoomLabel(if (isReady) state.zoomRatio else 1f, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    Column(Modifier.fillMaxSize()) {
        TemporaryMessage(state.message, onMessageShown)
        Crossfade((state.status as? CameraStatus.Unavailable)?.problem, label = "problema") { problem ->
            if (problem != null) ProblemExplanation(problem)
        }
    }
}

private val ReadyState = CameraUiState(status = CameraStatus.Ready, canSwitchLens = true)

@ScreenPreviews
@Composable
private fun ReadyPreview() = CameraPreview(ReadyState, lastPhoto = null)

@ScreenPreviews
@Composable
private fun CapturingPreview() = CameraPreview(ReadyState.copy(isCapturing = true))

@ScreenPreviews
@Composable
private fun ZoomAndFocusPreview() = CameraPreview(ReadyState.copy(zoomRatio = 2.4f), FocusPhase.FOCUSED)

@ScreenPreviews
@Composable
private fun StartingPreview() = CameraPreview(ReadyState.copy(status = CameraStatus.Starting))

@ScreenPreviews
@Composable
private fun InUsePreview() =
    CameraPreview(ReadyState.copy(status = CameraStatus.Unavailable(CameraProblem.IN_USE)), lastPhoto = null)

@ScreenPreviews
@Composable
private fun MessagePreview() =
    CameraPreview(ReadyState.copy(zoomRatio = 0.6f, message = CameraMessage.STORAGE_FAILED), FocusPhase.MISSED)

@Composable
private fun CameraPreview(
    state: CameraUiState,
    focus: FocusPhase? = null,
    lastPhoto: Thumbnail? = remember { sampleThumbnail() },
) = PreviewScreen {
    CameraLayout(state, lastPhoto, onShutter = {}, onSwitchLens = {}, onOpenLastPhoto = {}, onMessageShown = {}) { slot ->
        Box(slot) {
            Canvas(Modifier.fillMaxSize()) { drawSampleScene() }
            focus?.let { FocusMark(FocusTouch(Offset(480f, 700f), it), onFinished = {}) }
        }
    }
}
