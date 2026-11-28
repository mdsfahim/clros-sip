package com.example.telecom

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

enum class AccessibilityHelperHealth {
    /** Service is actively bound in this process and ready for concurrent voice capture. */
    HEALTHY_CONNECTED,

    /** Listed as active in AccessibilityManager and waiting briefly for onServiceConnected(). */
    REBINDING,

    /**
     * Settings toggle appears ON in Android Settings, yet Android has unbound/killed the service
     * or flagged it as malfunctioning ("This service is malfunctioning"). Recording will go silent
     * until the user toggles it OFF and back ON in Android Accessibility settings.
     */
    MALFUNCTIONING,

    /** Not enabled in Android Accessibility settings. */
    DISABLED
}

data class AccessibilityHelperSignals(
    val isServiceBound: Boolean = false,
    val isManagerEnabled: Boolean = false,
    val isListedInManager: Boolean = false,
    val isListedInSecureSettings: Boolean = false
)

data class AccessibilityHelperCheckResult(
    val health: AccessibilityHelperHealth,
    val signals: AccessibilityHelperSignals
) {
    val isOperational: Boolean
        get() = health == AccessibilityHelperHealth.HEALTHY_CONNECTED
}

/**
 * Optional, privacy-locked Accessibility Service (`canRetrieveWindowContent="false"`) used solely
 * to satisfy Android 10–17's `AudioPolicyService` concurrent voice-capture exemption during active
 * cellular SIM calls (`VOICE_RECOGNITION`).
 *
 * This service NEVER inspects screen content, window hierarchies, keystrokes, or notifications —
 * [onAccessibilityEvent] is an intentional no-op.
 */
class CallRecordingAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = WeakReference(this)
        _serviceConnectedFlow.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentional no-op: no screen or event inspection is ever performed.
    }

    override fun onInterrupt() {
        // Intentional no-op.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance?.get() === this) {
            activeInstance = null
            _serviceConnectedFlow.value = false
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
            _serviceConnectedFlow.value = false
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<CallRecordingAccessibilityService>? = null

        private val _serviceConnectedFlow = MutableStateFlow(false)
        val serviceConnectedFlow: StateFlow<Boolean> = _serviceConnectedFlow.asStateFlow()

        /**
         * Returns the live connected [AccessibilityService] instance context for Android 12–17
         * `AudioRecord.Builder.setContext(...)` / `MediaRecorder(context)` audio attribution.
         */
        fun activeServiceContext(): Context? = activeInstance?.get()

        fun isServiceConnected(): Boolean = activeInstance?.get() != null

        /**
         * Pure, unit-testable verdict resolver combining live process binding,
         * [AccessibilityManager] active service list, and `Settings.Secure`.
         */
        fun evaluateHealth(signals: AccessibilityHelperSignals): AccessibilityHelperHealth {
            if (signals.isServiceBound) {
                return if (!signals.isManagerEnabled && !signals.isListedInSecureSettings && !signals.isListedInManager) {
                    AccessibilityHelperHealth.DISABLED
                } else {
                    AccessibilityHelperHealth.HEALTHY_CONNECTED
                }
            }
            if (signals.isManagerEnabled && signals.isListedInManager) {
                return AccessibilityHelperHealth.REBINDING
            }
            if (signals.isListedInSecureSettings) {
                // Classic Android zombie / malfunctioning toggle: Settings shows ON, yet system
                // AccessibilityManager dropped or failed to bind the service.
                return AccessibilityHelperHealth.MALFUNCTIONING
            }
            return AccessibilityHelperHealth.DISABLED
        }

        /**
         * Runs a 3-layer runtime verification of the Call Recording Accessibility Helper so
         * stale Android system settings never mask a crashed or malfunctioning service.
         */
        fun checkHealth(context: Context): AccessibilityHelperCheckResult {
            val appCtx = context.applicationContext
            val expectedComponent = ComponentName(appCtx, CallRecordingAccessibilityService::class.java)
            val flatFull = expectedComponent.flattenToString()
            val flatShort = expectedComponent.flattenToShortString()
            val serviceClassName = CallRecordingAccessibilityService::class.java.name
            val packageName = appCtx.packageName

            val isBound = isServiceConnected()

            val am = appCtx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val isManagerEnabled = runCatching { am?.isEnabled == true }.getOrDefault(false)
            val isListedInManager = runCatching {
                am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    ?.any { info ->
                        val infoId = info.id.orEmpty()
                        val svcInfo = info.resolveInfo?.serviceInfo
                        infoId.equals(flatFull, ignoreCase = true) ||
                            infoId.equals(flatShort, ignoreCase = true) ||
                            (svcInfo != null &&
                                svcInfo.packageName == packageName &&
                                svcInfo.name == serviceClassName)
                    } == true
            }.getOrDefault(false)

            val enabledServices = runCatching {
                Settings.Secure.getString(
                    appCtx.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            val isListedInSecureSettings = enabledServices.isNotBlank() && enabledServices
                .split(':')
                .any { entry ->
                    entry.equals(flatFull, ignoreCase = true) ||
                        entry.equals(flatShort, ignoreCase = true)
                }

            val signals = AccessibilityHelperSignals(
                isServiceBound = isBound,
                isManagerEnabled = isManagerEnabled,
                isListedInManager = isListedInManager,
                isListedInSecureSettings = isListedInSecureSettings
            )
            return AccessibilityHelperCheckResult(
                health = evaluateHealth(signals),
                signals = signals
            )
        }

        /**
         * Returns `true` ONLY when the Accessibility Helper is actively bound and operational —
         * never returning a false positive when Android's settings toggle is stuck/malfunctioning.
         */
        fun isHelperEnabled(context: Context): Boolean {
            return checkHealth(context).isOperational
        }

        fun openAccessibilitySettings(context: Context): Boolean {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        /**
         * Opens App Info so Android 13–17 sideloaded APK users can unlock "Allow restricted settings"
         * (3-dot menu or Restricted Settings toggle) before enabling the Accessibility Helper.
         */
        fun openAppInfoSettings(context: Context): Boolean {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}
