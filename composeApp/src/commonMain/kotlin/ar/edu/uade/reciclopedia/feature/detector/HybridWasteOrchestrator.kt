package ar.edu.uade.reciclopedia.feature.detector

import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.ml.WasteClassMapper
import ar.edu.uade.reciclopedia.core.ml.WasteDetector
import ar.edu.uade.reciclopedia.core.ml.WasteSpatialAssociator
import ar.edu.uade.reciclopedia.core.model.*
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal data class ScanResult(
    val assessment: RecyclabilityAssessment,
    val detections: List<DetectionResult>
)

@OptIn(ExperimentalUuidApi::class)
class HybridWasteOrchestrator(
    private val localDetector: WasteDetector,
    private val settingsRepository: DetectorSettingsRepository
) {
    suspend fun detectFrame(imageBuffer: PlatformImageBuffer): Result<List<DetectionResult>> =
        detectFrame(imageBuffer, settingsRepository.configFlow.value)

    private suspend fun detectFrame(
        imageBuffer: PlatformImageBuffer,
        config: DetectorConfig
    ): Result<List<DetectionResult>> = localDetector.detect(imageBuffer).map { detections ->
        val candidates = detections
            .filter { it.confidence >= config.minConfidenceThreshold && it.boundingBox.area > 0f }
            .sortedByDescending { it.confidence }
        val selected = mutableListOf<DetectionResult>()
        for (candidate in candidates) {
            if (selected.none { isDuplicateDetection(it, candidate) }) {
                selected.add(candidate)
            }
        }
        selected
    }

    private fun isDuplicateDetection(first: DetectionResult, second: DetectionResult): Boolean {
        val firstBox = first.boundingBox
        val secondBox = second.boundingBox
        val width = min(firstBox.xMax, secondBox.xMax) - max(firstBox.xMin, secondBox.xMin)
        val height = min(firstBox.yMax, secondBox.yMax) - max(firstBox.yMin, secondBox.yMin)
        if (width <= 0f || height <= 0f) return false
        val intersection = width * height
        val threshold = if (first.label == second.label) 0.55f else 0.85f
        return intersection / (firstBox.area + secondBox.area - intersection) > threshold
    }

    internal suspend fun processScan(imageBuffer: PlatformImageBuffer): Result<ScanResult> = withContext(Dispatchers.Default) {
        val config = settingsRepository.configFlow.value
        detectFrame(imageBuffer, config).mapCatching { validDetections ->

            if (validDetections.isEmpty()) {
                // Caso sin detecciones certeras
                val assessment = RecyclabilityAssessment(
                    scanId = Uuid.random().toString(),
                    overallStatus = TrafficLightStatus.RED,
                    primaryMaterial = "No identificado",
                    instructions = listOf(
                        DisposalInstruction(
                            stepOrder = 1,
                            actionTitle = "Reintentar escaneo",
                            instructionDetail = "Acercá la cámara a 30 cm con buena luz o revisá los umbrales en configuración.",
                            targetBin = TargetBin.RESIDUALS_BLACK,
                            requiresManualAction = false
                        )
                    ),
                    estimatedCo2SavedGrams = 0.0,
                    confidenceScore = 0.0f,
                    analyzedBy = InferenceSource.EDGE_TFLITE,
                    educationalNote = "No se detectaron residuos reciclables reconocibles con el umbral actual."
                )
                return@mapCatching ScanResult(assessment, validDetections)
            }

            // 3. Asociación geométrica espacial (IoA) entre tapas y botellas
            val compositeItems = WasteSpatialAssociator.associate(
                detections = validDetections,
                spatialIoAThreshold = config.spatialIoAThreshold
            )

            // Tomar el residuo primario de mayor confianza o tamaño
            val bestItem = compositeItems.maxByOrNull { it.primaryItem.confidence } ?: compositeItems.first()
            val primaryGroup = WasteClassMapper.mapRawLabelToGroup(bestItem.primaryItem.label)

            val instructions = mutableListOf<DisposalInstruction>()
            var co2Saved = primaryGroup.baseCo2SavedGrams

            // Si tiene componentes adjuntos (ej: tapa en botella)
            if (bestItem.attachedComponents.isNotEmpty()) {
                bestItem.attachedComponents.forEach { child ->
                    val childGroup = WasteClassMapper.mapRawLabelToGroup(child.label)
                    instructions.addAll(childGroup.instructions)
                    co2Saved += childGroup.baseCo2SavedGrams
                }
            }
            instructions.addAll(primaryGroup.instructions)

            val assessment = RecyclabilityAssessment(
                scanId = Uuid.random().toString(),
                overallStatus = primaryGroup.status,
                primaryMaterial = primaryGroup.displayName,
                instructions = instructions.distinctBy { it.actionTitle },
                estimatedCo2SavedGrams = co2Saved,
                confidenceScore = bestItem.primaryItem.confidence,
                analyzedBy = InferenceSource.EDGE_TFLITE,
                educationalNote = "Clasificado localmente en dispositivo mediante YOLO TFLite."
            )
            ScanResult(assessment, listOf(bestItem.primaryItem) + bestItem.attachedComponents)
        }
    }
}
