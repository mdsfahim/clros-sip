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
            val maxCpuFreqMhz = readMaxCpuFreqMhz(cpuCores)
            val isEntryLevelSoc = detectEntryLevelSoc()
            val detectedTier = classifyTier(
                isLowRamDevice = isLowRamDevice,
                totalRamMb = totalRamMb,
                memoryClassMb = memoryClassMb,
                cpuCores = cpuCores,
                maxCpuFreqMhz = maxCpuFreqMhz,
                isEntryLevelSoc = isEntryLevelSoc
            )
            configFor(detectedTier)
        }.getOrElse {
            configFor(DevicePerformanceTier.MID)
        }
        currentConfig = resolved
        return resolved
    }

    private fun readMaxCpuFreqMhz(cpuCores: Int): Int {
        var maxKhz = 0L
        val limit = cpuCores.coerceIn(1, 16)
        for (core in 0 until limit) {
            val file = java.io.File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq")
            val khz = runCatching {
                if (file.canRead()) file.readText().trim().toLongOrNull() ?: 0L else 0L
            }.getOrDefault(0L)
            if (khz > maxKhz) maxKhz = khz
        }
        return if (maxKhz > 0L) (maxKhz / 1000L).toInt() else 0
    }

    private fun detectEntryLevelSoc(): Boolean {
        val socModel = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            android.os.Build.SOC_MODEL.orEmpty()
        } else {
            ""
        }
        val signature = "${android.os.Build.HARDWARE} ${android.os.Build.BOARD} $socModel"
            .lowercase(java.util.Locale.ROOT)
        return ENTRY_LEVEL_SOC_MARKERS.any { marker -> signature.contains(marker) }
    }

    private val ENTRY_LEVEL_SOC_MARKERS = listOf(
        "mt6765", "mt6762", "mt6761", "mt6739", "mt6750", "mt6755", "mt6753",
        "helio p35", "helio g35", "helio g25", "helio a22", "helio a25",
        "sc9863", "sc9832", "sp9863", "unisoc",
        "msm8937", "msm8940", "msm8953", "sdm429", "sdm439", "sdm450", "sdm632", "qm215"
    )

    /**
     * Pure tier classifier for both runtime startup and unit tests.
     *
     * - [DevicePerformanceTier.LOW]: Android Go / `isLowRamDevice`, RAM <= 3,584 MB,
     *   heap memory class <= 128 MB, <= 4 CPU cores paired with <= 4,096 MB RAM, or
     *   entry-level SoCs / low max CPU clock (<= 2,350 MHz) paired with <= 6,144 MB RAM
     *   (such as Oppo A54 6/128 on Helio P35).
     * - [DevicePerformanceTier.MID]: RAM <= 6,144 MB, heap memory class <= 256 MB,
     *   <= 6 CPU cores, or max CPU clock <= 2,400 MHz.
     * - [DevicePerformanceTier.HIGH]: devices exceeding mid-range thresholds.
     */
    fun classifyTier(
        isLowRamDevice: Boolean,
        totalRamMb: Int,
        memoryClassMb: Int,
        cpuCores: Int,
        maxCpuFreqMhz: Int = 0,
        isEntryLevelSoc: Boolean = false
    ): DevicePerformanceTier {
        if (isLowRamDevice) return DevicePerformanceTier.LOW
        if (memoryClassMb in 1..128) return DevicePerformanceTier.LOW
        if (totalRamMb in 1..3584) return DevicePerformanceTier.LOW
        if (cpuCores <= 4 && totalRamMb in 1..4096) return DevicePerformanceTier.LOW
        if (isEntryLevelSoc && totalRamMb in 1..6144) return DevicePerformanceTier.LOW
        if (maxCpuFreqMhz in 1..2350 && totalRamMb in 1..6144) return DevicePerformanceTier.LOW

        if (memoryClassMb in 1..256) return DevicePerformanceTier.MID
        if (totalRamMb in 1..6144) return DevicePerformanceTier.MID
        if (cpuCores <= 6) return DevicePerformanceTier.MID
        if (maxCpuFreqMhz in 1..2450) return DevicePerformanceTier.MID

        return DevicePerformanceTier.HIGH
    }

    fun configFor(tier: DevicePerformanceTier): DevicePerformanceConfig = when (tier) {
        DevicePerformanceTier.LOW -> DevicePerformanceConfig(
            tier = DevicePerformanceTier.LOW,
            photoCacheKb = 2 * 1024,
            waveAvatarCacheKb = 1536,
            decryptCacheEntries = 1536,
            avatarMaxEdgePx = 128,
            backgroundInitDelayMs = 450L,
            maxBlurRadiusDp = 0f,
            maxWindowBlurPx = 0,
            allowAmbientMotion = false,
            maxDynamicShadowElevationDp = 0f,
            maxCardShadowElevationDp = 0f,
            motionDurationScale = 0.50f
        )

        DevicePerformanceTier.MID -> DevicePerformanceConfig(
            tier = DevicePerformanceTier.MID,
            photoCacheKb = 4 * 1024,
            waveAvatarCacheKb = 3 * 1024,
            decryptCacheEntries = 2560,
            avatarMaxEdgePx = 160,
            backgroundInitDelayMs = 220L,
            maxBlurRadiusDp = 10f,
            maxWindowBlurPx = 22,
            allowAmbientMotion = true,
            maxDynamicShadowElevationDp = 8f,
            maxCardShadowElevationDp = 4f,
            motionDurationScale = 0.80f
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

    fun shouldUseLightweightScreenTransitions(
        tier: DevicePerformanceTier = currentConfig.tier
    ): Boolean = tier == DevicePerformanceTier.LOW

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
