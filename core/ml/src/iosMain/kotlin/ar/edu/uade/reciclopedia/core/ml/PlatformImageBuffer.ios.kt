package ar.edu.uade.reciclopedia.core.ml

actual class PlatformImageBuffer(
    val rawBytes: ByteArray,
    actual val width: Int,
    actual val height: Int
) {
    actual fun release() {
        // En iOS el runtime de Kotlin/Native gestiona la memoria de ByteArray
    }
}
