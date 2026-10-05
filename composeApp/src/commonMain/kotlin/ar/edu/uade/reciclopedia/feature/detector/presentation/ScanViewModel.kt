package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.feature.detector.HybridWasteOrchestrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ScanViewModel(
    private val orchestrator: HybridWasteOrchestrator
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    fun processFrame(buffer: PlatformImageBuffer) {
        viewModelScope.launch {
            try {
                _uiState.value = ScanUiState.Processing
                val result = orchestrator.processScan(buffer)
                result.fold(
                    onSuccess = { assessment ->
                        _uiState.value = ScanUiState.Success(assessment)
                    },
                    onFailure = { error ->
                        _uiState.value = ScanUiState.Error(error.message ?: "Fallo en la inferencia")
                    }
                )
            } finally {
                // Fase 1: Zero-Storage, liberar inmediatamente el buffer nativo de memoria
                buffer.release()
            }
        }
    }

    fun reset() {
        _uiState.value = ScanUiState.Idle
    }
}
