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

    /**
     * Asocia componentes hijos (como tapas) a un contenedor padre (botella)
     * basándose en la métrica IoA (Intersection over Area del hijo).
     */
    fun associate(
        detections: List<DetectionResult>,
        spatialIoAThreshold: Float
    ): List<CompositeWasteItem> {
        val parents = detections.filter {
            val group = WasteClassMapper.mapRawLabelToGroup(it.label)
            group == LocalWasteGroup.PLASTIC || group == LocalWasteGroup.GLASS
        }

        val children = detections.filter {
            val group = WasteClassMapper.mapRawLabelToGroup(it.label)
            group == LocalWasteGroup.BOTTLE_CAP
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
