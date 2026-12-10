package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DefectCategory(
    val displayName: String,
    val severityLabel: String,
    val shortCode: String,
    val labelAliases: List<String>
) {
    STAIN(
        displayName = "Stain",
        severityLabel = "Moderate",
        shortCode = "STN",
        labelAliases = listOf("stain", "stains", "oil_stain", "grease", "spot", "dye_stain")
    ),
    DIRT(
        displayName = "Dirt",
        severityLabel = "Minor",
        shortCode = "DRT",
        labelAliases = listOf("dirt", "soil", "dust", "contamination", "foreign_matter")
    ),
    HOLE(
        displayName = "Hole",
        severityLabel = "Critical",
        shortCode = "HOL",
        labelAliases = listOf("hole", "holes", "puncture", "perforation")
    ),
    TEAR(
        displayName = "Tear",
        severityLabel = "Critical",
        shortCode = "TER",
        labelAliases = listOf("tear", "tears", "rip", "slit", "cut")
    ),
    WEAVING_DEFECT(
        displayName = "Weaving Defect",
        severityLabel = "Major",
        shortCode = "WVG",
        labelAliases = listOf(
            "weaving_defect",
            "weaving_defects",
            "weaving",
            "weave_defect",
            "broken_pick",
            "broken_end",
            "slub",
            "weft_bar",
            "warp_float",
            "missing_pick"
        )
    );

    companion object {
        fun fromLabel(rawLabel: String): DefectCategory? {
            val normalized = rawLabel.trim().lowercase().replace(' ', '_').replace('-', '_')
            return entries.firstOrNull { category ->
                category.name.lowercase() == normalized ||
                    category.labelAliases.any { it == normalized }
            }
        }

        fun fromIndex(index: Int): DefectCategory? = entries.getOrNull(index)
    }
}

@Serializable
data class NormalizedBoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceIn(0f, 1f)
    val height: Float get() = (bottom - top).coerceIn(0f, 1f)

    fun clamped(): NormalizedBoundingBox {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(l, 1f)
        val b = bottom.coerceIn(t, 1f)
        return NormalizedBoundingBox(l, t, r, b)
    }
}

@Serializable
data class DetectedDefect(
    val id: String,
    val category: DefectCategory,
    val confidence: Float,
    val boundingBox: NormalizedBoundingBox?,
    val rawLabel: String = category.displayName
)

@Serializable
data class InferenceTelemetry(
    val preprocessTimeMs: Long,
    val inferenceTimeMs: Long,
    val inputTensorWidth: Int,
    val inputTensorHeight: Int,
    val bufferSizeBytes: Long,
    val deviceTier: String,
    val threadCount: Int,
    val usedRgb565Preprocessing: Boolean
)

data class LoadedModelInfo(
    val sourceLabel: String,
    val modelName: String,
    val inputWidth: Int,
    val inputHeight: Int,
    val inputChannels: Int,
    val inputDataType: String,
    val outputTensorSummary: String,
    val isQuantized: Boolean,
    val threadCount: Int,
    val fileSizeBytes: Long,
    val labels: List<String>
)

sealed interface ModelIntegrationState {
    data object Checking : ModelIntegrationState
    data class NotIntegrated(
        val expectedAssetPath: String,
        val expectedLabelsPath: String,
        val customImportDir: String,
        val diagnosticReason: String
    ) : ModelIntegrationState

    data class Ready(val modelInfo: LoadedModelInfo) : ModelIntegrationState
    data class Error(val message: String) : ModelIntegrationState
}

sealed interface FabricAnalysisResult {
    data class Completed(
        val defects: List<DetectedDefect>,
        val telemetry: InferenceTelemetry,
        val modelInfo: LoadedModelInfo
    ) : FabricAnalysisResult

    data class ModelNotIntegrated(
        val telemetry: InferenceTelemetry,
        val expectedAssetPath: String,
        val diagnosticReason: String
    ) : FabricAnalysisResult

    data class Failure(
        val errorMessage: String,
        val telemetry: InferenceTelemetry? = null
    ) : FabricAnalysisResult
}
