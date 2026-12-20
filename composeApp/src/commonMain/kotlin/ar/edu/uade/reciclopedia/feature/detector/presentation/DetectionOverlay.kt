package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Detection(val box: Rect, val label: String, val confidence: Float)

val deteccionesDePrueba = listOf(
    Detection(Rect(0.1f, 0.2f, 0.5f, 0.6f), "Botella PET", 0.92f),
    Detection(Rect(0.55f, 0.4f, 0.9f, 0.8f), "Lata", 0.78f)
)

@Composable
fun DetectionOverlay(detections: List<Detection>, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxSize()) {
        detections.forEach { d ->
            val topLeft = Offset(d.box.left * size.width, d.box.top * size.height)
            val boxSize = Size(d.box.width * size.width, d.box.height * size.height)
            drawRect(
                color = Color.Green,
                topLeft = topLeft,
                size = boxSize,
                style = Stroke(width = 3.dp.toPx())
            )
            val labelY = (topLeft.y - 20.dp.toPx()).coerceAtLeast(0f)
            drawText(
                textMeasurer = textMeasurer,
                text = "${d.label} ${(d.confidence * 100).toInt()}%",
                topLeft = Offset(topLeft.x, labelY),
                style = TextStyle(color = Color.Green, fontSize = 14.sp)
            )
        }
    }
}