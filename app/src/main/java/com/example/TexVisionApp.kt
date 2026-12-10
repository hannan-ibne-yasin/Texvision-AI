package com.example

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.TexVisionDatabase
import com.example.data.repository.ScanHistoryRepository
import com.example.ml.FabricDefectAnalyzer
import com.example.ml.LowRamImageProcessor
import com.example.ml.TfliteFabricDefectAnalyzer

class TexVisionApp : Application(), ImageLoaderFactory {

    val imageProcessor: LowRamImageProcessor by lazy {
        LowRamImageProcessor(this)
    }

    val analyzer: FabricDefectAnalyzer by lazy {
        TfliteFabricDefectAnalyzer(this, imageProcessor)
    }

    val database: TexVisionDatabase by lazy {
        TexVisionDatabase.getInstance(this)
    }

    val historyRepository: ScanHistoryRepository by lazy {
        ScanHistoryRepository(database.scanRecordDao())
    }

    /**
     * Bounded memory & disk Coil configuration tailored for limited-RAM hardware:
     * - Caps memory cache at 12% of app heap
     * - Enables RGB_565 decoding (50% lower bitmap memory footprint)
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowRgb565(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_preview_cache"))
                    .maxSizeBytes(24L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            imageProcessor.releaseBuffers()
        }
    }
}
