package ar.edu.uade.reciclopedia.core.ml

import ar.edu.uade.reciclopedia.core.model.DisposalInstruction
import ar.edu.uade.reciclopedia.core.model.TargetBin
import ar.edu.uade.reciclopedia.core.model.TrafficLightStatus

enum class LocalWasteGroup(
    val displayName: String,
    val status: TrafficLightStatus,
    val defaultBin: TargetBin,
    val baseCo2SavedGrams: Double,
    val instructions: List<DisposalInstruction>
) {
    PLASTIC(
        displayName = "Plástico Reciclable",
        status = TrafficLightStatus.GREEN,
        defaultBin = TargetBin.RECYCLABLES_GREEN,
        baseCo2SavedGrams = 85.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Vaciar y escurrir",
                instructionDetail = "Asegurate de que no queden líquidos ni restos pegajosos.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Aplanar envase",
                instructionDetail = "Reducí el volumen aplastando la botella antes de tirarla.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 3,
                actionTitle = "Arrojar a Tacho Verde",
                instructionDetail = "Descartar en la campana verde de reciclables limpios de UADE.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = false
            )
        )
    ),

    PAPER_CARDBOARD(
        displayName = "Papel o Cartón",
        status = TrafficLightStatus.GREEN,
        defaultBin = TargetBin.RECYCLABLES_GREEN,
        baseCo2SavedGrams = 60.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Verificar estado seco",
                instructionDetail = "Si tiene grasa de comida o aceite, debe ir al tacho negro.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Descartar limpio",
                instructionDetail = "Plegar cajas y depositar en el tacho verde.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = false
            )
        )
    ),

    METAL(
        displayName = "Metal / Lata de Bebida",
        status = TrafficLightStatus.GREEN,
        defaultBin = TargetBin.RECYCLABLES_GREEN,
        baseCo2SavedGrams = 140.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Vaciar contenido",
                instructionDetail = "La lata debe estar totalmente vacía y seca.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Aplastar y descartar",
                instructionDetail = "Aplastá la lata y tiralá al tacho verde.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = false
            )
        )
    ),

    GLASS(
        displayName = "Vidrio",
        status = TrafficLightStatus.YELLOW,
        defaultBin = TargetBin.RECYCLABLES_GREEN,
        baseCo2SavedGrams = 50.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Manipular con precaución",
                instructionDetail = "Evitar que se rompa para proteger al personal de maestranza.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Depositar entero",
                instructionDetail = "Colocar con cuidado en el tacho verde seco.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = false
            )
        )
    ),

    BOTTLE_CAP(
        displayName = "Tapa Plástica a Rosca",
        status = TrafficLightStatus.GREEN,
        defaultBin = TargetBin.BOTTLE_CAP_CAMPAIGN,
        baseCo2SavedGrams = 15.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Separar de la botella",
                instructionDetail = "Desenroscá la tapa para facilitar el reciclado del cuerpo.",
                targetBin = TargetBin.BOTTLE_CAP_CAMPAIGN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Depositar en urna de tapitas",
                instructionDetail = "Donar en el contenedor especial de tapitas UADE / Hospital Garrahan.",
                targetBin = TargetBin.BOTTLE_CAP_CAMPAIGN,
                requiresManualAction = false
            )
        )
    ),

    BOTTLE_LABEL(
        displayName = "Etiqueta Plástica",
        status = TrafficLightStatus.YELLOW,
        defaultBin = TargetBin.RECYCLABLES_GREEN,
        baseCo2SavedGrams = 10.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Retirar la etiqueta",
                instructionDetail = "Despegá o cortá la etiqueta del cuerpo de la botella para que cada material se recicle por separado.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 2,
                actionTitle = "Verificar que esté limpia",
                instructionDetail = "Si tiene restos de pegamento o comida, va al tacho negro.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = true
            ),
            DisposalInstruction(
                stepOrder = 3,
                actionTitle = "Arrojar a Tacho Verde",
                instructionDetail = "Descartar la etiqueta limpia en la campana verde de reciclables de UADE.",
                targetBin = TargetBin.RECYCLABLES_GREEN,
                requiresManualAction = false
            )
        )
    ),

    GENERAL_TRASH(
        displayName = "Basura / No Reciclable",
        status = TrafficLightStatus.RED,
        defaultBin = TargetBin.RESIDUALS_BLACK,
        baseCo2SavedGrams = 0.0,
        instructions = listOf(
            DisposalInstruction(
                stepOrder = 1,
                actionTitle = "Descarte directo",
                instructionDetail = "Este residuo no es apto para reciclaje. Arrojar en el tacho negro de basura común.",
                targetBin = TargetBin.RESIDUALS_BLACK,
                requiresManualAction = false
            )
        )
    )
}

object WasteClassMapper {

    /**
     * Mapea etiquetas del modelo (tanto el modelo de 10 clases como TACO/YOLO)
     * a las categorías consolidadas de UADE Reciclopedia.
     */
    fun mapRawLabelToGroup(rawLabel: String): LocalWasteGroup {
        val normalized = rawLabel.trim().lowercase()
        return when {
            // Tapas plásticas
            normalized in setOf("bottle cap", "plastic bottle cap", "plastic lid", "cap", "lid") ->
                LocalWasteGroup.BOTTLE_CAP

            // Etiquetas plásticas
            normalized in setOf("bottle label", "bottle_label", "plastic label", "label", "wrapper", "sleeve") ->
                LocalWasteGroup.BOTTLE_LABEL

            // Plásticos
            normalized.contains("plastic") || normalized in setOf("bottle", "bottle_body", "pet", "hdpe") ->
                LocalWasteGroup.PLASTIC

            // Papel y Cartón
            normalized in setOf("paper", "cardboard", "normal paper", "corrugated carton", "carton") ->
                LocalWasteGroup.PAPER_CARDBOARD

            // Metales / Latas
            normalized.contains("metal") || normalized in setOf("can", "drink can", "aluminum_can", "food can") ->
                LocalWasteGroup.METAL

            // Vidrio
            normalized.contains("glass") ->
                LocalWasteGroup.GLASS

            // Basura / No reciclable (Food waste, Not Recyclable, Textile, Wooden, Leather, Ceramic, etc.)
            else ->
                LocalWasteGroup.GENERAL_TRASH
        }
    }
}
