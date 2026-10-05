package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DetectionResult(
    val id: String,
    val label: String,
    val confidence: Float,
    val boundingBox: BoundingBox
)
