package com.example.ml

import android.app.ActivityManager
import android.content.Context

data class DeviceHardwareProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val memoryClassMb: Int,
    val isLowRamDeviceFlag: Boolean,
    val isLowRamTier: Boolean,
    val cpuCores: Int,
    val recommendedThreads: Int,
    val maxPreviewDimensionPx: Int,
    val maxThumbnailDimensionPx: Int
) {
    val tierLabel: String
        get() = if (isLowRamTier) "Low-RAM Eco (${totalRamMb} MB)" else "Standard (${totalRamMb} MB)"

    companion object {
        fun inspect(context: Context): DeviceHardwareProfile {
            val activityManager =
                context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memInfo)

            val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
            val availableRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(64L)
            val memoryClassMb = activityManager?.memoryClass ?: 192
            val isLowRamFlag = activityManager?.isLowRamDevice ?: false
            val isLowRamTier = isLowRamFlag || totalRamMb <= 3072L || memoryClassMb <= 192

            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val recommendedThreads = if (isLowRamTier) {
                minOf(2, cpuCores)
            } else {
                (cpuCores / 2).coerceIn(2, 4)
            }

            return DeviceHardwareProfile(
                totalRamMb = totalRamMb,
                availableRamMb = availableRamMb,
                memoryClassMb = memoryClassMb,
                isLowRamDeviceFlag = isLowRamFlag,
                isLowRamTier = isLowRamTier,
                cpuCores = cpuCores,
                recommendedThreads = recommendedThreads,
                maxPreviewDimensionPx = if (isLowRamTier) 768 else 1080,
                maxThumbnailDimensionPx = 320
            )
        }
    }
}
