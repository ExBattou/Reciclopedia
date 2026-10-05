package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class InferenceSource {
    EDGE_TFLITE,
    CLOUD_GEMINI_VLM,
    CLOUD_OPENAI_VLM,
    EDGE_DEGRADED_FALLBACK
}

@Serializable
data class RecyclabilityAssessment(
    val scanId: String,
    val overallStatus: TrafficLightStatus,
    val primaryMaterial: String,
    val instructions: List<DisposalInstruction>,
    val estimatedCo2SavedGrams: Double,
    val confidenceScore: Float,
    val analyzedBy: InferenceSource,
    val educationalNote: String? = null
)
