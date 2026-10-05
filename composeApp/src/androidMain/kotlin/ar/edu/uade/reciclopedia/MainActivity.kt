package ar.edu.uade.reciclopedia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import ar.edu.uade.reciclopedia.core.settings.DetectorSettingsRepository
import ar.edu.uade.reciclopedia.feature.detector.HybridWasteOrchestrator
import ar.edu.uade.reciclopedia.feature.detector.presentation.ScanViewModel
import ar.edu.uade.reciclopedia.ml.AndroidWasteDetector
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var detector: AndroidWasteDetector
    private lateinit var settingsRepository: DetectorSettingsRepository
    private lateinit var viewModel: ScanViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settingsRepository = DetectorSettingsRepository()
        detector = AndroidWasteDetector(applicationContext)

        lifecycleScope.launch {
            detector.initialize()
        }

        val orchestrator = HybridWasteOrchestrator(detector, settingsRepository)
        viewModel = ScanViewModel(orchestrator)

        setContent {
            App(
                viewModel = viewModel,
                settingsRepository = settingsRepository
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        detector.close()
    }
}
