package ar.edu.uade.reciclopedia.feature.detector.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
actual fun CameraViewfinder(
    modifier: Modifier,
    onCaptureActionReady: (capture: () -> Unit) -> Unit,
    onImageCaptured: (PlatformImageBuffer, ImageBitmap) -> Unit,
    onPreviewFrame: (suspend (PlatformImageBuffer) -> Unit)?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier.background(Color(0xFF1E1E1E)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "📷 Permiso de Cámara Requerido",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Reciclopedia necesita acceso a la cámara para identificar y clasificar los residuos en tiempo real.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Conceder Permiso")
                }
            }
        }
    } else {
        var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

        val capturePhoto by rememberUpdatedState(onImageCaptured)
        val analyzeFrame by rememberUpdatedState(onPreviewFrame)
        val previewView = previewViewRef

        LaunchedEffect(previewView) {
            previewView?.let { view ->
                onCaptureActionReady {
                    if (view.previewStreamState.value == PreviewView.StreamState.STREAMING) {
                        view.bitmap?.let { photo ->
                            val input = photo.copy(Bitmap.Config.ARGB_8888, false)
                            if (input != null) {
                                capturePhoto(PlatformImageBuffer(input), photo.asImageBitmap())
                            } else {
                                photo.recycle()
                            }
                        }
                    }
                }
            }
        }

        LaunchedEffect(previewView, onPreviewFrame != null, lifecycleOwner) {
            val view = previewView ?: return@LaunchedEffect
            if (onPreviewFrame == null) return@LaunchedEffect
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val analyze = analyzeFrame ?: break
                    if (view.previewStreamState.value == PreviewView.StreamState.STREAMING) {
                        view.bitmap?.let { analyze(PlatformImageBuffer(it)) }
                    }
                    delay(250)
                }
            }
        }

        DisposableEffect(previewView, lifecycleOwner) {
            var provider: ProcessCameraProvider? = null
            var disposed = false
            val preview = Preview.Builder().build()
            if (previewView != null) {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    if (!disposed) {
                        try {
                            provider = future.get()
                            preview.setSurfaceProvider(previewView.surfaceProvider)
                            provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                        } catch (error: Exception) {
                            Log.e("Reciclopedia", "No se pudo iniciar la cámara", error)
                        }
                    }
                }, ContextCompat.getMainExecutor(context))
            }
            onDispose {
                disposed = true
                provider?.unbind(preview)
            }
        }

        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    previewViewRef = this
                }
            },
            modifier = modifier
        )
    }
}
