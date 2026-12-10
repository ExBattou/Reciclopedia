package ar.edu.uade.reciclopedia.feature.detector.presentation

import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import ar.edu.uade.reciclopedia.core.model.RecyclabilityAssessment

sealed interface ScanUiState {
    val detections: List<DetectionResult>
        get() = emptyList()

    data object Idle : ScanUiState {
        override val detections = listOf(
            DetectionResult(
                id = "demo-bottle",
                label = "Botella PET",
                confidence = 0.92f,
                boundingBox = BoundingBox(xMin = 0.24f, yMin = 0.34f, xMax = 0.76f, yMax = 0.72f)
            ),
            DetectionResult(
                id = "demo-cap",
                label = "Tapa",
                confidence = 0.83f,
                boundingBox = BoundingBox(xMin = 0.40f, yMin = 0.25f, xMax = 0.60f, yMax = 0.34f)
            )
        )
    }

    data object Processing : ScanUiState
    data class Success(val assessment: RecyclabilityAssessment) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface ScanUiIntent {
    data object OnReset : ScanUiIntent
}
