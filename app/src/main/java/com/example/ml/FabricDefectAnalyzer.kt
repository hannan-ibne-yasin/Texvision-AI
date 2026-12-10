package com.example.ml

import android.net.Uri
import com.example.domain.model.FabricAnalysisResult
import com.example.domain.model.LoadedModelInfo
import com.example.domain.model.ModelIntegrationState
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for offline fabric defect inference engines.
 * Implement this interface to plug in a custom TensorFlow Lite, LiteRT, or ONNX runtime backend.
 */
interface FabricDefectAnalyzer {
    val modelState: StateFlow<ModelIntegrationState>
    val deviceProfile: StateFlow<DeviceHardwareProfile>

    suspend fun initialize()

    suspend fun importCustomModel(uri: Uri): Result<LoadedModelInfo>

    suspend fun clearImportedModel()

    suspend fun analyze(
        imageUri: Uri,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
    ): FabricAnalysisResult

    fun refreshDeviceProfile()

    fun close()

    companion object {
        const val DEFAULT_ASSET_MODEL_PATH = "models/texvision_defect_detector.tflite"
        const val DEFAULT_ASSET_LABELS_PATH = "models/labels.txt"
        const val CUSTOM_MODEL_FILE_NAME = "custom_fabric_defect.tflite"
        const val DEFAULT_INPUT_SIZE = 320
        const val DEFAULT_CONFIDENCE_THRESHOLD = 0.35f
    }
}
