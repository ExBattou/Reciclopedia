package ar.edu.uade.reciclopedia.core.settings

import ar.edu.uade.reciclopedia.core.model.DetectorConfig
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DetectorSettingsRepository(
    private val settings: Settings = Settings()
) {
    private val _configFlow = MutableStateFlow(loadConfig())
    val configFlow: StateFlow<DetectorConfig> = _configFlow.asStateFlow()

    private fun loadConfig(): DetectorConfig {
        return DetectorConfig(
            minConfidenceThreshold = settings.getFloat(KEY_MIN_CONF, 0.40f),
            cloudFallbackThreshold = settings.getFloat(KEY_CLOUD_FALLBACK, 0.70f),
            spatialIoAThreshold = settings.getFloat(KEY_SPATIAL_IOA, 0.55f),
            showDebugBoundingBoxes = settings.getBoolean(KEY_DEBUG_BOXES, true)
        )
    }

    fun updateMinConfidence(value: Float) {
        val clamped = value.coerceIn(0.10f, 0.90f)
        settings.putFloat(KEY_MIN_CONF, clamped)
        _configFlow.value = _configFlow.value.copy(minConfidenceThreshold = clamped)
    }

    fun updateCloudFallback(value: Float) {
        val clamped = value.coerceIn(0.40f, 0.95f)
        settings.putFloat(KEY_CLOUD_FALLBACK, clamped)
        _configFlow.value = _configFlow.value.copy(cloudFallbackThreshold = clamped)
    }

    fun updateSpatialIoA(value: Float) {
        val clamped = value.coerceIn(0.20f, 0.95f)
        settings.putFloat(KEY_SPATIAL_IOA, clamped)
        _configFlow.value = _configFlow.value.copy(spatialIoAThreshold = clamped)
    }

    fun toggleDebugBoxes(enabled: Boolean) {
        settings.putBoolean(KEY_DEBUG_BOXES, enabled)
        _configFlow.value = _configFlow.value.copy(showDebugBoundingBoxes = enabled)
    }

    fun resetToDefaults() {
        val default = DetectorConfig()
        settings.putFloat(KEY_MIN_CONF, default.minConfidenceThreshold)
        settings.putFloat(KEY_CLOUD_FALLBACK, default.cloudFallbackThreshold)
        settings.putFloat(KEY_SPATIAL_IOA, default.spatialIoAThreshold)
        settings.putBoolean(KEY_DEBUG_BOXES, default.showDebugBoundingBoxes)
        _configFlow.value = default
    }

    companion object {
        private const val KEY_MIN_CONF = "detector_min_confidence"
        private const val KEY_CLOUD_FALLBACK = "detector_cloud_fallback"
        private const val KEY_SPATIAL_IOA = "detector_spatial_ioa"
        private const val KEY_DEBUG_BOXES = "detector_show_debug_boxes"
    }
}
