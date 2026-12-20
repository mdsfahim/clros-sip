package com.clros.simbalance

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Inert bridge compiled only into standard builds so no AccessibilityService bytecode,
 * AccessibilityManager lookup, or accessibility settings intent exists in the standard APK.
 */
object AirtelUssdAccessibilityBridge {

    fun isServiceEnabled(context: Context): Boolean = false

    fun createSettingsIntent(): Intent =
        Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
