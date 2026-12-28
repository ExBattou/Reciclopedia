package ar.edu.uade.reciclopedia.data.remote

import ar.edu.uade.reciclopedia.core.model.RecyclabilityAssessment
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Acceso a Supabase para escaneos y ranking (CLD-04).
 *
 * Habla con PostgREST y con Storage por HTTP usando Ktor, que ya es dependencia
 * del proyecto en commonMain, androidMain (OkHttp) e iosMain (Darwin). No agrega
 * ninguna dependencia nueva, asi que no toca el build de nadie.
 *
 * El esquema que hay del otro lado esta en supabase/schema.sql y se puede
 * verificar corriendo supabase/verify_cld03.sh.
 */
class SupabaseScanRepository(
    private val config: SupabaseConfig,
    private val client: HttpClient = createSupabaseHttpClient()
) {

    /**
     * Registra un escaneo. Si [jpegImage] no es null, primero sube la foto al
     * bucket privado y guarda su ruta en la fila.
     *
     * [facultyCode] y [pointsEarned] son parametros a proposito: hoy el dominio
     * no tiene ninguno de los dos. RecyclabilityAssessment no sabe de facultades
     * ni de puntaje, y no hay nada en la app que los calcule. Quien llame decide,
     * y cuando el equipo defina de donde salen, se cambia en un solo lugar.
     *
     * Devuelve [ScanUploadOutcome.AlreadyRecorded] si la base responde 409, que
     * es lo que pasa cuando la cola offline reintenta algo ya subido. Eso es un
     * exito: hay que sacar el elemento de la cola, no reintentarlo.
     */
    suspend fun recordScan(
        assessment: RecyclabilityAssessment,
        facultyCode: String,
        pointsEarned: Int,
        jpegImage: ByteArray? = null
    ): Result<ScanUploadOutcome> = runCatching {
        val imagePath = jpegImage?.let { uploadScanImage(assessment.scanId, it) }

        val response = client.post("${config.restUrl}/waste_scans") {
            supabaseHeaders()
            header("Prefer", "return=minimal")
            contentType(ContentType.Application.Json)
            setBody(assessment.toDto(facultyCode, pointsEarned, imagePath))
        }

        when (response.status) {
            HttpStatusCode.Created ->
                ScanUploadOutcome.Recorded(assessment.scanId, imagePath)

            // 409 = choque contra la PK. El escaneo ya estaba registrado.
            HttpStatusCode.Conflict ->
                ScanUploadOutcome.AlreadyRecorded(assessment.scanId)

            else -> throw SupabaseException(
                "No se pudo registrar el escaneo (HTTP ${response.status.value}): ${response.bodyAsText()}"
            )
        }
    }

    /** Ranking entre facultades. Incluye las que todavia no tienen escaneos. */
    suspend fun getFacultyLeaderboard(): Result<List<FacultyLeaderboardEntry>> = runCatching {
        val response = client.get("${config.restUrl}/v_faculty_leaderboard") {
            supabaseHeaders()
            parameter("select", "*")
            // El desempate por codigo es necesario: con todas las facultades en
            // cero, rank() las deja a todas en position 1 y sin segundo criterio
            // el orden de las filas no esta garantizado.
            parameter("order", "position,faculty_code")
        }
        response.requireSuccess("No se pudo leer el ranking")
        response.body()
    }

    /** Catalogo de facultades, para que el usuario elija la suya. */
    suspend fun getFaculties(): Result<List<Faculty>> = runCatching {
        val response = client.get("${config.restUrl}/faculties") {
            supabaseHeaders()
            parameter("select", "code,name")
            parameter("order", "name")
        }
        response.requireSuccess("No se pudo leer el catalogo de facultades")
        response.body()
    }

    /**
     * Sube la foto al bucket privado y devuelve su ruta, o null si falla.
     *
     * A proposito no propaga el error: si la imagen no sube, igual queremos
     * registrar el escaneo y que sume al ranking. La columna image_path es
     * nullable justamente para este caso.
     */
    private suspend fun uploadScanImage(scanId: String, jpeg: ByteArray): String? = runCatching {
        val path = "$scanId.jpg"
        val response = client.post(
            "${config.storageUrl}/object/${SupabaseConfig.SCAN_IMAGES_BUCKET}/$path"
        ) {
            supabaseHeaders()
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }
        if (response.status.isSuccess()) path else null
    }.getOrNull()

    private fun HttpRequestBuilder.supabaseHeaders() {
        // El header que autentica es apikey. Con las keys nuevas sb_publishable_
        // el Authorization solo no alcanza, porque no son JWT.
        header("apikey", config.anonKey)
        header(HttpHeaders.Authorization, "Bearer ${config.anonKey}")
    }

    private suspend fun io.ktor.client.statement.HttpResponse.requireSuccess(message: String) {
        if (!status.isSuccess()) {
            throw SupabaseException("$message (HTTP ${status.value}): ${bodyAsText()}")
        }
    }
}

class SupabaseException(message: String) : Exception(message)

internal fun createSupabaseHttpClient(): HttpClient = HttpClient {
    expectSuccess = false
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
        )
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 20_000
        socketTimeoutMillis = 20_000
    }
}

/**
 * Mapea el modelo de dominio a las columnas de waste_scans.
 *
 * Los coerce no son paranoia: la tabla tiene CHECK sobre confidence_score (0..1)
 * y points_earned (0..1000). Sin esto, un valor fuera de rango vuelve como 400 y
 * se pierde el escaneo.
 */
private fun RecyclabilityAssessment.toDto(
    facultyCode: String,
    pointsEarned: Int,
    imagePath: String?
): WasteScanDto = WasteScanDto(
    id = scanId,
    facultyCode = facultyCode,
    primaryMaterial = primaryMaterial,
    trafficLight = overallStatus.name,
    // El dominio guarda el tacho dentro de cada instruccion, no arriba de todo.
    // Tomamos el del primer paso, que es el destino final del residuo.
    targetBin = instructions.minByOrNull { it.stepOrder }?.targetBin?.name,
    confidenceScore = confidenceScore.coerceIn(0f, 1f),
    co2SavedGrams = estimatedCo2SavedGrams.coerceAtLeast(0.0),
    pointsEarned = pointsEarned.coerceIn(0, 1000),
    inferenceSource = analyzedBy.name,
    imagePath = imagePath
)
