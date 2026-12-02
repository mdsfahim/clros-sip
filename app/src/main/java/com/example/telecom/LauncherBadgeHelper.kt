package com.example.telecom

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.example.MainActivity

/**
 * Coordinates launcher app icon missed-call badge numbers across modern Android notification
 * badges and major OEM launchers (Xiaomi MIUI/HyperOS, Samsung One UI, OPPO/OnePlus/Realme
 * ColorOS, Huawei/Honor, Vivo, and Sony) using zero-crash, Play-compliant best-effort hooks.
 */
object LauncherBadgeHelper {

    const val MAX_BADGE_COUNT: Int = 999

    /**
     * Combines unread SIM, live SIP, and offline SIP missed call counts into a normalized
     * non-negative launcher badge count capped at [MAX_BADGE_COUNT].
     */
    fun normalizeBadgeCount(simCount: Int, sipCount: Int, offlineCount: Int = 0): Int {
        val total = simCount.coerceAtLeast(0) +
            sipCount.coerceAtLeast(0) +
            offlineCount.coerceAtLeast(0)
        return total.coerceIn(0, MAX_BADGE_COUNT)
    }

    /**
     * Applies MIUI / HyperOS numeric badge metadata directly to a posted [Notification] when
     * running on Xiaomi / Redmi / POCO devices. Silently no-ops on all other devices.
     */
    fun applyNotificationBadgeCount(notification: Notification, count: Int) {
        val safeCount = count.coerceIn(0, MAX_BADGE_COUNT)
        runCatching {
            val field = notification.javaClass.getDeclaredField("extraNotification")
            field.isAccessible = true
            val extraNotification = field.get(notification) ?: return
            val setMessageCount = extraNotification.javaClass.getDeclaredMethod(
                "setMessageCount",
                Int::class.javaPrimitiveType
            )
            setMessageCount.invoke(extraNotification, safeCount)
        }
    }

    /**
     * Pushes the combined unread missed-call count to OEM launcher badge providers/broadcasts.
     * Standard Android 10+ launchers (Pixel, One UI, OxygenOS, ColorOS, Nothing OS, etc.) also
     * derive the numeric badge directly from active missed-call notifications with `setNumber()`.
     */
    fun applyLauncherBadgeCount(context: Context, totalCount: Int) {
        val appCtx = context.applicationContext
        val safeCount = totalCount.coerceIn(0, MAX_BADGE_COUNT)
        val packageName = appCtx.packageName
        val launcherClassName = resolveLauncherClassName(appCtx)

        // 1. Samsung One UI / TouchWiz / Apex / Nova standard badge broadcast
        runCatching {
            val intent = Intent("android.intent.action.BADGE_COUNT_UPDATE").apply {
                putExtra("badge_count", safeCount)
                putExtra("badge_count_package_name", packageName)
                putExtra("badge_count_class_name", launcherClassName)
            }
            appCtx.sendBroadcast(intent)
        }

        // 2. Huawei / Honor EMUI / MagicOS badge ContentProvider
        val huaweiHonorExtras = Bundle().apply {
            putString("package", packageName)
            putString("class", launcherClassName)
            putInt("badgenumber", safeCount)
        }
        runCatching {
            appCtx.contentResolver.call(
                Uri.parse("content://com.huawei.android.launcher.settings/badge/"),
                "change_badge",
                null,
                huaweiHonorExtras
            )
        }
        runCatching {
            appCtx.contentResolver.call(
                Uri.parse("content://com.hihonor.android.launcher.settings/badge/"),
                "change_badge",
                null,
                huaweiHonorExtras
            )
        }

        // 3. OPPO / Realme / OnePlus ColorOS badge ContentProvider
        runCatching {
            val extras = Bundle().apply {
                putInt("app_badge_count", safeCount)
                putString("app_badge_packageName", packageName)
            }
            appCtx.contentResolver.call(
                Uri.parse("content://com.android.badge/badge"),
                "setAppBadgeCount",
                null,
                extras
            )
        }

        // 4. Vivo FuntouchOS / OriginOS badge broadcast
        runCatching {
            val intent = Intent("launcher.action.CHANGE_APPLICATION_NOTIFICATION_NUM").apply {
                putExtra("packageName", packageName)
                putExtra("className", launcherClassName)
                putExtra("notificationNum", safeCount)
            }
            appCtx.sendBroadcast(intent)
        }

        // 5. Sony Xperia Home badge broadcast
        runCatching {
            val intent = Intent("com.sonyericsson.home.action.UPDATE_BADGE").apply {
                putExtra("com.sonyericsson.home.intent.extra.badge.PACKAGE_NAME", packageName)
                putExtra("com.sonyericsson.home.intent.extra.badge.ACTIVITY_NAME", launcherClassName)
                putExtra("com.sonyericsson.home.intent.extra.badge.MESSAGE", safeCount.toString())
                putExtra("com.sonyericsson.home.intent.extra.badge.SHOW_MESSAGE", safeCount > 0)
            }
            appCtx.sendBroadcast(intent)
        }
    }

    private fun resolveLauncherClassName(context: Context): String {
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
        }.getOrNull()
        return launchIntent?.component?.className ?: MainActivity::class.java.name
    }
}
