package com.example.data.repository

import com.example.data.local.ScanRecord
import com.example.data.local.ScanRecordDao
import com.example.data.local.ScanRecordEntity
import com.example.data.local.ScanSourceType
import com.example.data.local.ScanStatus
import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.domain.model.InferenceTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ScanHistoryRepository(
    private val dao: ScanRecordDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    val scanHistory: Flow<List<ScanRecord>> = dao.observeAllScans().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun getScan(id: String): ScanRecord? = dao.getScanById(id)?.toDomain()

    suspend fun saveScan(record: ScanRecord) {
        dao.insertScan(record.toEntity())
    }

    suspend fun deleteScan(record: ScanRecord) {
        dao.deleteScanById(record.id)
        withContext(Dispatchers.IO) {
            record.thumbnailPath?.let { path ->
                runCatching { File(path).delete() }
            }
        }
    }

    suspend fun clearHistory(records: List<ScanRecord>) {
        dao.clearAllScans()
        withContext(Dispatchers.IO) {
            records.forEach { record ->
                record.thumbnailPath?.let { path ->
                    runCatching { File(path).delete() }
                }
            }
        }
    }

    private fun ScanRecordEntity.toDomain(): ScanRecord {
        val parsedDefects = runCatching {
            json.decodeFromString<List<DetectedDefect>>(defectsJson)
        }.getOrDefault(emptyList())

        val parsedTelemetry = telemetryJson?.let { raw ->
            runCatching { json.decodeFromString<InferenceTelemetry>(raw) }.getOrNull()
        }

        val parsedCategory = primaryCategory?.let { name ->
            DefectCategory.entries.firstOrNull { it.name == name }
        }

        val parsedSource = runCatching { ScanSourceType.valueOf(sourceType) }
            .getOrDefault(ScanSourceType.GALLERY)

        val parsedStatus = runCatching { ScanStatus.valueOf(status) }
            .getOrDefault(ScanStatus.MODEL_NOT_INTEGRATED)

        return ScanRecord(
            id = id,
            timestampMillis = timestampMillis,
            imageUriString = imageUriString,
            thumbnailPath = thumbnailPath,
            sourceType = parsedSource,
            status = parsedStatus,
            primaryCategory = parsedCategory,
            topConfidence = topConfidence,
            defects = parsedDefects,
            telemetry = parsedTelemetry,
            modelName = modelName,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            notes = notes
        )
    }

    private fun ScanRecord.toEntity(): ScanRecordEntity {
        return ScanRecordEntity(
            id = id,
            timestampMillis = timestampMillis,
            imageUriString = imageUriString,
            thumbnailPath = thumbnailPath,
            sourceType = sourceType.name,
            status = status.name,
            primaryCategory = primaryCategory?.name,
            topConfidence = topConfidence,
            defectCount = defects.size,
            defectsJson = json.encodeToString(defects),
            telemetryJson = telemetry?.let { json.encodeToString(it) },
            modelName = modelName,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            notes = notes
        )
    }
}
