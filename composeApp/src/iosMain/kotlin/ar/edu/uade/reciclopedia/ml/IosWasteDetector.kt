package ar.edu.uade.reciclopedia.ml

import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.ml.WasteDetector
import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IosWasteDetector : WasteDetector {

    override var isInitialized: Boolean = false
        private set

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            // Inicialización de CoreML / TFLite C para iOS
            isInitialized = true
        }
    }

    override suspend fun detect(imageBuffer: PlatformImageBuffer): Result<List<DetectionResult>> = withContext(Dispatchers.Default) {
        runCatching {
            // Inferencia en iOS (placeholder listo para enlazar con Metal/CoreML)
            emptyList<DetectionResult>()
        }
    }

    override fun close() {
        isInitialized = false
    }
}
