package ar.edu.uade.reciclopedia.feature.detector.presentation

import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlin.math.abs
import kotlin.math.roundToInt

internal class PreviewTracker {
    private data class Sample(val x: Int, val y: Int, val value: Int)

    private class Track(val detection: DetectionResult, val samples: List<Sample>) {
        var dx = 0
        var dy = 0
    }

    private val tracks = mutableListOf<Track>()

    fun reset(frame: ByteArray, detections: List<DetectionResult>) {
        tracks.clear()
        for (detection in detections.take(6)) {
            val box = detection.boundingBox
            val left = (box.xMin * WIDTH).roundToInt().coerceIn(0, WIDTH - 1)
            val right = (box.xMax * WIDTH).roundToInt().coerceIn(left + 1, WIDTH)
            val top = (box.yMin * HEIGHT).roundToInt().coerceIn(0, HEIGHT - 1)
            val bottom = (box.yMax * HEIGHT).roundToInt().coerceIn(top + 1, HEIGHT)
            val samples = buildList {
                for (y in top until bottom step maxOf(1, (bottom - top) / 9)) {
                    for (x in left until right step maxOf(1, (right - left) / 7)) {
                        add(Sample(x, y, frame[y * WIDTH + x].toInt() and 0xFF))
                    }
                }
            }
            tracks.add(Track(detection, samples))
        }
    }

    fun advance(frame: ByteArray) {
        val iterator = tracks.iterator()
        while (iterator.hasNext()) {
            if (!move(iterator.next(), frame)) iterator.remove()
        }
    }

    fun detections(): List<DetectionResult> = tracks.map { track ->
        val x = track.dx.toFloat() / WIDTH
        val y = track.dy.toFloat() / HEIGHT
        val box = track.detection.boundingBox
        track.detection.copy(boundingBox = BoundingBox(
            xMin = (box.xMin + x).coerceIn(0f, 1f),
            yMin = (box.yMin + y).coerceIn(0f, 1f),
            xMax = (box.xMax + x).coerceIn(0f, 1f),
            yMax = (box.yMax + y).coerceIn(0f, 1f)
        ))
    }

    fun clear() = tracks.clear()

    private fun move(track: Track, frame: ByteArray): Boolean {
        var bestX = track.dx
        var bestY = track.dy
        var bestScore = Float.POSITIVE_INFINITY

        fun tryOffset(dx: Int, dy: Int) {
            var difference = 0
            for (sample in track.samples) {
                val x = sample.x + dx
                val y = sample.y + dy
                if (x !in 0 until WIDTH || y !in 0 until HEIGHT) return
                difference += abs((frame[y * WIDTH + x].toInt() and 0xFF) - sample.value)
            }
            val movement = abs(dx - track.dx) + abs(dy - track.dy)
            val score = difference.toFloat() / track.samples.size + movement * 0.18f
            if (score < bestScore) {
                bestScore = score
                bestX = dx
                bestY = dy
            }
        }

        for (dy in track.dy - 12..track.dy + 12 step 3) {
            for (dx in track.dx - 12..track.dx + 12 step 3) {
                tryOffset(dx, dy)
            }
        }
        val nearbyX = bestX
        val nearbyY = bestY
        for (dy in nearbyY - 2..nearbyY + 2) {
            for (dx in nearbyX - 2..nearbyX + 2) {
                tryOffset(dx, dy)
            }
        }
        if (bestScore > 24f) return false
        track.dx = bestX
        track.dy = bestY
        return true
    }

    companion object {
        const val WIDTH = 96
        const val HEIGHT = 144
    }
}
