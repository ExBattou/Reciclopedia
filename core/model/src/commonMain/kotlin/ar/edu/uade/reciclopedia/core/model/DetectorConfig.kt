package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DetectorConfig(
    // 1. Umbral mínimo de detección local (TFLite Cutoff): por debajo se ignora como ruido
    val minConfidenceThreshold: Float = 0.40f,

    // 2. Umbral de certeza local vs nube (Cloud VLM Fallback)
    val cloudFallbackThreshold: Float = 0.70f,

    // 3. Umbral de asociación geométrica tapa/botella (IoA)
    val spatialIoAThreshold: Float = 0.55f,

    // 4. Modo Debug: dibujar bounding boxes y etiquetas de desarrollo sobre la cámara
    val showDebugBoundingBoxes: Boolean = true
)
