package ar.edu.uade.reciclopedia.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TrafficLightStatus {
    GREEN,  // Fácilmente reciclable (seco y limpio)
    YELLOW, // Reciclable con precaución o condicional
    RED     // No reciclable en el circuito tradicional (Basura / Orgánico)
}
