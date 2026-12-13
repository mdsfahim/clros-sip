package com.clros.util

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.clros.telecom.TelecomHelper

/**
 * Centralized OS-version and hardware capability checks so features unsupported on the installed
 * Android version or device hardware can be gracefully disabled (greyed out) with clear reasons.
 */
object DeviceCapabilities {

    /** Material You wallpaper dynamic colors require Android 12 (API 31+). */
    fun supportsSystemDynamicColor(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.S

    /** System-wide Dark Theme toggle in Android Settings was introduced in Android 10 (API 29+). */
    fun supportsSystemDarkTheme(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.Q

    /** Zero-permission Scoped Storage publishing to public `Music/Call Records` requires Android 10 (API 29+). */
    fun supportsPublicRecordingFolder(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.Q

    /** Cellular SIM calling and Default Phone Dialer features require device telephony hardware. */
    fun hasCellularTelephony(context: Context): Boolean = runCatching {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }.getOrDefault(true)

    /**
     * Android 10+ Go Edition (`isLowRamDevice`) blocks `SYSTEM_ALERT_WINDOW` overlays at the OS
     * level unless already granted. All standard Android 8.0+ devices support floating overlays.
     */
    fun supportsFloatingOverlay(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (runCatching { Settings.canDrawOverlays(context.applicationContext) }.getOrDefault(false)) {
            return true
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isRestrictedAndroidGo = sdkInt >= Build.VERSION_CODES.Q && am?.isLowRamDevice == true
        return !isRestrictedAndroidGo
    }

    /** System Blocked Numbers manager requires cellular telephony hardware and a resolvable Telecom intent. */
    fun supportsSystemBlocklist(context: Context): Boolean =
        hasCellularTelephony(context) && TelecomHelper.createSystemBlocklistIntent(context) != null

    /** Android 10 (API 29+) RoleManager supports ROLE_CALL_SCREENING for Default Caller ID & Spam apps. */
    fun supportsCallScreeningRole(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.Q || !hasCellularTelephony(context)) return false
        return runCatching {
            val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
            roleManager?.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true
        }.getOrDefault(false)
    }

    fun isDefaultCallScreeningApp(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.Q) return false
        return runCatching {
            val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
            roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true
        }.getOrDefault(false)
    }

    fun createCallScreeningRoleIntent(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): android.content.Intent? {
        if (sdkInt < Build.VERSION_CODES.Q) return null
        return runCatching {
            val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)
            ) {
                roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
            } else {
                null
            }
        }.getOrNull()
    }
}

