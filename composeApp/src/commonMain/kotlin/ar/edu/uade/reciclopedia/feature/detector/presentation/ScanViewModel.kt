package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import ar.edu.uade.reciclopedia.feature.detector.HybridWasteOrchestrator
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ScanViewModel(
    private val orchestrator: HybridWasteOrchestrator
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    suspend fun analyzePreview(buffer: PlatformImageBuffer): List<DetectionResult> =
        if (_uiState.value is ScanUiState.Idle) {
            orchestrator.detectFrame(buffer).getOrDefault(emptyList())
        } else {
            emptyList()
        }

    fun showPreviewDetections(detections: List<DetectionResult>) {
        if (_uiState.value is ScanUiState.Idle) {
            _uiState.value = ScanUiState.Idle(detections)
        }
    }

    fun processFrame(buffer: PlatformImageBuffer, photo: ImageBitmap) {
        if (_uiState.value !is ScanUiState.Idle) {
            buffer.release()
            return
        }
        val processing = ScanUiState.Processing(photo)
        _uiState.value = processing
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = orchestrator.processScan(buffer)
                if (_uiState.value !== processing) return@launch
                result.fold(
                    onSuccess = { scan ->
                        _uiState.value = ScanUiState.Success(scan.assessment, photo, scan.detections)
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
        _uiState.value = ScanUiState.Idle()
    }
}
