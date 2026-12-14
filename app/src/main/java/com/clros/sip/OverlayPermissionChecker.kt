package com.clros.sip

import android.app.AppOpsManager
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Explicit AppOps state for `OPSTR_SYSTEM_ALERT_WINDOW`.
 *
 * Separating [ALLOWED] from [DEFAULT] and [DENIED] prevents Android 10–15 / OEM reinstall bugs
 * where `Settings.canDrawOverlays()` reports a false positive for `MODE_DEFAULT` or stale records.
 */
enum class OverlayAppOpsStatus {
    ALLOWED,
    DEFAULT,
    DENIED,
    UNAVAILABLE
}

/**
 * Outcome of attaching and immediately removing an invisible `0x0` `TYPE_APPLICATION_OVERLAY`
 * probe view via [WindowManager].
 */
enum class OverlayProbeResult {
    PASSED,
    FAILED,
    NOT_RUN
}

/**
 * Snapshot of all three overlay verification signals used by [OverlayPermissionChecker.evaluateVerdict].
 */
data class OverlayPermissionSignals(
    val settingsCanDrawOverlays: Boolean,
    val appOpsStatus: OverlayAppOpsStatus,
    val probeResult: OverlayProbeResult
)

/**
 * Pure state-reconciliation outcome for Floating Call Overlay preferences and runtime activation.
 *
 * Ensures [persistedUserOptIn] is NEVER automatically erased to `false` when Android delays,
 * restricts, or revokes `SYSTEM_ALERT_WINDOW` (e.g., across an APK update or OEM startup lag),
 * while [runtimeActive] remains strictly gated by both user opt-in and verified OS permission.
 */
data class OverlayReconcileDecision(
    val persistedUserOptIn: Boolean,
    val runtimeActive: Boolean,
    val nextPendingOptIn: Boolean,
    val shouldNotifyEnabled: Boolean,
    val shouldNotifyEnableLater: Boolean
)

/**
 * Pure, unit-testable state machine governing Floating Call Overlay opt-in preservation and
 * automatic resumption once OS permission is verified.
 */
object OverlayPreferenceReconciler {

    fun reconcile(
        storedUserOptIn: Boolean,
        hasVerifiedPermission: Boolean,
        pendingOverlayOptIn: Boolean,
        clearPendingIfDenied: Boolean
    ): OverlayReconcileDecision {
        return if (hasVerifiedPermission) {
            val nextOptIn = storedUserOptIn || pendingOverlayOptIn
            OverlayReconcileDecision(
                persistedUserOptIn = nextOptIn,
                runtimeActive = nextOptIn,
                nextPendingOptIn = false,
                shouldNotifyEnabled = pendingOverlayOptIn,
                shouldNotifyEnableLater = false
            )
        } else {
            val nextPending = if (clearPendingIfDenied) false else pendingOverlayOptIn
            // Never overwrite storedUserOptIn to false when OS permission is temporarily
            // unavailable/delayed/revoked; only pause runtime display until permission returns.
            OverlayReconcileDecision(
                persistedUserOptIn = storedUserOptIn,
                runtimeActive = false,
                nextPendingOptIn = nextPending,
                shouldNotifyEnabled = false,
                shouldNotifyEnableLater = clearPendingIfDenied && pendingOverlayOptIn && !storedUserOptIn
            )
        }
    }
}

/**
 * Single source of truth for verifying Android "Display over other apps" (`SYSTEM_ALERT_WINDOW`)
 * permission across the app, Settings UI, and background call services.
 *
 * Uses a 3-layer verification pipeline:
 * 1. [Settings.canDrawOverlays] must be `true`.
 * 2. [AppOpsManager.unsafeCheckOpNoThrow] for `OPSTR_SYSTEM_ALERT_WINDOW` must explicitly be
 *    [AppOpsManager.MODE_ALLOWED] (rejecting `MODE_DEFAULT`, `MODE_IGNORED`, `MODE_ERRORED`).
 * 3. On the main thread, a live invisible `0x0` `TYPE_APPLICATION_OVERLAY` attach/detach probe via
 *    [WindowManager] confirms the system actually allows adding an overlay window right now.
 */
object OverlayPermissionChecker {
    private const val TAG = "OverlayPermissionChecker"
    private const val PROBE_CACHE_TTL_MS = 10_000L

    @Volatile
    private var lastProbeResult: OverlayProbeResult = OverlayProbeResult.NOT_RUN

    @Volatile
    private var lastProbeElapsedMs: Long = 0L

    private val _runtimeRevocationCounter = MutableStateFlow(0)
    val runtimeRevocationCounter: StateFlow<Int> = _runtimeRevocationCounter.asStateFlow()

    /**
     * Pure, unit-testable verdict function combining all three verification layers.
     */
    fun evaluateVerdict(signals: OverlayPermissionSignals): Boolean {
        if (!signals.settingsCanDrawOverlays) return false
        if (signals.probeResult == OverlayProbeResult.FAILED) return false
        return when (signals.appOpsStatus) {
            OverlayAppOpsStatus.ALLOWED -> true
            OverlayAppOpsStatus.DEFAULT,
            OverlayAppOpsStatus.DENIED -> false
            OverlayAppOpsStatus.UNAVAILABLE -> signals.probeResult == OverlayProbeResult.PASSED
        }
    }

    /**
     * Maps raw [AppOpsManager] integer mode constants to [OverlayAppOpsStatus].
     */
    fun mapAppOpsMode(mode: Int): OverlayAppOpsStatus {
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> OverlayAppOpsStatus.ALLOWED
            AppOpsManager.MODE_DEFAULT -> OverlayAppOpsStatus.DEFAULT
            else -> OverlayAppOpsStatus.DENIED
        }
    }

    /**
     * Clears any cached WindowManager probe outcome so the next main-thread check performs a fresh
     * live attach/detach probe.
     */
    fun invalidateCache() {
        lastProbeResult = OverlayProbeResult.NOT_RUN
        lastProbeElapsedMs = 0L
    }

    /**
     * Records a live [WindowManager] rejection (`BadTokenException` / `SecurityException`) caught
     * while attempting to display the real floating call pill, immediately invalidating any prior
     * positive verdict and notifying active UI observers.
     */
    fun recordRuntimeAttachmentDenied() {
        lastProbeResult = OverlayProbeResult.FAILED
        lastProbeElapsedMs = SystemClock.elapsedRealtime()
        _runtimeRevocationCounter.value = _runtimeRevocationCounter.value + 1
    }

    /**
     * Verifies whether Android genuinely allows drawing `TYPE_APPLICATION_OVERLAY` windows right now.
     *
     * @param forceLiveProbe when `true` and invoked on the main thread, bypasses the short probe
     *   cache and executes a fresh `0x0` invisible [WindowManager] attach/detach probe.
     */
    fun hasVerifiedOverlayPermission(
        context: Context,
        forceLiveProbe: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext ?: context
        val settingsAllowed = runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)
        if (!settingsAllowed) {
            invalidateCache()
            return false
        }

        val appOpsStatus = readAppOpsStatus(appContext)
        if (appOpsStatus == OverlayAppOpsStatus.DEFAULT || appOpsStatus == OverlayAppOpsStatus.DENIED) {
            invalidateCache()
            return false
        }

        val nowMs = SystemClock.elapsedRealtime()
        val cacheFresh = lastProbeResult != OverlayProbeResult.NOT_RUN &&
            (nowMs - lastProbeElapsedMs) in 0L..PROBE_CACHE_TTL_MS

        val probeResult = if (Looper.myLooper() == Looper.getMainLooper()) {
            if (forceLiveProbe || !cacheFresh) {
                runInvisibleOverlayProbe(appContext).also { result ->
                    lastProbeResult = result
                    lastProbeElapsedMs = nowMs
                }
            } else {
                lastProbeResult
            }
        } else {
            // Worker threads cannot add/remove WindowManager views directly: honor the latest
            // verified probe result if still fresh (including any recent runtime denial).
            if (cacheFresh) lastProbeResult else OverlayProbeResult.NOT_RUN
        }

        return evaluateVerdict(
            OverlayPermissionSignals(
                settingsCanDrawOverlays = settingsAllowed,
                appOpsStatus = appOpsStatus,
                probeResult = probeResult
            )
        )
    }

    private fun readAppOpsStatus(appContext: Context): OverlayAppOpsStatus {
        return try {
            val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return OverlayAppOpsStatus.UNAVAILABLE
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    Process.myUid(),
                    appContext.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    Process.myUid(),
                    appContext.packageName
                )
            }
            mapAppOpsMode(mode)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read AppOps OPSTR_SYSTEM_ALERT_WINDOW", t)
            OverlayAppOpsStatus.UNAVAILABLE
        }
    }

    private fun runInvisibleOverlayProbe(appContext: Context): OverlayProbeResult {
        val probeContext = resolveOverlayWindowContext(appContext)
        val windowManager = probeContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return OverlayProbeResult.FAILED

        val probeView = View(probeContext).apply {
            visibility = View.INVISIBLE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val params = WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSPARENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        var attached = false
        return try {
            windowManager.addView(probeView, params)
            attached = true
            OverlayProbeResult.PASSED
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Overlay probe rejected by WindowManager (BadTokenException)", e)
            OverlayProbeResult.FAILED
        } catch (e: SecurityException) {
            Log.w(TAG, "Overlay probe rejected by WindowManager (SecurityException)", e)
            OverlayProbeResult.FAILED
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay probe failed", t)
            OverlayProbeResult.FAILED
        } finally {
            if (attached) {
                runCatching { windowManager.removeViewImmediate(probeView) }
                    .onFailure { runCatching { windowManager.removeView(probeView) } }
            }
        }
    }

    private fun resolveOverlayWindowContext(appContext: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            if (defaultDisplay != null) {
                return runCatching {
                    appContext
                        .createDisplayContext(defaultDisplay)
                        .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                }.getOrDefault(appContext)
            }
        }
        return appContext
    }
}
