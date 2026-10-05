package ar.edu.uade.reciclopedia.feature.detector.presentation

import ar.edu.uade.reciclopedia.core.model.DetectionResult
import ar.edu.uade.reciclopedia.core.model.RecyclabilityAssessment

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Processing : ScanUiState
    data class Success(val assessment: RecyclabilityAssessment) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface ScanUiIntent {
    data object OnReset : ScanUiIntent
}
