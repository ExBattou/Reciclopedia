package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TargetBin(
    val title: String,
    val containerColorHex: Long
) {
    RECYCLABLES_GREEN(
        title = "Tacho Verde (Reciclables Limpios)",
        containerColorHex = 0xFF2E7D32 // Verde oscuro
    ),
    RESIDUALS_BLACK(
        title = "Tacho Negro (Basura Común)",
        containerColorHex = 0xFF212121 // Negro carbón
    ),
    BOTTLE_CAP_CAMPAIGN(
        title = "Campaña de Tapitas (Garrahan / UADE)",
        containerColorHex = 0xFF1976D2 // Azul
    ),
    SPECIAL_E_WASTE(
        title = "Punto RAEE (Residuos Electrónicos)",
        containerColorHex = 0xFFF57C00 // Naranja
    )
}
