package ar.edu.uade.reciclopedia.feature.detector.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectorSettingsScreen(
    repository: DetectorSettingsRepository,
    onBackClick: () -> Unit
) {
    val config by repository.configFlow.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calibración del Detector (IA)") },
                navigationIcon = {
                    TextButton(onClick = onBackClick) {
                        Text("Volver")
                    }
                },
                actions = {
                    TextButton(onClick = { repository.resetToDefaults() }) {
                        Text("Reset")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Slider 1: Corte Mínimo de Detección Local
            ThresholdSliderItem(
                title = "Corte Mínimo de Detección Local",
                description = "Detecciones por debajo de este porcentaje se ignoran como ruido ambiental.",
                value = config.minConfidenceThreshold,
                range = 0.15f..0.85f,
                onValueChange = { repository.updateMinConfidence(it) }
            )

            // Slider 2: Umbral de Certeza Local vs Nube
            ThresholdSliderItem(
                title = "Umbral de Certeza Local vs. Nube",
                description = "Si la confianza local no supera este nivel, se deriva a la IA Cloud (Gemini).",
                value = config.cloudFallbackThreshold,
                range = 0.40f..0.95f,
                onValueChange = { repository.updateCloudFallback(it) }
            )

            // Slider 3: Sensibilidad Tapa en Botella (IoA)
            ThresholdSliderItem(
                title = "Sensibilidad Tapa en Botella (IoA)",
                description = "Solapamiento necesario para deducir que la tapa está colocada en la botella.",
                value = config.spatialIoAThreshold,
                range = 0.20f..0.90f,
                onValueChange = { repository.updateSpatialIoA(it) }
            )

            HorizontalDivider()

            // Switch: Modo Debug Visual
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Visualizar Bounding Boxes (Debug)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Muestra las cajas rectangulares y las etiquetas técnicas sobre la cámara.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.showDebugBoundingBoxes,
                    onCheckedChange = { repository.toggleDebugBoxes(it) }
                )
            }
        }
    }
}

@Composable
private fun ThresholdSliderItem(
    title: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = 20,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
