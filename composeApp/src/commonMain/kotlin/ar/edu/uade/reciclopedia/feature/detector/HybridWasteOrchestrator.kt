package ar.edu.uade.reciclopedia.feature.detector

import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.ml.WasteClassMapper
import ar.edu.uade.reciclopedia.core.ml.WasteDetector
import ar.edu.uade.reciclopedia.core.ml.WasteSpatialAssociator
import ar.edu.uade.reciclopedia.core.model.*
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class HybridWasteOrchestrator(
    private val localDetector: WasteDetector,
    private val settingsRepository: DetectorSettingsRepository
) {
    suspend fun processScan(imageBuffer: PlatformImageBuffer): Result<RecyclabilityAssessment> = withContext(Dispatchers.Default) {
        runCatching {
            val config = settingsRepository.configFlow.value

            // 1. Inferencia local con TFLite
            val rawDetections = localDetector.detect(imageBuffer).getOrThrow()

            // 2. Filtrar por el slider de corte configurado por el usuario en la app
            val validDetections = rawDetections.filter { it.confidence >= config.minConfidenceThreshold }

            if (validDetections.isEmpty()) {
                // Caso sin detecciones certeras
                return@runCatching RecyclabilityAssessment(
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

            RecyclabilityAssessment(
                scanId = Uuid.random().toString(),
                overallStatus = primaryGroup.status,
                primaryMaterial = primaryGroup.displayName,
                instructions = instructions.distinctBy { it.actionTitle },
                estimatedCo2SavedGrams = co2Saved,
                confidenceScore = bestItem.primaryItem.confidence,
                analyzedBy = InferenceSource.EDGE_TFLITE,
                educationalNote = "Clasificado localmente en dispositivo mediante YOLO TFLite."
            )
        }
    }
}
