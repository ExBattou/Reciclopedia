package ar.edu.uade.reciclopedia.feature.detector.presentation

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.util.concurrent.Executor

private const val FRAME_INTERVAL_NS = 66_000_000L
private const val TRACK_TIMEOUT_NS = 4_000_000_000L
private const val MAX_HISTORY = 120

internal suspend fun analyzeLivePreview(
    analysis: ImageAnalysis,
    executor: Executor,
    detect: suspend (PlatformImageBuffer) -> List<DetectionResult>,
    report: (List<DetectionResult>) -> Unit
) {
    val frames = Channel<ImageProxy>(Channel.CONFLATED, onUndeliveredElement = { it.close() })
    analysis.setAnalyzer(executor) { image ->
        if (frames.trySend(image).isFailure) image.close()
    }
    try {
        withContext(Dispatchers.Default) {
            val tracker = PreviewTracker()
            val history = ArrayDeque<ByteArray>()
            var inference: Deferred<List<DetectionResult>>? = null
            var lastFrame = 0L
            var lastDetection = 0L
            var historyExpired = false

            for (image in frames) {
                try {
                    val timestamp = image.imageInfo.timestamp
                    if (timestamp - lastFrame < FRAME_INTERVAL_NS) continue
                    lastFrame = timestamp
                    val luminance = image.readViewportLuminance()

                    val pending = inference
                    if (pending != null && pending.isCompleted) {
                        val detections = pending.await()
                        if (detections.isNotEmpty() && !historyExpired && history.isNotEmpty()) {
                            tracker.reset(history.removeFirst(), detections)
                            for (frame in history) tracker.advance(frame)
                            lastDetection = timestamp
                        }
                        history.clear()
                        historyExpired = false
                        inference = null
                    }

                    if (timestamp - lastDetection > TRACK_TIMEOUT_NS) tracker.clear()
                    tracker.advance(luminance)
                    val detections = tracker.detections()
                    withContext(Dispatchers.Main) { report(detections) }

                    // Keep recent frames so a model result can catch up to the current image.
                    if (inference == null) {
                        val buffer = PlatformImageBuffer(image.toViewportBitmap())
                        history.addLast(luminance)
                        inference = async { detect(buffer) }.also { task ->
                            task.invokeOnCompletion { buffer.release() }
                        }
                    } else if (history.size < MAX_HISTORY) {
                        history.addLast(luminance)
                    } else {
                        historyExpired = true
                    }
                } catch (error: IllegalArgumentException) {
                    Log.w("Reciclopedia", "No se pudo convertir un fotograma del visor", error)
                } finally {
                    image.close()
                }
            }
        }
    } finally {
        analysis.clearAnalyzer()
        frames.cancel()
    }
}

private fun ImageProxy.readViewportLuminance(): ByteArray {
    val crop = cropRect
    val plane = planes[0]
    val buffer = plane.buffer
    val rotation = imageInfo.rotationDegrees
    val gridWidth = PreviewTracker.WIDTH
    val gridHeight = PreviewTracker.HEIGHT
    val quarterTurn = rotation == 90 || rotation == 270
    val across = if (quarterTurn) {
        samplingOffsets(gridWidth, crop.height(), plane.rowStride, rotation == 90)
    } else {
        samplingOffsets(gridWidth, crop.width(), plane.pixelStride, rotation == 180)
    }
    val down = if (quarterTurn) {
        samplingOffsets(gridHeight, crop.width(), plane.pixelStride, rotation == 270)
    } else {
        samplingOffsets(gridHeight, crop.height(), plane.rowStride, rotation == 180)
    }
    val origin = buffer.position() + crop.top * plane.rowStride + crop.left * plane.pixelStride
    return ByteArray(gridWidth * gridHeight) { index ->
        buffer.get(origin + across[index % gridWidth] + down[index / gridWidth])
    }
}

private fun samplingOffsets(samples: Int, length: Int, stride: Int, reversed: Boolean): IntArray =
    IntArray(samples) { index ->
        val pixel = (2 * index + 1) * length / (2 * samples)
        (if (reversed) length - 1 - pixel else pixel) * stride
    }

private fun ImageProxy.toViewportBitmap(): Bitmap {
    val source = toBitmap()
    val crop = cropRect
    val rotation = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
    var viewport: Bitmap? = null
    try {
        viewport = Bitmap.createBitmap(source, crop.left, crop.top, crop.width(), crop.height(), rotation, true)
        return viewport
    } finally {
        if (viewport !== source) source.recycle()
    }
}
