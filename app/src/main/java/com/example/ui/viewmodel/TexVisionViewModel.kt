package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.TexVisionApp
import com.example.data.local.ScanRecord
import com.example.data.local.ScanSourceType
import com.example.data.local.ScanStatus
import com.example.data.repository.ScanHistoryRepository
import com.example.domain.model.FabricAnalysisResult
import com.example.domain.model.ModelIntegrationState
import com.example.ml.DeviceHardwareProfile
import com.example.ml.FabricDefectAnalyzer
import com.example.ml.LowRamImageProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class InspectionUiState(
    val selectedImageUri: Uri? = null,
    val selectedSource: ScanSourceType? = null,
    val imageDimensions: Pair<Int, Int>? = null,
    val isAnalyzing: Boolean = false,
    val analysisResult: FabricAnalysisResult? = null,
    val selectedDefectId: String? = null,
    val confidenceThreshold: Float = FabricDefectAnalyzer.DEFAULT_CONFIDENCE_THRESHOLD,
    val showGridOverlay: Boolean = true,
    val isCameraOpen: Boolean = false,
    val userMessage: String? = null
)

class TexVisionViewModel(
    application: Application,
    private val analyzer: FabricDefectAnalyzer,
    private val imageProcessor: LowRamImageProcessor,
    private val historyRepository: ScanHistoryRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(InspectionUiState())
    val uiState: StateFlow<InspectionUiState> = _uiState.asStateFlow()

    val modelState: StateFlow<ModelIntegrationState> = analyzer.modelState
    val deviceProfile: StateFlow<DeviceHardwareProfile> = analyzer.deviceProfile

    val scanHistory: StateFlow<List<ScanRecord>> = historyRepository.scanHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            analyzer.initialize()
        }
    }

    fun onImageSelected(uri: Uri, source: ScanSourceType) {
        viewModelScope.launch {
            val dims = imageProcessor.readImageDimensions(uri)
            _uiState.update {
                it.copy(
                    selectedImageUri = uri,
                    selectedSource = source,
                    imageDimensions = dims,
                    analysisResult = null,
                    selectedDefectId = null,
                    isCameraOpen = false
                )
            }
        }
    }

    fun clearSelectedImage() {
        _uiState.update {
            it.copy(
                selectedImageUri = null,
                selectedSource = null,
                imageDimensions = null,
                analysisResult = null,
                selectedDefectId = null
            )
        }
    }

    fun openCamera() {
        _uiState.update { it.copy(isCameraOpen = true) }
    }

    fun closeCamera() {
        _uiState.update { it.copy(isCameraOpen = false) }
    }

    fun toggleGridOverlay() {
        _uiState.update { it.copy(showGridOverlay = !it.showGridOverlay) }
    }

    fun selectDefect(defectId: String?) {
        _uiState.update { state ->
            state.copy(selectedDefectId = if (state.selectedDefectId == defectId) null else defectId)
        }
    }

    fun updateConfidenceThreshold(threshold: Float) {
        _uiState.update { it.copy(confidenceThreshold = threshold.coerceIn(0.15f, 0.95f)) }
    }

    fun analyzeSelectedFabric() {
        val currentUri = _uiState.value.selectedImageUri ?: return
        val currentSource = _uiState.value.selectedSource ?: ScanSourceType.GALLERY
        val threshold = _uiState.value.confidenceThreshold
        if (_uiState.value.isAnalyzing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, selectedDefectId = null) }

            val result = analyzer.analyze(
                imageUri = currentUri,
                confidenceThreshold = threshold
            )

            val scanId = UUID.randomUUID().toString()
            val profile = deviceProfile.value
            val thumbnailPath = imageProcessor.saveHistoryThumbnail(
                uri = currentUri,
                scanId = scanId,
                maxDimensionPx = profile.maxThumbnailDimensionPx
            )
            val dims = _uiState.value.imageDimensions ?: imageProcessor.readImageDimensions(currentUri)

            val record = when (result) {
                is FabricAnalysisResult.Completed -> {
                    val primary = result.defects.maxByOrNull { it.confidence }
                    ScanRecord(
                        id = scanId,
                        timestampMillis = System.currentTimeMillis(),
                        imageUriString = currentUri.toString(),
                        thumbnailPath = thumbnailPath,
                        sourceType = currentSource,
                        status = if (result.defects.isEmpty()) ScanStatus.PASS_NO_DEFECTS else ScanStatus.DEFECTS_FOUND,
                        primaryCategory = primary?.category,
                        topConfidence = primary?.confidence,
                        defects = result.defects,
                        telemetry = result.telemetry,
                        modelName = result.modelInfo.modelName,
                        imageWidth = dims?.first ?: 0,
                        imageHeight = dims?.second ?: 0,
                        notes = if (result.defects.isEmpty()) "No defects above ${(threshold * 100).toInt()}% threshold" else "${result.defects.size} defect region(s) flagged"
                    )
                }
                is FabricAnalysisResult.ModelNotIntegrated -> {
                    ScanRecord(
                        id = scanId,
                        timestampMillis = System.currentTimeMillis(),
                        imageUriString = currentUri.toString(),
                        thumbnailPath = thumbnailPath,
                        sourceType = currentSource,
                        status = ScanStatus.MODEL_NOT_INTEGRATED,
                        primaryCategory = null,
                        topConfidence = null,
                        defects = emptyList(),
                        telemetry = result.telemetry,
                        modelName = null,
                        imageWidth = dims?.first ?: 0,
                        imageHeight = dims?.second ?: 0,
                        notes = "Preprocessed only — trained TFLite model not integrated"
                    )
                }
                is FabricAnalysisResult.Failure -> {
                    ScanRecord(
                        id = scanId,
                        timestampMillis = System.currentTimeMillis(),
                        imageUriString = currentUri.toString(),
                        thumbnailPath = thumbnailPath,
                        sourceType = currentSource,
                        status = ScanStatus.FAILED,
                        primaryCategory = null,
                        topConfidence = null,
                        defects = emptyList(),
                        telemetry = result.telemetry,
                        modelName = null,
                        imageWidth = dims?.first ?: 0,
                        imageHeight = dims?.second ?: 0,
                        notes = result.errorMessage
                    )
                }
            }

            historyRepository.saveScan(record)

            _uiState.update {
                it.copy(
                    isAnalyzing = false,
                    analysisResult = result,
                    selectedDefectId = (result as? FabricAnalysisResult.Completed)?.defects?.firstOrNull()?.id
                )
            }
        }
    }

    fun importCustomModel(uri: Uri) {
        viewModelScope.launch {
            val outcome = analyzer.importCustomModel(uri)
            val msg = outcome.fold(
                onSuccess = { info ->
                    "Loaded ${info.modelName} (${info.inputWidth}x${info.inputHeight} ${info.inputDataType})"
                },
                onFailure = { err ->
                    "Model import failed: ${err.message ?: "Invalid TFLite file"}"
                }
            )
            _uiState.update { it.copy(userMessage = msg) }
        }
    }

    fun clearImportedModel() {
        viewModelScope.launch {
            analyzer.clearImportedModel()
            _uiState.update { it.copy(userMessage = "Imported custom model removed") }
        }
    }

    fun deleteHistoryRecord(record: ScanRecord) {
        viewModelScope.launch {
            historyRepository.deleteScan(record)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory(scanHistory.value)
            _uiState.update { it.copy(userMessage = "Scan history cleared") }
        }
    }

    suspend fun loadScanById(scanId: String): ScanRecord? {
        return historyRepository.getScan(scanId)
    }

    fun refreshHardwareProfile() {
        analyzer.refreshDeviceProfile()
    }

    fun consumeMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        analyzer.close()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as TexVisionApp
                TexVisionViewModel(
                    application = app,
                    analyzer = app.analyzer,
                    imageProcessor = app.imageProcessor,
                    historyRepository = app.historyRepository
                )
            }
        }
    }
}
