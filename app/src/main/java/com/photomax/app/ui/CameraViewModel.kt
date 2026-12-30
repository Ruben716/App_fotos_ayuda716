package com.photomax.app.ui

import androidx.camera.core.SurfaceRequest
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.photomax.app.camera.CameraEngine
import com.photomax.app.camera.CameraReadings
import com.photomax.app.camera.CameraStatus
import com.photomax.app.camera.CaptureSettings
import com.photomax.app.camera.Histogram
import com.photomax.app.camera.Lens
import com.photomax.app.camera.LensCapabilities
import com.photomax.app.camera.PhotoFailure
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.camera.PhotoResult
import com.photomax.app.ui.dial.Control
import com.photomax.app.ui.dial.LensControls
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CameraViewModel(private val engine: CameraEngine, private val choiceStore: ChoiceStore) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState(choices = choiceStore.load()))
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val surfaceRequest: StateFlow<SurfaceRequest?> get() = engine.surfaceRequest
    val histogram: StateFlow<Histogram?> get() = engine.histogram

    private val cameraInUse = Mutex()

    /** Los ajustes de la cámara que no está abierta, para encontrarlos igual al volver a ella. */
    private val parkedSettings = mutableMapOf<Lens, CaptureSettings>()

    private var explainedFixedTogether = false

    init {
        viewModelScope.launch {
            engine.status.collect { status ->
                _uiState.update { it.copy(status = status) }
                teachRingOnce()
            }
        }
        viewModelScope.launch { engine.zoomRatio.collect { zoom -> _uiState.update { it.copy(zoomRatio = zoom) } } }
        viewModelScope.launch { engine.readings.collect { now -> _uiState.update { it.copy(readings = now) } } }
    }

    /**
     * Mantiene la cámara abierta mientras la pantalla esté visible; termina al cancelarse.
     *
     * Si la pantalla se recrea, la llamada nueva espera a que la anterior suelte la cámara.
     */
    suspend fun runCamera(owner: LifecycleOwner): Unit = cameraInUse.withLock {
        val lenses = engine.lenses()
        showLenses(lenses)
        coroutineScope {
            if (lenses.isEmpty()) {
                // CameraX pudo fallar al arrancar y recuperarse después: los controles salen de esta lista.
                launch {
                    engine.status.first { it == CameraStatus.Ready }
                    showLenses(engine.lenses())
                    teachRingOnce()
                }
            }
            // collectLatest cancela la sesión anterior y espera a que termine antes de abrir la siguiente.
            _uiState.map { it.lens }.distinctUntilChanged().collectLatest { lens ->
                engine.applySettings(_uiState.value.settings)
                engine.applyOutputs(_uiState.value.outputs)
                engine.runSession(owner, lens)
            }
        }
    }

    private fun showLenses(lenses: Map<Lens, LensCapabilities>) = _uiState.update {
        // `lens` empieza en la trasera; después manda lo que se haya elegido, si todavía existe.
        // Sin cámaras se abre igual: es el motor quien publica el problema.
        val lens = if (it.lens in lenses) it.lens else lenses.keys.firstOrNull() ?: it.lens
        it.copy(lens = lens, lenses = lenses.mapValues { (_, capabilities) -> LensOptions(capabilities) })
    }

    private fun teachRingOnce() {
        val state = _uiState.value
        if (state.status != CameraStatus.Ready || state.dial == null || state.choices.knowsRing) return
        remember { copy(knowsRing = true) }
        _uiState.update { it.copy(message = CameraMessage.HOW_TO_TURN) }
    }

    /** Botón en pantalla o tecla de volumen. Se ignora si la cámara no está lista. */
    fun onShutter() {
        if (!_uiState.value.canShoot) return
        // Se marca antes de lanzar la corrutina: un segundo toque ya encuentra el disparo ocupado.
        _uiState.update { it.copy(isCapturing = true) }
        val longExposure = _uiState.value.settings.exposureNanos
            ?.let { (it / 1_000_000).toInt() }
            ?.takeIf { it >= LONG_EXPOSURE_MILLIS }
        viewModelScope.launch {
            try {
                val result = engine.takePhoto(
                    onShutter = {
                        _uiState.update { it.copy(shutterTicks = it.shutterTicks + 1, longExposureMillis = longExposure) }
                    },
                )
                _uiState.update { it.withPhoto(result) }
            } finally {
                _uiState.update { it.copy(isCapturing = false, longExposureMillis = null) }
            }
        }
    }

    fun onSwitchLens() {
        val state = _uiState.value
        if (!state.canSwitchLens || state.isCapturing) return
        val next = if (state.lens == Lens.BACK) Lens.FRONT else Lens.BACK
        parkedSettings[state.lens] = state.settings
        _uiState.update {
            it.copy(lens = next, settings = parkedSettings[next] ?: CaptureSettings(), readings = CameraReadings())
        }
    }

    fun onSelectControl(control: Control) = _uiState.update { it.copy(activeControl = control) }

    /** El anillo de [control] llegó a la marca [index]. */
    fun onDialTurned(control: Control, index: Int) {
        val state = _uiState.value
        changeSettings { turn(state.settings, state.readings, control, index) }
    }

    /** Pasa el control activo de Auto a manual, donde esté la cámara en ese momento, o de vuelta a Auto. */
    fun onToggleAuto() {
        val state = _uiState.value
        val dial = state.dial ?: return
        if (dial.isManual) {
            onBackToAuto(dial.control)
        } else {
            changeSettings { hold(state.settings, state.readings, dial.control) }
        }
    }

    fun onBackToAuto(control: Control) = changeSettings { backToAuto(_uiState.value.settings, control) }

    private fun changeSettings(change: LensControls.() -> CaptureSettings) {
        val state = _uiState.value
        if (!state.canTurnDial) return
        val controls = state.lenses[state.lens]?.controls ?: return
        val settings = controls.change()
        if (settings == state.settings) return
        val fixedBoth = state.settings.exposureFixed == 0 && settings.exposureFixed == 2 && !explainedFixedTogether
        if (fixedBoth) explainedFixedTogether = true
        _uiState.update {
            it.copy(
                settings = settings,
                message = if (fixedBoth) CameraMessage.EXPOSURE_FIXED_TOGETHER else it.message,
            )
        }
        engine.applySettings(settings)
    }

    fun onFormat(format: PhotoFormat) {
        remember { copy(format = format) }
        engine.applyOutputs(_uiState.value.outputs)
    }

    fun onHistogram(visible: Boolean) {
        remember { copy(histogram = visible) }
        engine.applyOutputs(_uiState.value.outputs)
    }

    fun onGrid(visible: Boolean) = remember { copy(grid = visible) }

    private fun remember(change: UserChoices.() -> UserChoices) {
        _uiState.update { it.copy(choices = it.choices.change()) }
        choiceStore.save(_uiState.value.choices)
    }

    /** Tocaron la imagen para enfocar, pero el enfoque lo fijó la persona: soltarlo sin preguntar sería perderlo. */
    fun onTapWithFixedFocus() = _uiState.update { it.copy(message = CameraMessage.FOCUS_FIXED) }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    private companion object {
        /** Desde aquí se nota la espera y conviene mostrar cuánto falta. */
        const val LONG_EXPOSURE_MILLIS = 500
    }
}

/** Cuántos de los dos valores de la exposición están fijos. */
private val CaptureSettings.exposureFixed: Int get() = listOfNotNull(iso, exposureNanos).size

private fun CameraUiState.withPhoto(result: PhotoResult): CameraUiState = when (result) {
    is PhotoResult.Saved -> copy(lastPhotoUri = result.uri, message = null)
    is PhotoResult.Failed -> copy(
        message = when (result.reason) {
            PhotoFailure.CAMERA -> CameraMessage.CAPTURE_FAILED
            PhotoFailure.STORAGE -> CameraMessage.STORAGE_FAILED
        },
    )
}
