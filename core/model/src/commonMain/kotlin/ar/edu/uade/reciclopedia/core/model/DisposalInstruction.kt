package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DisposalInstruction(
    val stepOrder: Int,
    val actionTitle: String,
    val instructionDetail: String,
    val targetBin: TargetBin,
    val requiresManualAction: Boolean
)
