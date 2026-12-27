package ar.edu.uade.reciclopedia.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Calca exactamente las columnas de public.waste_scans (ver supabase/schema.sql).
 *
 * El id lo genera el cliente: es el scanId del RecyclabilityAssessment. Mandarlo
 * desde la app es lo que hace idempotentes los reintentos, porque un reenvio
 * choca contra la PK y la base responde 409 en vez de duplicar los puntos.
 */
@Serializable
internal data class WasteScanDto(
    val id: String,
    @SerialName("faculty_code") val facultyCode: String,
    @SerialName("primary_material") val primaryMaterial: String,
    @SerialName("traffic_light") val trafficLight: String,
    @SerialName("target_bin") val targetBin: String? = null,
    @SerialName("confidence_score") val confidenceScore: Float,
    @SerialName("co2_saved_grams") val co2SavedGrams: Double,
    @SerialName("points_earned") val pointsEarned: Int,
    @SerialName("inference_source") val inferenceSource: String,
    @SerialName("image_path") val imagePath: String? = null
)

/** Una fila de public.v_faculty_leaderboard. */
@Serializable
data class FacultyLeaderboardEntry(
    @SerialName("faculty_code") val facultyCode: String,
    @SerialName("faculty_name") val facultyName: String,
    @SerialName("total_scans") val totalScans: Long,
    @SerialName("total_points") val totalPoints: Long,
    @SerialName("total_co2_saved_grams") val totalCo2SavedGrams: Double,
    val position: Long
)

/** Una fila de public.faculties. */
@Serializable
data class Faculty(
    val code: String,
    val name: String
)

/** Resultado de registrar un escaneo. */
sealed interface ScanUploadOutcome {
    /** Se inserto la fila. */
    data class Recorded(val scanId: String, val imagePath: String?) : ScanUploadOutcome

    /**
     * Ya existia una fila con ese scanId: la base devolvio 409.
     *
     * Es un EXITO, no un error. Pasa cuando la cola offline reintenta algo que
     * ya se habia subido. Quien consuma esto tiene que sacar el escaneo de la
     * cola, no reintentarlo: si lo trata como fallo, la cola se traba para
     * siempre con ese elemento.
     */
    data class AlreadyRecorded(val scanId: String) : ScanUploadOutcome
}
