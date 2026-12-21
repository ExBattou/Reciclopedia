package ar.edu.uade.reciclopedia.feature.detector.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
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
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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
        val reportDetections by rememberUpdatedState(onPreviewDetections)
        val previewView = previewViewRef
        val analysis = remember {
            ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
        }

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

        LaunchedEffect(analysis, onPreviewFrame != null, lifecycleOwner) {
            val detect = onPreviewFrame ?: return@LaunchedEffect
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                analyzeLivePreview(analysis, ContextCompat.getMainExecutor(context), detect) {
                    reportDetections(it)
                }
            }
        }

        DisposableEffect(previewView, analysis, lifecycleOwner) {
            var provider: ProcessCameraProvider? = null
            var disposed = false
            val preview = Preview.Builder().build()
            if (previewView != null) {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    previewView.doOnLayout {
                        if (disposed) return@doOnLayout
                        try {
                            val cameraProvider = future.get()
                            provider = cameraProvider
                            preview.setSurfaceProvider(previewView.surfaceProvider)
                            val viewPort = checkNotNull(previewView.viewPort)
                            val group = UseCaseGroup.Builder()
                                .setViewPort(viewPort)
                                .addUseCase(preview)
                                .addUseCase(analysis)
                                .build()
                            cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, group)
                        } catch (error: Exception) {
                            Log.w("Reciclopedia", "No se pudo iniciar el análisis del visor", error)
                            provider?.let { cameraProvider ->
                                cameraProvider.unbind(preview, analysis)
                                runCatching {
                                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                                }.onFailure { Log.e("Reciclopedia", "No se pudo iniciar la cámara", it) }
                            }
                        }
                    }
                }, ContextCompat.getMainExecutor(context))
            }
            onDispose {
                disposed = true
                provider?.unbind(preview, analysis)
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
