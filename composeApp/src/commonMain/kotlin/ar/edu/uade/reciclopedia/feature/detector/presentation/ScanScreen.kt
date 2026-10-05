package ar.edu.uade.reciclopedia.feature.detector.presentation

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    settingsRepository: DetectorSettingsRepository,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var captureTrigger by remember { mutableStateOf<(() -> Unit)?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reciclopedia UADE", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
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
            CameraViewfinder(
                modifier = Modifier.fillMaxSize(),
                onCaptureActionReady = { action ->
                    captureTrigger = action
                },
                onImageCaptured = { buffer ->
                    viewModel.processFrame(buffer)
                }
            )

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
                            color = Color.White.copy(alpha = 0.8f),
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
