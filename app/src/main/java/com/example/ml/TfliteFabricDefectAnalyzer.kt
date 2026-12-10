package com.example.ml

import android.content.Context
import android.net.Uri
import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.domain.model.FabricAnalysisResult
import com.example.domain.model.InferenceTelemetry
import com.example.domain.model.LoadedModelInfo
import com.example.domain.model.ModelIntegrationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Offline TensorFlow Lite inference engine optimized for limited-RAM devices.
 *
 * Integration contract:
 * - Zero-copy memory-mapped model loading from assets (`models/texvision_defect_detector.tflite`)
 *   or user-imported `.tflite` in app-private storage (`filesDir/models/custom_fabric_defect.tflite`).
 * - Strictly honest execution: never generates fake or simulated detections when no trained
 *   `.tflite` model is present.
 */
class TfliteFabricDefectAnalyzer(
    private val context: Context,
    private val imageProcessor: LowRamImageProcessor
) : FabricDefectAnalyzer {

    private val inferenceMutex = Mutex()
    private var interpreter: Interpreter? = null
    private var currentModelInfo: LoadedModelInfo? = null

    private val _deviceProfile = MutableStateFlow(DeviceHardwareProfile.inspect(context))
    override val deviceProfile: StateFlow<DeviceHardwareProfile> = _deviceProfile.asStateFlow()

    private val _modelState = MutableStateFlow<ModelIntegrationState>(ModelIntegrationState.Checking)
    override val modelState: StateFlow<ModelIntegrationState> = _modelState.asStateFlow()

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    private val importedModelFile: File
        get() = File(modelsDir, FabricDefectAnalyzer.CUSTOM_MODEL_FILE_NAME)

    override fun refreshDeviceProfile() {
        _deviceProfile.value = DeviceHardwareProfile.inspect(context)
    }

    override suspend fun initialize() {
        inferenceMutex.withLock {
            withContext(Dispatchers.IO) {
                refreshDeviceProfile()
                loadAvailableModelLocked()
            }
        }
    }

    override suspend fun importCustomModel(uri: Uri): Result<LoadedModelInfo> =
        inferenceMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    val tempFile = File(modelsDir, "pending_import.tflite")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                        }
                    } ?: error("Cannot open selected model file.")

                    if (tempFile.length() < 64L) {
                        tempFile.delete()
                        error("Selected file is too small to be a valid TensorFlow Lite flatbuffer.")
                    }

                    // Validate by building a temporary interpreter before replacing active model
                    val mapped = mapFileReadOnly(tempFile)
                    val options = buildInterpreterOptions(_deviceProfile.value)
                    val validationInterpreter = Interpreter(mapped, options)
                    validationInterpreter.close()

                    if (importedModelFile.exists()) {
                        importedModelFile.delete()
                    }
                    check(tempFile.renameTo(importedModelFile)) {
                        "Failed to store imported TFLite model."
                    }

                    loadAvailableModelLocked()
                    currentModelInfo
                        ?: error("Model imported but could not be initialized.")
                }
            }
        }

    override suspend fun clearImportedModel() {
        inferenceMutex.withLock {
            withContext(Dispatchers.IO) {
                if (importedModelFile.exists()) {
                    importedModelFile.delete()
                }
                loadAvailableModelLocked()
            }
        }
    }

    override suspend fun analyze(
        imageUri: Uri,
        confidenceThreshold: Float
    ): FabricAnalysisResult = inferenceMutex.withLock {
        val profile = DeviceHardwareProfile.inspect(context).also { _deviceProfile.value = it }
        val activeModel = currentModelInfo
        val activeInterpreter = interpreter

        // Always run real low-RAM tensor preprocessing so memory footprint & timing are authentic
        val targetWidth = activeModel?.inputWidth ?: FabricDefectAnalyzer.DEFAULT_INPUT_SIZE
        val targetHeight = activeModel?.inputHeight ?: FabricDefectAnalyzer.DEFAULT_INPUT_SIZE
        val isQuantized = activeModel?.isQuantized ?: false

        val prepared = try {
            imageProcessor.prepareTensorInput(
                uri = imageUri,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                isQuantizedUint8 = isQuantized
            )
        } catch (t: Throwable) {
            return@withLock FabricAnalysisResult.Failure(
                errorMessage = t.message ?: "Failed to decode fabric image for analysis."
            )
        }

        val baseTelemetry = InferenceTelemetry(
            preprocessTimeMs = prepared.preprocessTimeMs,
            inferenceTimeMs = 0L,
            inputTensorWidth = prepared.inputWidth,
            inputTensorHeight = prepared.inputHeight,
            bufferSizeBytes = prepared.bufferSizeBytes,
            deviceTier = profile.tierLabel,
            threadCount = profile.recommendedThreads,
            usedRgb565Preprocessing = prepared.usedRgb565
        )

        if (activeInterpreter == null || activeModel == null) {
            return@withLock FabricAnalysisResult.ModelNotIntegrated(
                telemetry = baseTelemetry,
                expectedAssetPath = FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH,
                diagnosticReason = when (val state = _modelState.value) {
                    is ModelIntegrationState.NotIntegrated -> state.diagnosticReason
                    is ModelIntegrationState.Error -> state.message
                    else -> "No .tflite model loaded."
                }
            )
        }

        return@withLock withContext(Dispatchers.Default) {
            try {
                val inferStartNanos = System.nanoTime()
                val detections = runInferenceLocked(
                    interpreter = activeInterpreter,
                    modelInfo = activeModel,
                    inputBuffer = prepared.byteBuffer,
                    confidenceThreshold = confidenceThreshold
                )
                val inferMs = ((System.nanoTime() - inferStartNanos) / 1_000_000L).coerceAtLeast(1L)

                FabricAnalysisResult.Completed(
                    defects = detections,
                    telemetry = baseTelemetry.copy(inferenceTimeMs = inferMs),
                    modelInfo = activeModel
                )
            } catch (t: Throwable) {
                FabricAnalysisResult.Failure(
                    errorMessage = "TFLite inference failed: ${t.message ?: t::class.simpleName}",
                    telemetry = baseTelemetry
                )
            }
        }
    }

    private fun loadAvailableModelLocked() {
        closeInterpreterLocked()
        val profile = _deviceProfile.value
        val labels = loadLabels()

        // 1. Check user-imported model in app-private storage
        if (importedModelFile.exists() && importedModelFile.length() > 0L) {
            try {
                val buffer = mapFileReadOnly(importedModelFile)
                val interp = Interpreter(buffer, buildInterpreterOptions(profile))
                val info = extractModelInfo(
                    interpreter = interp,
                    sourceLabel = "Imported Storage",
                    modelName = importedModelFile.name,
                    fileSizeBytes = importedModelFile.length(),
                    threadCount = profile.recommendedThreads,
                    labels = labels
                )
                interpreter = interp
                currentModelInfo = info
                _modelState.value = ModelIntegrationState.Ready(info)
                return
            } catch (t: Throwable) {
                _modelState.value = ModelIntegrationState.Error(
                    "Imported model failed to load: ${t.message ?: "Invalid TFLite flatbuffer"}"
                )
                return
            }
        }

        // 2. Check bundled asset model
        val assetExists = runCatching {
            context.assets.openFd(FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH).use { true }
        }.getOrElse {
            runCatching {
                context.assets.open(FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH).use { true }
            }.getOrDefault(false)
        }

        if (!assetExists) {
            _modelState.value = ModelIntegrationState.NotIntegrated(
                expectedAssetPath = "app/src/main/assets/${FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH}",
                expectedLabelsPath = "app/src/main/assets/${FabricDefectAnalyzer.DEFAULT_ASSET_LABELS_PATH}",
                customImportDir = importedModelFile.absolutePath,
                diagnosticReason = "Bundled model file '${FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH}' was not found in APK assets and no custom .tflite model has been imported."
            )
            return
        }

        try {
            val afd = context.assets.openFd(FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH)
            val mapped = FileInputStream(afd.fileDescriptor).channel.map(
                FileChannel.MapMode.READ_ONLY,
                afd.startOffset,
                afd.declaredLength
            )
            val interp = Interpreter(mapped, buildInterpreterOptions(profile))
            val info = extractModelInfo(
                interpreter = interp,
                sourceLabel = "Bundled Asset",
                modelName = FabricDefectAnalyzer.DEFAULT_ASSET_MODEL_PATH.substringAfterLast('/'),
                fileSizeBytes = afd.declaredLength,
                threadCount = profile.recommendedThreads,
                labels = labels
            )
            afd.close()
            interpreter = interp
            currentModelInfo = info
            _modelState.value = ModelIntegrationState.Ready(info)
        } catch (t: Throwable) {
            _modelState.value = ModelIntegrationState.Error(
                "Bundled model error: ${t.message ?: "Unable to initialize TFLite interpreter"}"
            )
        }
    }

    private fun buildInterpreterOptions(profile: DeviceHardwareProfile): Interpreter.Options {
        return Interpreter.Options().apply {
            setNumThreads(profile.recommendedThreads)
            // Keep XNNPACK enabled for fast CPU float/quantized ops, disable NNAPI on low-RAM
            // devices where vendor driver compilation spikes RAM overhead.
            setUseXNNPACK(true)
            setUseNNAPI(!profile.isLowRamTier)
        }
    }

    private fun extractModelInfo(
        interpreter: Interpreter,
        sourceLabel: String,
        modelName: String,
        fileSizeBytes: Long,
        threadCount: Int,
        labels: List<String>
    ): LoadedModelInfo {
        val inputTensor = interpreter.getInputTensor(0)
        val inputShape = inputTensor.shape() // Expected [1, H, W, C]
        val height = inputShape.getOrElse(1) { FabricDefectAnalyzer.DEFAULT_INPUT_SIZE }
        val width = inputShape.getOrElse(2) { FabricDefectAnalyzer.DEFAULT_INPUT_SIZE }
        val channels = inputShape.getOrElse(3) { 3 }
        val dataType = inputTensor.dataType()

        val outputSummaries = (0 until interpreter.outputTensorCount).joinToString(", ") { idx ->
            val t = interpreter.getOutputTensor(idx)
            "out$idx:${t.shape().joinToString("x", "[", "]")}"
        }

        return LoadedModelInfo(
            sourceLabel = sourceLabel,
            modelName = modelName,
            inputWidth = width,
            inputHeight = height,
            inputChannels = channels,
            inputDataType = dataType.name,
            outputTensorSummary = outputSummaries,
            isQuantized = dataType == DataType.UINT8 || dataType == DataType.INT8,
            threadCount = threadCount,
            fileSizeBytes = fileSizeBytes,
            labels = labels
        )
    }

    private fun runInferenceLocked(
        interpreter: Interpreter,
        modelInfo: LoadedModelInfo,
        inputBuffer: java.nio.ByteBuffer,
        confidenceThreshold: Float
    ): List<DetectedDefect> {
        val outputCount = interpreter.outputTensorCount
        return when {
            outputCount >= 4 -> runSsdInference(interpreter, modelInfo, inputBuffer, confidenceThreshold)
            outputCount == 1 -> runSingleOutputInference(interpreter, modelInfo, inputBuffer, confidenceThreshold)
            else -> error("Unsupported TFLite output tensor count ($outputCount). Expected 1 (YOLO/Classification) or 4 (SSD Detection).")
        }
    }

    private fun runSsdInference(
        interpreter: Interpreter,
        modelInfo: LoadedModelInfo,
        inputBuffer: java.nio.ByteBuffer,
        confidenceThreshold: Float
    ): List<DetectedDefect> {
        // Identify SSD output tensors by shape: [1,N,4], [1,N], [1,N], [1]
        val maxDetections = interpreter.getOutputTensor(0).shape().getOrElse(1) { 10 }
        val boxes = Array(1) { Array(maxDetections) { FloatArray(4) } }
        val classes = Array(1) { FloatArray(maxDetections) }
        val scores = Array(1) { FloatArray(maxDetections) }
        val numDetections = FloatArray(1)

        val outputs = mapOf(
            0 to boxes,
            1 to classes,
            2 to scores,
            3 to numDetections
        )
        interpreter.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputs)

        return TfliteOutputParser.parseSsdDetections(
            boxes = boxes[0],
            classes = classes[0],
            scores = scores[0],
            detectionCount = numDetections[0].toInt(),
            labels = modelInfo.labels,
            confidenceThreshold = confidenceThreshold
        )
    }

    private fun runSingleOutputInference(
        interpreter: Interpreter,
        modelInfo: LoadedModelInfo,
        inputBuffer: java.nio.ByteBuffer,
        confidenceThreshold: Float
    ): List<DetectedDefect> {
        val outTensor = interpreter.getOutputTensor(0)
        val shape = outTensor.shape()

        return when (shape.size) {
            2 -> {
                // Classification [1, numClasses]
                val numClasses = shape[1]
                val rawScores = if (outTensor.dataType() == DataType.UINT8) {
                    val outBytes = Array(1) { ByteArray(numClasses) }
                    interpreter.run(inputBuffer, outBytes)
                    FloatArray(numClasses) { (outBytes[0][it].toInt() and 0xFF) / 255f }
                } else {
                    val outFloats = Array(1) { FloatArray(numClasses) }
                    interpreter.run(inputBuffer, outFloats)
                    outFloats[0]
                }
                TfliteOutputParser.parseClassificationScores(
                    rawScores = rawScores,
                    labels = modelInfo.labels,
                    confidenceThreshold = confidenceThreshold
                )
            }
            3 -> {
                // YOLO detection [1, dim1, dim2]
                val dim1 = shape[1]
                val dim2 = shape[2]
                val outArray = Array(1) { Array(dim1) { FloatArray(dim2) } }
                interpreter.run(inputBuffer, outArray)
                val rows = if (dim1 < dim2 && dim1 <= 32) {
                    // Transpose [1, 5+C, N] -> [N, 5+C]
                    Array(dim2) { col -> FloatArray(dim1) { row -> outArray[0][row][col] } }
                } else {
                    outArray[0]
                }
                TfliteOutputParser.parseYoloDetections(
                    rows = rows,
                    labels = modelInfo.labels,
                    confidenceThreshold = confidenceThreshold,
                    inputWidth = modelInfo.inputWidth,
                    inputHeight = modelInfo.inputHeight
                )
            }
            else -> error("Unsupported single output tensor shape: ${shape.joinToString("x", "[", "]")}")
        }
    }

    private fun loadLabels(): List<String> {
        val assetLabels = runCatching {
            context.assets.open(FabricDefectAnalyzer.DEFAULT_ASSET_LABELS_PATH)
                .bufferedReader()
                .readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
        }.getOrNull()
        if (!assetLabels.isNullOrEmpty()) return assetLabels

        return DefectCategory.entries.map { it.name.lowercase() }
    }

    private fun mapFileReadOnly(file: File): MappedByteBuffer {
        FileInputStream(file).use { fis ->
            val channel = fis.channel
            return channel.map(FileChannel.MapMode.READ_ONLY, 0L, channel.size())
        }
    }

    private fun closeInterpreterLocked() {
        interpreter?.close()
        interpreter = null
        currentModelInfo = null
    }

    override fun close() {
        closeInterpreterLocked()
        imageProcessor.releaseBuffers()
    }
}
