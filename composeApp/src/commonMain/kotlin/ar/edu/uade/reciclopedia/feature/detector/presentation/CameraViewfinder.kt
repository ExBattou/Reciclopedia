package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer

@Composable
expect fun CameraViewfinder(
    modifier: Modifier = Modifier,
    onCaptureActionReady: (capture: () -> Unit) -> Unit,
    onImageCaptured: (PlatformImageBuffer) -> Unit
)
