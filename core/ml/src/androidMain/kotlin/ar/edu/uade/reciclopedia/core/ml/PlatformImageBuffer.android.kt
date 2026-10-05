package ar.edu.uade.reciclopedia.core.ml

import android.graphics.Bitmap

actual class PlatformImageBuffer(
    val bitmap: Bitmap
) {
    actual val width: Int get() = bitmap.width
    actual val height: Int get() = bitmap.height

    actual fun release() {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}
