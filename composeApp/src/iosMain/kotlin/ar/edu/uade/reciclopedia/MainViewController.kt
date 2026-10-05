package ar.edu.uade.reciclopedia

import androidx.compose.ui.window.ComposeUIViewController
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import ar.edu.uade.reciclopedia.feature.detector.HybridWasteOrchestrator
import ar.edu.uade.reciclopedia.feature.detector.presentation.ScanViewModel
import ar.edu.uade.reciclopedia.ml.IosWasteDetector
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val detector = IosWasteDetector()
    val settingsRepository = DetectorSettingsRepository()
    val orchestrator = HybridWasteOrchestrator(detector, settingsRepository)
    val viewModel = ScanViewModel(orchestrator)

    return ComposeUIViewController {
        App(
            viewModel = viewModel,
            settingsRepository = settingsRepository
        )
    }
}
