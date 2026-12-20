package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    settingsRepository: DetectorSettingsRepository,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val config by settingsRepository.configFlow.collectAsState()
    var captureTrigger by remember { mutableStateOf<(() -> Unit)?>(null) }
    val analyzingPreview = config.showDebugBoundingBoxes && uiState is ScanUiState.Idle
    val detections = if (config.showDebugBoundingBoxes) uiState.detections else emptyList()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reciclopedia UADE", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        viewModel.reset()
                        onNavigateToSettings()
                    }) {
                        Text(text = "⚙️", fontSize = 20.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.5f),
                    titleContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(paddingValues)
        ) {
            // Visor de Cámara Real (CameraX en Android)
            Box(Modifier.fillMaxSize()){
                CameraViewfinder(
                    modifier = Modifier.fillMaxSize(),
                    onCaptureActionReady = { action ->
                        captureTrigger = action
                    },
                    onImageCaptured = viewModel::processFrame,
                    onPreviewFrame = if (analyzingPreview) viewModel::analyzePreview else null,
                    onPreviewDetections = viewModel::showPreviewDetections
                )
                DetectionOverlay(deteccionesDePrueba)
            }

            uiState.photo?.let { photo ->
                Image(
                    bitmap = photo,
                    contentDescription = "Foto del escaneo",
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.FillBounds
                )
            }

            if (detections.isNotEmpty()) {
                DetectionOverlay(detections, Modifier.matchParentSize().clipToBounds())
            }

            // Marco visual de enfoque superpuesto sobre la cámara
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .fillMaxHeight(0.65f)
                        .border(
                            width = 2.dp,
                            color = Color.White.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(20.dp)
                        ),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                    ) {
                        Text(
                            text = "Encuadre de residuo",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Barra inferior con botón de disparo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    enabled = uiState is ScanUiState.Idle && captureTrigger != null,
                    onClick = {
                        captureTrigger?.invoke()
                    },
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("📸", fontSize = 30.sp)
                }
            }

            // Estado de procesamiento
            if (uiState is ScanUiState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(color = Color.Green)
                        Text(
                            text = "Analizando residuo con IA...",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // BottomSheet con el resultado
            (uiState as? ScanUiState.Success)?.let { successState ->
                ScanResultBottomSheet(
                    assessment = successState.assessment,
                    photoPreview = {
                        val photo = successState.photo
                        Box(
                            Modifier
                                .height(200.dp)
                                .aspectRatio(photo.width.toFloat() / photo.height)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            Image(
                                bitmap = photo,
                                contentDescription = "Foto capturada",
                                modifier = Modifier.matchParentSize(),
                                contentScale = ContentScale.FillBounds
                            )
                            if (detections.isNotEmpty()) {
                                DetectionOverlay(detections, Modifier.matchParentSize())
                            }
                        }
                    },
                    onDismiss = { viewModel.reset() }
                )
            }

            // Diálogo de error
            (uiState as? ScanUiState.Error)?.let { errorState ->
                AlertDialog(
                    onDismissRequest = { viewModel.reset() },
                    title = { Text("Aviso de Detección") },
                    text = { Text(errorState.message) },
                    confirmButton = {
                        TextButton(onClick = { viewModel.reset() }) {
                            Text("Entendido")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DetectionOverlay(detections: List<DetectionResult>, modifier: Modifier) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        color = Color.White,
        fontSize = 13.sp
    )

    Canvas(modifier) {
        val labelInset = 4.dp.toPx()
        val labelPadding = Offset(5.dp.toPx(), 2.dp.toPx())
        val labelCornerRadius = CornerRadius(5.dp.toPx())

        for (detection in detections) {
            val box = detection.boundingBox
            val topLeft = Offset(box.xMin * size.width, box.yMin * size.height)
            drawRect(
                color = Color(0xFF66BB6A),
                topLeft = topLeft,
                size = Size(box.width * size.width, box.height * size.height),
                style = Stroke(width = 2.dp.toPx())
            )

            val confidence = (detection.confidence * 100).roundToInt()
            val label = textMeasurer.measure(
                text = "${detection.label} · $confidence%",
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = (size.width - 2 * labelPadding.x).toInt().coerceAtLeast(0))
            )
            val labelSize = Size(
                label.size.width + 2 * labelPadding.x,
                label.size.height + 2 * labelPadding.y
            )
            val labelTopLeft = Offset(
                (topLeft.x + labelInset).coerceIn(0f, (size.width - labelSize.width).coerceAtLeast(0f)),
                (topLeft.y + labelInset).coerceIn(0f, (size.height - labelSize.height).coerceAtLeast(0f))
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.8f),
                topLeft = labelTopLeft,
                size = labelSize,
                cornerRadius = labelCornerRadius
            )
            drawText(textLayoutResult = label, topLeft = labelTopLeft + labelPadding)
        }
    }
}
