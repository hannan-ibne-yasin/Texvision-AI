package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.domain.model.InferenceTelemetry

@Entity(tableName = "scan_records")
data class ScanRecordEntity(
    @PrimaryKey val id: String,
    val timestampMillis: Long,
    val imageUriString: String,
    val thumbnailPath: String?,
    val sourceType: String, // "CAMERA" or "GALLERY"
    val status: String, // "ANALYZED", "NO_DEFECTS", "MODEL_NOT_INTEGRATED", "FAILED"
    val primaryCategory: String?, // DefectCategory.name or null
    val topConfidence: Float?,
    val defectCount: Int,
    val defectsJson: String,
    val telemetryJson: String?,
    val modelName: String?,
    val imageWidth: Int,
    val imageHeight: Int,
    val notes: String = ""
)

data class ScanRecord(
    val id: String,
    val timestampMillis: Long,
    val imageUriString: String,
    val thumbnailPath: String?,
    val sourceType: ScanSourceType,
    val status: ScanStatus,
    val primaryCategory: DefectCategory?,
    val topConfidence: Float?,
    val defects: List<DetectedDefect>,
    val telemetry: InferenceTelemetry?,
    val modelName: String?,
    val imageWidth: Int,
    val imageHeight: Int,
    val notes: String
)

enum class ScanSourceType(val label: String) {
    CAMERA("Camera"),
    GALLERY("Gallery")
}

enum class ScanStatus(val label: String) {
    DEFECTS_FOUND("Defects Detected"),
    PASS_NO_DEFECTS("Pass • No Defects"),
    MODEL_NOT_INTEGRATED("Model Not Integrated"),
    FAILED("Analysis Error")
}
