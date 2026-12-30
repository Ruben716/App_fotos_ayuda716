package com.photomax.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.SurfaceRequest
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photomax.app.R
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.Histogram
import com.photomax.app.camera.Lens
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.ui.components.AidsMenu
import com.photomax.app.ui.components.AutoChipHeight
import com.photomax.app.ui.components.ControlTabs
import com.photomax.app.ui.components.FocusMark
import com.photomax.app.ui.components.FocusTouch
import com.photomax.app.ui.components.FormatMenu
import com.photomax.app.ui.components.HistogramPanel
import com.photomax.app.ui.components.LastPhotoButton
import com.photomax.app.ui.components.LensDeckScope
import com.photomax.app.ui.components.LensLayout
import com.photomax.app.ui.components.LensRing
import com.photomax.app.ui.components.LensSwitchButton
import com.photomax.app.ui.components.MessageTimer
import com.photomax.app.ui.components.Notice
import com.photomax.app.ui.components.NoticeLabel
import com.photomax.app.ui.components.ProblemExplanation
import com.photomax.app.ui.components.Readout
import com.photomax.app.ui.components.ShutterBlink
import com.photomax.app.ui.components.ShutterButton
import com.photomax.app.ui.components.ThirdsGrid
import com.photomax.app.ui.components.Thumbnail
import com.photomax.app.ui.components.ZoomLabel
import com.photomax.app.ui.components.after
import com.photomax.app.ui.components.notice
import com.photomax.app.ui.components.rememberThumbnail
import com.photomax.app.ui.dial.Control

/** Lo que la pantalla le pide al ViewModel. */
class CameraActions(
    val onShutter: () -> Unit = {},
    val onSwitchLens: () -> Unit = {},
    val onSelectControl: (Control) -> Unit = {},
    val onDialTurned: (Control, index: Int) -> Unit = { _, _ -> },
    val onToggleAuto: () -> Unit = {},
    val onBackToAuto: (Control) -> Unit = {},
    val onFormat: (PhotoFormat) -> Unit = {},
    val onGrid: (Boolean) -> Unit = {},
    val onHistogram: (Boolean) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onOpenPhoto: (uri: String) -> Unit = {},
)

/** Conecta el ViewModel con [CameraScreen] y mantiene viva la sesión de cámara. */
@Composable
fun CameraRoute(viewModel: CameraViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val surfaceRequest by viewModel.surfaceRequest.collectAsStateWithLifecycle()
    val histogram = viewModel.histogram.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val actions = remember(viewModel, context) {
        CameraActions(
            onShutter = viewModel::onShutter,
            onSwitchLens = viewModel::onSwitchLens,
            onSelectControl = viewModel::onSelectControl,
            onDialTurned = viewModel::onDialTurned,
            onToggleAuto = viewModel::onToggleAuto,
            onBackToAuto = viewModel::onBackToAuto,
            onFormat = viewModel::onFormat,
            onGrid = viewModel::onGrid,
            onHistogram = viewModel::onHistogram,
            onMessageShown = viewModel::onMessageShown,
            onOpenPhoto = context::openPhoto,
        )
    }

    LaunchedEffect(viewModel, lifecycleOwner) { viewModel.runCamera(lifecycleOwner) }

    CameraScreen(
        state = state,
        histogram = { histogram.value },
        lastPhoto = rememberThumbnail(state.lastPhotoUri),
        actions = actions,
        // Si la pantalla se apagara sola, cortaría una exposición de medio minuto.
        modifier = modifier.keepScreenOn(),
        viewfinder = { slot ->
            surfaceRequest?.let {
                LiveViewfinder(
                    surfaceRequest = it,
                    isFocusFixed = state.settings.focusDiopters != null,
                    onTapWithFixedFocus = viewModel::onTapWithFixedFocus,
                    modifier = slot,
                )
            }
        },
    )
}

/** Visor de CameraX con sus gestos: tocar enfoca, salvo con el enfoque en manual, y pellizcar acerca. */
@Composable
private fun LiveViewfinder(
    surfaceRequest: SurfaceRequest,
    isFocusFixed: Boolean,
    onTapWithFixedFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Con cada cámara llega un pedido nuevo, y la marca de la anterior ya no vale.
    var focus by remember(surfaceRequest) { mutableStateOf<FocusTouch?>(null) }
    val explainTap = Modifier.pointerInput(onTapWithFixedFocus) { detectTapGestures { onTapWithFixedFocus() } }
    Box(if (isFocusFixed) modifier.then(explainTap) else modifier) {
        CameraXViewfinder(
            surfaceRequest = surfaceRequest,
            modifier = Modifier.fillMaxSize(),
            isTapToFocusEnabled = !isFocusFixed,
            onTapToFocus = { point, focusState -> focus = focus.after(point, focusState) },
            isPinchToZoomEnabled = true,
        )
        focus?.takeIf { !isFocusFixed }?.let { FocusMark(it, onFinished = { focus = null }) }
    }
}

private fun Context.openPhoto(uri: String) {
    try {
        val photo = uri.toUri()
        // Puede ser un JPEG o un DNG, y cada uno se abre con una app distinta.
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(photo, contentResolver.getType(photo))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
 * @param histogram se lee al dibujar, no al componer
 * @param viewfinder ocupa el hueco 3:4 de la imagen; [CameraRoute] pone ahí el visor real
 */
@Composable
internal fun CameraScreen(
    state: CameraUiState,
    histogram: () -> Histogram?,
    lastPhoto: Thumbnail?,
    actions: CameraActions,
    modifier: Modifier = Modifier,
    systemBars: PaddingValues = WindowInsets.systemBars.asPaddingValues(),
    viewfinder: @Composable (Modifier) -> Unit,
) {
    MessageTimer(state.message, actions.onMessageShown)
    LensLayout(
        systemBars = systemBars,
        modifier = modifier,
        image = { ImageLayers(state, histogram, viewfinder) },
        deck = { CameraDeck(state, lastPhoto, actions) },
    )
}

/** La vista previa y todo lo que se dibuja encima. */
@Composable
private fun BoxScope.ImageLayers(
    state: CameraUiState,
    histogram: () -> Histogram?,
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
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = cover) })
    ShutterBlink(state.shutterTicks, Modifier.fillMaxSize())

    AnimatedVisibility(isReady && state.choices.grid, enter = fadeIn(), exit = fadeOut()) {
        ThirdsGrid(Modifier.fillMaxSize())
    }
    AnimatedVisibility(isReady && state.outputs.histogram, enter = fadeIn(), exit = fadeOut()) {
        HistogramPanel(histogram, Modifier.padding(12.dp))
    }
    Column(
        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NoticeLabel(state.notice)
        ZoomLabel(if (isReady) state.zoomRatio else 1f)
    }
    Crossfade((state.status as? CameraStatus.Unavailable)?.problem, label = "problema") { problem ->
        if (problem != null) ProblemExplanation(problem)
    }
}

/** De lo más urgente a lo que puede esperar: solo hay sitio para uno. */
private val CameraUiState.notice: Notice?
    get() = when {
        longExposureMillis != null -> Notice.HOLD_STILL
        message != null -> message.notice
        status == CameraStatus.Ready && !isCapturing && isPreviewDarker -> Notice.PREVIEW_DARKER
        else -> null
    }

/** El lente con todo lo que lo rodea. */
@Composable
private fun LensDeckScope.CameraDeck(state: CameraUiState, lastPhoto: Thumbnail?, actions: CameraActions) {
    // Sin cámara no hay nada que ajustar: quedan el lente liso y la explicación.
    val hasCamera = state.status !is CameraStatus.Unavailable
    val dial = state.dial.takeIf { hasCamera }
    ControlTabs(
        controls = if (hasCamera) state.controls else emptyList(),
        active = dial?.control,
        onSelect = actions.onSelectControl,
        onBackToAuto = actions.onBackToAuto,
        modifier = Modifier.padding(start = 8.dp, top = 6.dp, end = 8.dp).height(56.dp),
    )
    LensRing(
        dial = dial,
        ringSize = plan.ring,
        enabled = state.canTurnDial,
        onTurn = actions.onDialTurned,
        onBackToAuto = actions.onBackToAuto,
        modifier = ringSlot,
    )
    if (dial?.mark != null) {
        // Entre la punta del índice y el disparador.
        val top = plan.ring.glass - 13.dp
        val bottom = plan.shutter / 2 + 7.dp
        Readout(
            dial = dial,
            enabled = state.canTurnDial,
            width = plan.ring.glass * 1.1f,
            valueHeight = top - bottom - AutoChipHeight - 2.dp,
            onToggleAuto = actions.onToggleAuto,
            modifier = Modifier.fromLensCenter(y = -(top + bottom) / 2),
        )
    }
    LastPhotoButton(lastPhoto, actions.onOpenPhoto, Modifier.fromLensCenter(x = -plan.sideButtons))
    ShutterButton(
        enabled = state.canShoot,
        isCapturing = state.isCapturing,
        longExposureMillis = state.longExposureMillis,
        onClick = actions.onShutter,
        modifier = Modifier.fromLensCenter().size(plan.shutter),
    )
    if (state.canSwitchLens) {
        LensSwitchButton(
            lens = state.lens,
            enabled = !state.isCapturing,
            onClick = actions.onSwitchLens,
            modifier = Modifier.fromLensCenter(x = plan.sideButtons),
        )
    }
    if (state.formats.size > 1) {
        FormatMenu(
            format = state.format,
            formats = state.formats,
            onChoose = actions.onFormat,
            modifier = Modifier.align(Alignment.TopStart).padding(CornerPadding),
        )
    }
    AidsMenu(
        grid = state.choices.grid,
        onGrid = actions.onGrid,
        histogram = state.choices.histogram,
        histogramAvailability = state.histogramAvailability,
        onHistogram = actions.onHistogram,
        modifier = Modifier.align(Alignment.TopEnd).padding(CornerPadding),
    )
}

private val CornerPadding = PaddingValues(start = 10.dp, top = 74.dp, end = 10.dp)
