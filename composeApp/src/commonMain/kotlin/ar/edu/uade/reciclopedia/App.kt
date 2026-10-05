package ar.edu.uade.reciclopedia

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import ar.edu.uade.reciclopedia.feature.detector.presentation.DetectorSettingsScreen
import ar.edu.uade.reciclopedia.feature.detector.presentation.ScanScreen
import ar.edu.uade.reciclopedia.feature.detector.presentation.ScanViewModel

enum class CurrentScreen {
    SCAN,
    SETTINGS
}

@Composable
fun App(
    viewModel: ScanViewModel,
    settingsRepository: DetectorSettingsRepository
) {
    var currentScreen by remember { mutableStateOf(CurrentScreen.SCAN) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF4CAF50),
            secondary = Color(0xFF81C784),
            surface = Color(0xFF1E1E1E),
            background = Color(0xFF121212)
        )
    ) {
        when (currentScreen) {
            CurrentScreen.SCAN -> {
                ScanScreen(
                    viewModel = viewModel,
                    settingsRepository = settingsRepository,
                    onNavigateToSettings = { currentScreen = CurrentScreen.SETTINGS }
                )
            }
            CurrentScreen.SETTINGS -> {
                DetectorSettingsScreen(
                    repository = settingsRepository,
                    onBackClick = { currentScreen = CurrentScreen.SCAN }
                )
            }
        }
    }
}
