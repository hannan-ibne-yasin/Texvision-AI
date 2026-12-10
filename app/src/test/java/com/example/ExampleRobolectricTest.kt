package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ScanRecord
import com.example.data.local.ScanSourceType
import com.example.data.local.ScanStatus
import com.example.data.local.TexVisionDatabase
import com.example.data.repository.ScanHistoryRepository
import com.example.domain.model.DefectCategory
import com.example.domain.model.FabricAnalysisResult
import com.example.domain.model.ModelIntegrationState
import com.example.ml.LowRamImageProcessor
import com.example.ml.TfliteFabricDefectAnalyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches TexVision AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TexVision AI", context.getString(R.string.app_name))
    }

    @Test
    fun `analyzer reports ModelNotIntegrated and produces no fake detections when model missing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = LowRamImageProcessor(context)
        val analyzer = TfliteFabricDefectAnalyzer(context, processor)

        analyzer.initialize()
        assertTrue(analyzer.modelState.value is ModelIntegrationState.NotIntegrated)

        val tempFile = File(context.cacheDir, "test_swatch.jpg")
        val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.RGB_565)
        FileOutputStream(tempFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()

        val result = analyzer.analyze(Uri.fromFile(tempFile))
        assertTrue(result is FabricAnalysisResult.ModelNotIntegrated)
        val notIntegrated = result as FabricAnalysisResult.ModelNotIntegrated
        assertEquals(320, notIntegrated.telemetry.inputTensorWidth)
        assertEquals(320, notIntegrated.telemetry.inputTensorHeight)

        analyzer.close()
        tempFile.delete()
    }

    @Test
    fun `room scan history repository persists and deletes records`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TexVisionDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = ScanHistoryRepository(db.scanRecordDao())

        val record = ScanRecord(
            id = "scan-001",
            timestampMillis = 1_700_000_000_000L,
            imageUriString = "content://media/test/1",
            thumbnailPath = null,
            sourceType = ScanSourceType.GALLERY,
            status = ScanStatus.MODEL_NOT_INTEGRATED,
            primaryCategory = DefectCategory.WEAVING_DEFECT,
            topConfidence = null,
            defects = emptyList(),
            telemetry = null,
            modelName = null,
            imageWidth = 1024,
            imageHeight = 768,
            notes = "Test entry"
        )

        repo.saveScan(record)
        val items = repo.scanHistory.first()
        assertEquals(1, items.size)
        assertEquals("scan-001", items.first().id)

        repo.deleteScan(record)
        assertTrue(repo.scanHistory.first().isEmpty())
        db.close()
    }
}
