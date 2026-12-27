package ar.edu.uade.reciclopedia.data.remote

/**
 * Credenciales del proyecto Supabase.
 *
 * No se leen de aca: se inyectan desde el punto de entrada de cada plataforma,
 * que las saca de local.properties. Ese archivo esta gitignoreado y el repo es
 * publico, asi que nunca hay que escribir una clave en el codigo.
 *
 * La publishable key (anon) es publica por diseno y viaja dentro del APK. Lo
 * unico que contiene a un atacante es el RLS de la base, no el secreto de la
 * clave. La secret key / service_role NO se usa nunca desde la app.
 */
data class SupabaseConfig(
    val url: String,
    val anonKey: String
) {
    init {
        require(url.isNotBlank()) { "SupabaseConfig.url esta vacio: revisa supabase.url en local.properties" }
        require(anonKey.isNotBlank()) { "SupabaseConfig.anonKey esta vacio: revisa supabase.anonKey en local.properties" }
    }

    private val base: String get() = url.trimEnd('/')

    val restUrl: String get() = "$base/rest/v1"
    val storageUrl: String get() = "$base/storage/v1"

    internal companion object {
        const val SCAN_IMAGES_BUCKET = "scan-images"
    }
}
