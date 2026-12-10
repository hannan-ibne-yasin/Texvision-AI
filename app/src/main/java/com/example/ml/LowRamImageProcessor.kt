package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

data class PreparedTensorInput(
    val byteBuffer: ByteBuffer,
    val inputWidth: Int,
    val inputHeight: Int,
    val preprocessTimeMs: Long,
    val bufferSizeBytes: Long,
    val usedRgb565: Boolean
)

/**
 * Memory-safe image preprocessor optimized for low-RAM and limited-CPU devices.
 * Uses downsampled decoding, RGB_565 bitmap configs where supported, reusable direct ByteBuffers,
 * and immediate temporary bitmap recycling.
 */
class LowRamImageProcessor(private val context: Context) {

    private var reusableBuffer: ByteBuffer? = null
    private var reusablePixels: IntArray? = null

    fun ensureDirectBuffer(capacityBytes: Int): ByteBuffer {
        val current = reusableBuffer
        return if (current != null && current.capacity() == capacityBytes) {
            current.rewind()
            current
        } else {
            ByteBuffer.allocateDirect(capacityBytes).apply {
                order(ByteOrder.nativeOrder())
                reusableBuffer = this
            }
        }
    }

    private fun ensurePixelArray(pixelCount: Int): IntArray {
        val current = reusablePixels
        return if (current != null && current.size == pixelCount) {
            current
        } else {
            IntArray(pixelCount).also { reusablePixels = it }
        }
    }

    suspend fun prepareTensorInput(
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int,
        isQuantizedUint8: Boolean
    ): PreparedTensorInput = withContext(Dispatchers.Default) {
        val startNanos = System.nanoTime()
        val scaledBitmap = decodeScaledBitmap(
            uri = uri,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            preferRgb565 = true
        ) ?: error("Unable to decode image from URI: $uri")

        try {
            val channels = 3
            val bytesPerChannel = if (isQuantizedUint8) 1 else 4
            val bufferCapacity = targetWidth * targetHeight * channels * bytesPerChannel
            val buffer = ensureDirectBuffer(bufferCapacity)
            val pixels = ensurePixelArray(targetWidth * targetHeight)

            scaledBitmap.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)

            if (isQuantizedUint8) {
                for (pixel in pixels) {
                    buffer.put(((pixel shr 16) and 0xFF).toByte())
                    buffer.put(((pixel shr 8) and 0xFF).toByte())
                    buffer.put((pixel and 0xFF).toByte())
                }
            } else {
                for (pixel in pixels) {
                    buffer.putFloat(((pixel shr 16) and 0xFF) / 255.0f)
                    buffer.putFloat(((pixel shr 8) and 0xFF) / 255.0f)
                    buffer.putFloat((pixel and 0xFF) / 255.0f)
                }
            }
            buffer.rewind()

            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            PreparedTensorInput(
                byteBuffer = buffer,
                inputWidth = targetWidth,
                inputHeight = targetHeight,
                preprocessTimeMs = elapsedMs,
                bufferSizeBytes = bufferCapacity.toLong(),
                usedRgb565 = scaledBitmap.config == Bitmap.Config.RGB_565
            )
        } finally {
            if (!scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    suspend fun saveHistoryThumbnail(uri: Uri, scanId: String, maxDimensionPx: Int): String? =
        withContext(Dispatchers.IO) {
            val bitmap = decodeDownsampledBitmap(uri, maxDimensionPx, maxDimensionPx) ?: return@withContext null
            try {
                val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val outFile = File(dir, "scan_$scanId.jpg")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                }
                outFile.absolutePath
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }

    suspend fun readImageDimensions(uri: Uri): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    private fun decodeScaledBitmap(
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int,
        preferRgb565: Boolean
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setMemorySizePolicy(
                    if (preferRgb565) ImageDecoder.MEMORY_POLICY_LOW_RAM
                    else ImageDecoder.MEMORY_POLICY_DEFAULT
                )
                decoder.setTargetSize(targetWidth, targetHeight)
            }
        } catch (_: Throwable) {
            val sampled = decodeDownsampledBitmap(uri, targetWidth, targetHeight) ?: return null
            if (sampled.width == targetWidth && sampled.height == targetHeight) {
                sampled
            } else {
                val resized = Bitmap.createScaledBitmap(sampled, targetWidth, targetHeight, true)
                if (resized !== sampled) sampled.recycle()
                resized
            }
        }
    }

    private fun decodeDownsampledBitmap(uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    fun releaseBuffers() {
        reusableBuffer = null
        reusablePixels = null
    }

    companion object {
        fun calculateInSampleSize(
            rawWidth: Int,
            rawHeight: Int,
            reqWidth: Int,
            reqHeight: Int
        ): Int {
            var inSampleSize = 1
            if (rawHeight > reqHeight || rawWidth > reqWidth) {
                val halfHeight = rawHeight / 2
                val halfWidth = rawWidth / 2
                while ((halfHeight / inSampleSize) >= reqHeight &&
                    (halfWidth / inSampleSize) >= reqWidth
                ) {
                    inSampleSize *= 2
                }
            }
            return max(1, inSampleSize)
        }
    }
}
