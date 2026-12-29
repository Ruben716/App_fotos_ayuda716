package com.photomax.app.ui

import androidx.camera.core.SurfaceRequest
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.photomax.app.camera.CameraEngine
import com.photomax.app.camera.Lens
import com.photomax.app.camera.PhotoFailure
import com.photomax.app.camera.PhotoResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CameraViewModel(private val engine: CameraEngine) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val surfaceRequest: StateFlow<SurfaceRequest?> get() = engine.surfaceRequest

    private val cameraInUse = Mutex()

    init {
        viewModelScope.launch { engine.status.collect { status -> _uiState.update { it.copy(status = status) } } }
        viewModelScope.launch { engine.zoomRatio.collect { zoom -> _uiState.update { it.copy(zoomRatio = zoom) } } }
    }

    /**
     * Mantiene la cámara abierta mientras la pantalla esté visible; termina al cancelarse.
     *
     * Si la pantalla se recrea, la llamada nueva espera a que la anterior suelte la cámara.
     */
    suspend fun runCamera(owner: LifecycleOwner): Unit = cameraInUse.withLock {
        val lenses = engine.availableLenses()
        _uiState.update {
            // `lens` empieza en la trasera; después manda lo que se haya elegido, si todavía existe.
            // Sin cámaras se abre igual: es el motor quien publica el problema.
            val lens = if (it.lens in lenses) it.lens else lenses.firstOrNull() ?: it.lens
            it.copy(lens = lens, canSwitchLens = lenses.size > 1)
        }
        // collectLatest cancela la sesión anterior y espera a que termine antes de abrir la siguiente.
        _uiState.map { it.lens }.distinctUntilChanged().collectLatest { engine.runSession(owner, it) }
    }

    /** Botón en pantalla o tecla de volumen. Se ignora si la cámara no está lista. */
    fun onShutter() {
        if (!_uiState.value.canShoot) return
        // Se marca antes de lanzar la corrutina: un segundo toque ya encuentra el disparo ocupado.
        _uiState.update { it.copy(isCapturing = true) }
        viewModelScope.launch {
            try {
                val result = engine.takePhoto(
                    onShutter = { _uiState.update { it.copy(shutterTicks = it.shutterTicks + 1) } },
                )
                _uiState.update { it.withPhoto(result) }
            } finally {
                _uiState.update { it.copy(isCapturing = false) }
            }
        }
    }

    fun onSwitchLens() {
        if (!_uiState.value.canSwitchLens || _uiState.value.isCapturing) return
        _uiState.update { it.copy(lens = if (it.lens == Lens.BACK) Lens.FRONT else Lens.BACK) }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }
}

private fun CameraUiState.withPhoto(result: PhotoResult): CameraUiState = when (result) {
    is PhotoResult.Saved -> copy(lastPhotoUri = result.uri, message = null)
    is PhotoResult.Failed -> copy(
        message = when (result.reason) {
            PhotoFailure.CAMERA -> CameraMessage.CAPTURE_FAILED
            PhotoFailure.STORAGE -> CameraMessage.STORAGE_FAILED
        },
    )
}
