package com.clros.data

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context

/**
 * Hardware performance tier automatically detected from RAM and CPU capabilities at launch.
 */
enum class DevicePerformanceTier {
    LOW,
    MID,
    HIGH
}

/**
 * Resolved runtime budgets and rendering caps for a [DevicePerformanceTier].
 */
data class DevicePerformanceConfig(
    val tier: DevicePerformanceTier,
    val photoCacheKb: Int,
    val waveAvatarCacheKb: Int,
    val decryptCacheEntries: Int,
    val avatarMaxEdgePx: Int,
    val backgroundInitDelayMs: Long,
    val maxBlurRadiusDp: Float,
    val maxWindowBlurPx: Int,
    val allowAmbientMotion: Boolean,
    val maxDynamicShadowElevationDp: Float,
    val maxCardShadowElevationDp: Float,
    val motionDurationScale: Float
)

/**
 * Action resolved for Android memory-trim callbacks.
 */
enum class MemoryTrimAction {
    NONE,
    TRIM_HALF,
    CLEAR_ALL
}

/**
 * Pure, unit-testable device performance profiler that classifies Android hardware into
 * [DevicePerformanceTier.LOW], [DevicePerformanceTier.MID], or [DevicePerformanceTier.HIGH]
 * using RAM and CPU signals—with zero extra user toggles.
 */
object DevicePerformanceProfile {

    @Volatile
    private var currentConfig: DevicePerformanceConfig = configFor(DevicePerformanceTier.MID)

    val current: DevicePerformanceConfig
        get() = currentConfig

    val tier: DevicePerformanceTier
        get() = currentConfig.tier

    fun init(context: Context): DevicePerformanceConfig {
        val resolved = runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalRamMb = if (memInfo.totalMem > 0L) {
                (memInfo.totalMem / (1024L * 1024L)).toInt()
            } else {
                0
            }
            val memoryClassMb = am?.memoryClass ?: 0
            val isLowRamDevice = am?.isLowRamDevice ?: false
            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val detectedTier = classifyTier(
                isLowRamDevice = isLowRamDevice,
                totalRamMb = totalRamMb,
                memoryClassMb = memoryClassMb,
                cpuCores = cpuCores
            )
            configFor(detectedTier)
        }.getOrElse {
            configFor(DevicePerformanceTier.MID)
        }
        currentConfig = resolved
        return resolved
    }

    /**
     * Pure tier classifier for both runtime startup and unit tests.
     *
     * - [DevicePerformanceTier.LOW]: Android Go / `isLowRamDevice`, RAM <= 3,584 MB,
     *   heap memory class <= 128 MB, or <= 4 CPU cores paired with <= 4,096 MB RAM.
     * - [DevicePerformanceTier.MID]: RAM <= 6,144 MB, heap memory class <= 256 MB,
     *   or <= 6 CPU cores.
     * - [DevicePerformanceTier.HIGH]: devices exceeding mid-range thresholds.
     */
    fun classifyTier(
        isLowRamDevice: Boolean,
        totalRamMb: Int,
        memoryClassMb: Int,
        cpuCores: Int
    ): DevicePerformanceTier {
        if (isLowRamDevice) return DevicePerformanceTier.LOW
        if (memoryClassMb in 1..128) return DevicePerformanceTier.LOW
        if (totalRamMb in 1..3584) return DevicePerformanceTier.LOW
        if (cpuCores <= 4 && totalRamMb in 1..4096) return DevicePerformanceTier.LOW

        if (memoryClassMb in 1..256) return DevicePerformanceTier.MID
        if (totalRamMb in 1..6144) return DevicePerformanceTier.MID
        if (cpuCores <= 6) return DevicePerformanceTier.MID

        return DevicePerformanceTier.HIGH
    }

    fun configFor(tier: DevicePerformanceTier): DevicePerformanceConfig = when (tier) {
        DevicePerformanceTier.LOW -> DevicePerformanceConfig(
            tier = DevicePerformanceTier.LOW,
            photoCacheKb = 2 * 1024,
            waveAvatarCacheKb = 1536,
            decryptCacheEntries = 1024,
            avatarMaxEdgePx = 128,
            backgroundInitDelayMs = 350L,
            maxBlurRadiusDp = 8f,
            maxWindowBlurPx = 16,
            allowAmbientMotion = false,
            maxDynamicShadowElevationDp = 4f,
            maxCardShadowElevationDp = 2f,
            motionDurationScale = 0.72f
        )

        DevicePerformanceTier.MID -> DevicePerformanceConfig(
            tier = DevicePerformanceTier.MID,
            photoCacheKb = 4 * 1024,
            waveAvatarCacheKb = 3 * 1024,
            decryptCacheEntries = 2048,
            avatarMaxEdgePx = 160,
            backgroundInitDelayMs = 120L,
            maxBlurRadiusDp = 14f,
            maxWindowBlurPx = 32,
            allowAmbientMotion = true,
            maxDynamicShadowElevationDp = 10f,
            maxCardShadowElevationDp = 6f,
            motionDurationScale = 0.90f
        )

        DevicePerformanceTier.HIGH -> DevicePerformanceConfig(
            tier = DevicePerformanceTier.HIGH,
            photoCacheKb = 6 * 1024,
            waveAvatarCacheKb = 4 * 1024,
            decryptCacheEntries = 4096,
            avatarMaxEdgePx = 192,
            backgroundInitDelayMs = 0L,
            maxBlurRadiusDp = 18f,
            maxWindowBlurPx = 44,
            allowAmbientMotion = true,
            maxDynamicShadowElevationDp = 14f,
            maxCardShadowElevationDp = 9f,
            motionDurationScale = 1.0f
        )
    }

    /**
     * Maps Android [ComponentCallbacks2] trim levels to cache eviction actions without touching
     * active call state or SIP connectivity.
     */
    @Suppress("DEPRECATION")
    fun resolveTrimAction(level: Int): MemoryTrimAction = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> MemoryTrimAction.CLEAR_ALL
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> MemoryTrimAction.CLEAR_ALL
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> MemoryTrimAction.TRIM_HALF
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> MemoryTrimAction.TRIM_HALF
        else -> MemoryTrimAction.NONE
    }

    internal fun setTierForTest(tier: DevicePerformanceTier) {
        currentConfig = configFor(tier)
    }
}
