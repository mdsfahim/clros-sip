package com.clros.simbalance

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Active bridge compiled exclusively into the dedicated Airtel Offline Accessibility Beta APK.
 */
object AirtelUssdAccessibilityBridge {

    fun isServiceEnabled(context: Context): Boolean {
        val appContext = context.applicationContext
        val expectedComponent = ComponentName(appContext, AirtelUssdAccessibilityService::class.java)
        val expectedFlat = expectedComponent.flattenToString()
        val expectedShort = expectedComponent.flattenToShortString()

        val enabledInSettings = runCatching {
            val settingValue = Settings.Secure.getString(
                appContext.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            settingValue.split(':').any { entry ->
                val trimmed = entry.trim()
                trimmed.equals(expectedFlat, ignoreCase = true) ||
                    trimmed.equals(expectedShort, ignoreCase = true)
            }
        }.getOrDefault(false)
        if (enabledInSettings) return true

        return runCatching {
            val manager = appContext.getSystemService(AccessibilityManager::class.java)
                ?: return@runCatching false
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info ->
                    val si = info.resolveInfo?.serviceInfo ?: return@any false
                    si.packageName == appContext.packageName &&
                        si.name == AirtelUssdAccessibilityService::class.java.name
                }
        }.getOrDefault(false)
    }

    fun createSettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}

/**
 * Strictly package-scoped, armed-only Accessibility helper that reads Airtel `*1#`
 * interactive USSD balance summaries and immediately taps **Cancel**.
 *
 * - Bundled exclusively in the Accessibility Beta build variant.
 * - Ignores all events in O(1) unless the user manually started an Airtel `*1#` refresh.
 * - Never types into input fields and never clicks Send.
 */
class AirtelUssdAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val session = AirtelUssdSessionCoordinator.activeSessionIfArmed() ?: return
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!AirtelUssdDialogAnalyzer.isAllowedUssdPackage(pkg)) return

        val root = rootInActiveWindow ?: findRootFromNode(event.source) ?: return
        val headerLines = mutableListOf<String>()
        val bodyLines = mutableListOf<String>()
        var cancelNode: AccessibilityNodeInfo? = null
        var visitedCount = 0

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || visitedCount >= 90) return
            visitedCount++

            val className = node.className?.toString().orEmpty()
            val viewId = node.viewIdResourceName
            val text = node.text?.toString()?.trim().orEmpty()
            val contentDesc = node.contentDescription?.toString()?.trim().orEmpty()

            if (cancelNode == null &&
                AirtelUssdDialogAnalyzer.isCancelNodeCandidate(viewId, text, contentDesc)
            ) {
                cancelNode = node
            }

            val isEditText = className.contains("EditText", ignoreCase = true)
            val isButton = className.contains("Button", ignoreCase = true)
            if (text.isNotEmpty() && !isEditText) {
                if (headerLines.size < 6 && !isButton) {
                    headerLines.add(text)
                }
                if (!isButton && !AirtelUssdDialogAnalyzer.isCancelNodeCandidate(viewId, text, contentDesc)) {
                    bodyLines.add(text)
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)

        val dialogSlotHint = AirtelUssdDialogAnalyzer.extractDialogSimSlotHint(headerLines)
        if (dialogSlotHint != null && session.slotIndex in 1..3 && dialogSlotHint != session.slotIndex) {
            return
        }

        val combinedBody = bodyLines.distinct().joinToString("\n")
        if (!AirtelUssdDialogAnalyzer.isLikelyBalanceSummary(combinedBody, session.operator)) return

        val parsePacks = session.operator == BdSimOperator.AIRTEL ||
            session.operator == BdSimOperator.RYZE
        val parsed = SimBalanceParser.parse(combinedBody, parsePacks = parsePacks)
        val clickedCancel = clickNodeOrClickableParent(cancelNode)
        val dismissedCleanly = if (clickedCancel) {
            true
        } else {
            runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
        }

        AirtelUssdSessionCoordinator.completeFromAccessibility(
            token = session.token,
            rawText = combinedBody,
            parsed = parsed,
            dismissedCleanly = dismissedCleanly
        )
    }

    override fun onInterrupt() = Unit

    private fun findRootFromNode(source: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = source ?: return null
        var hops = 0
        while (hops < 16) {
            val parent = current.parent ?: return current
            current = parent
            hops++
        }
        return current
    }

    private fun clickNodeOrClickableParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        var hops = 0
        while (current != null && hops < 5) {
            if (current.isClickable && current.isEnabled) {
                val clicked = runCatching {
                    current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }.getOrDefault(false)
                if (clicked) return true
            }
            current = current.parent
            hops++
        }
        return false
    }
}
