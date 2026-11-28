package com.example.telecom

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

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
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<CallRecordingAccessibilityService>? = null

        /**
         * Returns the live connected [AccessibilityService] instance context for Android 12–17
         * `AudioRecord.Builder.setContext(...)` / `MediaRecorder(context)` audio attribution.
         */
        fun activeServiceContext(): Context? = activeInstance?.get()

        fun isServiceConnected(): Boolean = activeInstance?.get() != null

        /**
         * Checks whether the Call Recording Helper is connected or enabled in Android Accessibility
         * settings.
         */
        fun isHelperEnabled(context: Context): Boolean {
            if (isServiceConnected()) return true
            val appCtx = context.applicationContext
            val expectedComponent = ComponentName(appCtx, CallRecordingAccessibilityService::class.java)
            val enabledServices = runCatching {
                Settings.Secure.getString(
                    appCtx.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            if (enabledServices.isBlank()) return false

            val flatFull = expectedComponent.flattenToString()
            val flatShort = expectedComponent.flattenToShortString()
            return enabledServices
                .split(':')
                .any { entry ->
                    entry.equals(flatFull, ignoreCase = true) ||
                        entry.equals(flatShort, ignoreCase = true)
                }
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
