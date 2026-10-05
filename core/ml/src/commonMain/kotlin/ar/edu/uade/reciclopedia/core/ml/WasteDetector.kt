package ar.edu.uade.reciclopedia.core.ml

import ar.edu.uade.reciclopedia.core.model.DetectionResult

expect class PlatformImageBuffer {
    val width: Int
    val height: Int
    fun release()
}

interface WasteDetector {
    val isInitialized: Boolean
    suspend fun initialize(): Result<Unit>
    suspend fun detect(imageBuffer: PlatformImageBuffer): Result<List<DetectionResult>>
    fun close()
}
