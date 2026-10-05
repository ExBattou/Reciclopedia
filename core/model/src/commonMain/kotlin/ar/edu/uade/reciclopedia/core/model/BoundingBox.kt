package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
data class BoundingBox(
    val xMin: Float,
    val yMin: Float,
    val xMax: Float,
    val yMax: Float
) {
    val width: Float get() = (xMax - xMin).coerceAtLeast(0f)
    val height: Float get() = (yMax - yMin).coerceAtLeast(0f)
    val area: Float get() = width * height
}
