package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.model.DetectionResult

@Composable
actual fun CameraViewfinder(
    modifier: Modifier,
    onCaptureActionReady: (capture: () -> Unit) -> Unit,
    onImageCaptured: (PlatformImageBuffer, ImageBitmap) -> Unit,
    onPreviewFrame: (suspend (PlatformImageBuffer) -> List<DetectionResult>)?,
    onPreviewDetections: (List<DetectionResult>) -> Unit
) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Text("Cámara iOS (AVFoundation)", color = Color.White)
    }
}
