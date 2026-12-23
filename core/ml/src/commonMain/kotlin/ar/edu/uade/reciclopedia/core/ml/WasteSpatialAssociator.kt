package ar.edu.uade.reciclopedia.core.ml

import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlin.math.max
import kotlin.math.min

data class CompositeWasteItem(
    val primaryItem: DetectionResult,
    val attachedComponents: List<DetectionResult>
)

object WasteSpatialAssociator {

    /** Grupos que pueden ser contenedor padre (la botella). */
    private val PARENT_GROUPS = setOf(LocalWasteGroup.PLASTIC, LocalWasteGroup.GLASS)

    /** Grupos que son componentes hijos de una botella: tapa y etiqueta. */
    private val CHILD_GROUPS = setOf(LocalWasteGroup.BOTTLE_CAP, LocalWasteGroup.BOTTLE_LABEL)

    /**
     * Asocia componentes hijos (tapas y etiquetas) a un contenedor padre
     * (botella de plástico o vidrio) basándose en la métrica IoA
     * (Intersection over Area del hijo). Cada hijo va al padre con el que
     * más se superpone; si ninguno supera el umbral, queda como ítem suelto.
     */
    fun associate(
        detections: List<DetectionResult>,
        spatialIoAThreshold: Float
    ): List<CompositeWasteItem> {
        val parents = detections.filter {
            WasteClassMapper.mapRawLabelToGroup(it.label) in PARENT_GROUPS
        }

        val children = detections.filter {
            WasteClassMapper.mapRawLabelToGroup(it.label) in CHILD_GROUPS
        }

        val nonRelational = detections.filter { it !in parents && it !in children }

        val associatedMap = parents.associateWith { mutableListOf<DetectionResult>() }.toMutableMap()
        val orphanChildren = mutableListOf<DetectionResult>()

        for (child in children) {
            var bestParent: DetectionResult? = null
            var bestIoA = 0f

            for (parent in parents) {
                val ioa = calculateIntersectionOverChildArea(child.boundingBox, parent.boundingBox)
                if (ioa >= spatialIoAThreshold && ioa > bestIoA) {
                    bestIoA = ioa
                    bestParent = parent
                }
            }

            if (bestParent != null) {
                associatedMap[bestParent]?.add(child)
            } else {
                orphanChildren.add(child)
            }
        }

        val result = mutableListOf<CompositeWasteItem>()

        associatedMap.forEach { (parent, attached) ->
            result.add(CompositeWasteItem(primaryItem = parent, attachedComponents = attached))
        }

        orphanChildren.forEach { orphan ->
            result.add(CompositeWasteItem(primaryItem = orphan, attachedComponents = emptyList()))
        }

        nonRelational.forEach { item ->
            result.add(CompositeWasteItem(primaryItem = item, attachedComponents = emptyList()))
        }

        return result
    }

    private fun calculateIntersectionOverChildArea(child: BoundingBox, parent: BoundingBox): Float {
        val xMinInter = max(child.xMin, parent.xMin)
        val yMinInter = max(child.yMin, parent.yMin)
        val xMaxInter = min(child.xMax, parent.xMax)
        val yMaxInter = min(child.yMax, parent.yMax)

        if (xMaxInter <= xMinInter || yMaxInter <= yMinInter) return 0f

        val intersectionArea = (xMaxInter - xMinInter) * (yMaxInter - yMinInter)
        val childArea = child.area

        return if (childArea > 0f) intersectionArea / childArea else 0f
    }
}