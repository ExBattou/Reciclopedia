package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.ui.graphics.ImageBitmap
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import ar.edu.uade.reciclopedia.core.model.RecyclabilityAssessment

sealed interface ScanUiState {
    val detections: List<DetectionResult>
        get() = emptyList()

    val photo: ImageBitmap?
        get() = null

    data class Idle(override val detections: List<DetectionResult> = emptyList()) : ScanUiState
    data class Processing(override val photo: ImageBitmap) : ScanUiState
    data class Success(
        val assessment: RecyclabilityAssessment,
        override val photo: ImageBitmap,
        override val detections: List<DetectionResult>
    ) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface ScanUiIntent {
    data object OnReset : ScanUiIntent
}
