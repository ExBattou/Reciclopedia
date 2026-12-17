package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.model.DetectionResult

@Composable
expect fun CameraViewfinder(
    modifier: Modifier = Modifier,
    onCaptureActionReady: (capture: () -> Unit) -> Unit,
    onImageCaptured: (PlatformImageBuffer, ImageBitmap) -> Unit,
    onPreviewFrame: (suspend (PlatformImageBuffer) -> List<DetectionResult>)?,
    onPreviewDetections: (List<DetectionResult>) -> Unit
)
