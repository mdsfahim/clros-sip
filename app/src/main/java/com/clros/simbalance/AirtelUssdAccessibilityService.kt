package com.clros.simbalance

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import com.clros.security.SecureLogger
import com.clros.telecom.TelecomSimInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pure, unit-testable analyzer for Android system `Carrier info` interactive USSD popups
 * (specifically Airtel `*1#`).
 */
object AirtelUssdDialogAnalyzer {

    val ALLOWED_USSD_PACKAGES: Set<String> = setOf(
        "com.android.phone",
        "com.android.server.telecom",
        "com.google.android.dialer",
        "com.oplus.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.app.telephonyui",
        "com.miui.phone",
        "com.vivo.telephony",
        "com.coloros.phone",
        "com.android.incallui"
    )

    private val progressKeywords = listOf(
        "ussd code running",
        "running ussd",
        "please wait",
        "requesting",
        "processing"
    )

    private val cancelLabels = setOf(
        "cancel",
        "dismiss",
        "close",
        "বাতিল"
    )

    private val explicitSimSlotRegex = Regex(
        """\bsim\s*([1-3])\b""",
        RegexOption.IGNORE_CASE
    )

    fun isAllowedUssdPackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return false
        return pkg in ALLOWED_USSD_PACKAGES ||
            pkg.contains("telephony") ||
            pkg.contains("phone") ||
            pkg.contains("telecom")
    }

    fun isTransientProgressDialog(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower.isEmpty()) return true
        return progressKeywords.any { lower.contains(it) } &&
            !lower.contains("balance") &&
            !lower.contains("total mins") &&
            !lower.contains("total data")
    }

    /**
     * Returns true once the carrier popup contains a real balance summary rather than
     * a loading spinner or unrelated system dialog.
     *
     * For Banglalink (`*124#`), menu offer rows such as `1)5GB-7 Days-50TK` or
     * `2)150MIN-30 Days-97Tk` must never be mistaken for user packs (`parsePacks = false`).
     */
    fun isLikelyBalanceSummary(
        text: String,
        operator: BdSimOperator = BdSimOperator.AIRTEL
    ): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || isTransientProgressDialog(trimmed)) return false
        val parsePacks = operator == BdSimOperator.AIRTEL
        val parsed = SimBalanceParser.parse(trimmed, parsePacks = parsePacks)
        if (!parsed.balance.isNullOrBlank()) return true
        if (!parsePacks) return false
        val populatedPackFields = listOf(
            parsed.expiry,
            parsed.minutes,
            parsed.smsPack,
            parsed.dataPack
        ).count { !it.isNullOrBlank() }
        return populatedPackFields >= 2
    }

    fun isLikelyAirtelBalanceSummary(text: String): Boolean =
        isLikelyBalanceSummary(text, BdSimOperator.AIRTEL)

    /**
     * Best-effort SIM slot hint extraction from the header lines of Android's `Carrier info` dialog
     * (e.g., `["2", "Carrier info", ...]` or `["SIM 2 · Carrier info", ...]`).
     * Returns `null` if the OEM dialog does not expose an unambiguous slot badge.
     */
    fun extractDialogSimSlotHint(headerLines: List<String>): Int? {
        val top = headerLines.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        if (top.isEmpty()) return null
        for (line in top) {
            explicitSimSlotRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { slot ->
                return slot
            }
        }
        val carrierInfoIdx = top.indexOfFirst {
            it.contains("carrier info", ignoreCase = true) ||
                it.contains("ussd", ignoreCase = true)
        }
        if (carrierInfoIdx > 0) {
            val prev = top[carrierInfoIdx - 1]
            if (prev.length == 1 && prev[0] in '1'..'3') {
                return prev.toIntOrNull()
            }
        }
        return null
    }

    /**
     * Identifies the **Cancel** action button on Android's interactive USSD dialog.
     * Explicitly refuses Send / Reply / OK buttons so the helper is strictly Cancel-only.
     */
    fun isCancelNodeCandidate(
        viewIdResourceName: String?,
        text: CharSequence?,
        contentDescription: CharSequence?
    ): Boolean {
        val idLower = viewIdResourceName?.trim()?.lowercase().orEmpty()
        val labelLower = text?.toString()?.trim()?.lowercase().orEmpty()
        val descLower = contentDescription?.toString()?.trim()?.lowercase().orEmpty()

        if (labelLower == "send" || labelLower == "ok" || labelLower == "reply" ||
            descLower == "send" || descLower == "ok" || descLower == "reply"
        ) {
            return false
        }
        if (idLower.endsWith(":id/button2") || idLower.endsWith(":id/cancel") || idLower == "android:id/button2") {
            return true
        }
        return labelLower in cancelLabels || descLower in cancelLabels
    }
}

sealed class AirtelUssdResult {
    data class Success(
        val storageKey: String,
        val subscriptionId: Int,
        val rawText: String,
        val parsed: ParsedSimBalanceInfo,
        val dismissedCleanly: Boolean
    ) : AirtelUssdResult()

    data class Failure(
        val storageKey: String,
        val reason: String,
        val canceledBySimChange: Boolean = false
    ) : AirtelUssdResult()
}

sealed class AirtelArmOutcome {
    data class Armed(
        val session: AirtelArmedUssdSession,
        val deferred: CompletableDeferred<AirtelUssdResult>
    ) : AirtelArmOutcome()

    data class Busy(
        val activeSession: AirtelArmedUssdSession
    ) : AirtelArmOutcome()
}

data class AirtelArmedUssdSession(
    val token: Long,
    val storageKey: String,
    val subscriptionId: Int,
    val slotIndex: Int,
    val operator: BdSimOperator = BdSimOperator.AIRTEL,
    val armedAtMillis: Long,
    val expiresAtMillis: Long
)

/**
 * Coordinates strictly serialized, one-shot interactive USSD sessions (Airtel `*1#` &
 * Banglalink `*124#`) between [com.clros.ui.DialerViewModel] and [AirtelUssdAccessibilityService].
 *
 * Guarantees:
 * - At most one interactive USSD check can be armed at any instant (safe for dual SIMs).
 * - The Accessibility service returns in O(1) whenever no session is armed.
 * - Live SIM swaps immediately disarm and abort any in-flight session targeting a removed/changed SIM.
 */
object AirtelUssdSessionCoordinator {

    const val DEFAULT_SESSION_TIMEOUT_MS = 18_000L

    private val lock = Any()
    private var nextToken: Long = 1L
    private var activeSession: AirtelArmedUssdSession? = null
    private var activeDeferred: CompletableDeferred<AirtelUssdResult>? = null

    fun armSession(
        storageKey: String,
        subscriptionId: Int,
        slotIndex: Int,
        operator: BdSimOperator = BdSimOperator.AIRTEL,
        timeoutMs: Long = DEFAULT_SESSION_TIMEOUT_MS,
        nowMillis: Long = System.currentTimeMillis()
    ): AirtelArmOutcome {
        synchronized(lock) {
            pruneExpiredLocked(nowMillis)
            val current = activeSession
            if (current != null) {
                return AirtelArmOutcome.Busy(current)
            }
            val token = nextToken++
            val session = AirtelArmedUssdSession(
                token = token,
                storageKey = storageKey,
                subscriptionId = subscriptionId,
                slotIndex = slotIndex,
                operator = operator,
                armedAtMillis = nowMillis,
                expiresAtMillis = nowMillis + timeoutMs.coerceAtLeast(3_000L)
            )
            val deferred = CompletableDeferred<AirtelUssdResult>()
            activeSession = session
            activeDeferred = deferred
            return AirtelArmOutcome.Armed(session, deferred)
        }
    }

    fun activeSessionIfArmed(nowMillis: Long = System.currentTimeMillis()): AirtelArmedUssdSession? {
        synchronized(lock) {
            pruneExpiredLocked(nowMillis)
            return activeSession
        }
    }

    fun completeFromAccessibility(
        token: Long,
        rawText: String,
        parsed: ParsedSimBalanceInfo,
        dismissedCleanly: Boolean
    ): Boolean {
        val deferred: CompletableDeferred<AirtelUssdResult>
        val session: AirtelArmedUssdSession
        synchronized(lock) {
            val current = activeSession ?: return false
            if (current.token != token) return false
            session = current
            deferred = activeDeferred ?: return false
            activeSession = null
            activeDeferred = null
        }
        return deferred.complete(
            AirtelUssdResult.Success(
                storageKey = session.storageKey,
                subscriptionId = session.subscriptionId,
                rawText = rawText,
                parsed = parsed,
                dismissedCleanly = dismissedCleanly
            )
        )
    }

    fun cancelSession(
        token: Long,
        reason: String,
        canceledBySimChange: Boolean = false
    ) {
        val deferred: CompletableDeferred<AirtelUssdResult>?
        val storageKey: String?
        synchronized(lock) {
            val current = activeSession ?: return
            if (current.token != token) return
            storageKey = current.storageKey
            deferred = activeDeferred
            activeSession = null
            activeDeferred = null
        }
        if (deferred != null && storageKey != null) {
            deferred.complete(
                AirtelUssdResult.Failure(
                    storageKey = storageKey,
                    reason = reason,
                    canceledBySimChange = canceledBySimChange
                )
            )
        }
    }

    /**
     * Immediately aborts any armed Airtel session whose SIM was removed or changed carrier
     * during a live SIM hot-swap.
     */
    fun cancelIfSimRemovedOrChanged(
        activeStorageKeys: Set<String>,
        operatorChangedKeys: Set<String>
    ): String? {
        val deferred: CompletableDeferred<AirtelUssdResult>?
        val canceledKey: String?
        synchronized(lock) {
            val current = activeSession ?: return null
            val shouldCancel = current.storageKey !in activeStorageKeys ||
                current.storageKey in operatorChangedKeys
            if (!shouldCancel) return null
            canceledKey = current.storageKey
            deferred = activeDeferred
            activeSession = null
            activeDeferred = null
        }
        if (deferred != null && canceledKey != null) {
            deferred.complete(
                AirtelUssdResult.Failure(
                    storageKey = canceledKey,
                    reason = "SIM changed while checking balance",
                    canceledBySimChange = true
                )
            )
        }
        return canceledKey
    }

    fun cancelAll(reason: String = "Balance check canceled") {
        val deferred: CompletableDeferred<AirtelUssdResult>?
        val storageKey: String?
        synchronized(lock) {
            val current = activeSession ?: return
            storageKey = current.storageKey
            deferred = activeDeferred
            activeSession = null
            activeDeferred = null
        }
        if (deferred != null && storageKey != null) {
            deferred.complete(AirtelUssdResult.Failure(storageKey = storageKey, reason = reason))
        }
    }

    suspend fun awaitResult(
        session: AirtelArmedUssdSession,
        deferred: CompletableDeferred<AirtelUssdResult>,
        timeoutMs: Long = DEFAULT_SESSION_TIMEOUT_MS
    ): AirtelUssdResult {
        val result = withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }
        if (result != null) return result
        val label = "${session.operator.displayName} ${session.operator.balanceUssd}".trim()
        cancelSession(session.token, "$label check timed out")
        return AirtelUssdResult.Failure(
            storageKey = session.storageKey,
            reason = "$label check timed out. Try again."
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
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

    fun createAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun createAppInfoSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Dials an interactive USSD code (e.g., `*1#`) targeted to a specific SIM's [PhoneAccountHandle].
     * On multi-SIM devices, refuses to dial if [TelecomSimInfo.phoneAccountHandle] is missing so
     * two Airtel SIMs can never accidentally cross-dial the wrong line.
     */
    @SuppressLint("MissingPermission")
    fun dialInteractiveUssdForSim(
        context: Context,
        ussdCode: String,
        simInfo: TelecomSimInfo,
        totalActiveSims: Int
    ): Boolean {
        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCallPhone) return false

        val handle = simInfo.phoneAccountHandle
        if (totalActiveSims > 1 && handle == null) {
            SecureLogger.w(
                "AirtelUssd",
                "Refusing ambiguous *1# dial on multi-SIM device without PhoneAccountHandle for SIM ${simInfo.slotIndex}"
            )
            return false
        }

        val uri = Uri.fromParts("tel", ussdCode.trim(), null)
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        if (telecomManager != null) {
            val extras = Bundle().apply {
                if (handle != null) {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            val placed = runCatching {
                telecomManager.placeCall(uri, extras)
                true
            }.getOrDefault(false)
            if (placed) return true
        }

        return runCatching {
            val intent = Intent(Intent.ACTION_CALL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (handle != null) {
                    putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun pruneExpiredLocked(nowMillis: Long) {
        val current = activeSession ?: return
        if (nowMillis > current.expiresAtMillis) {
            val deferred = activeDeferred
            activeSession = null
            activeDeferred = null
            val label = "${current.operator.displayName} ${current.operator.balanceUssd}".trim()
            deferred?.complete(
                AirtelUssdResult.Failure(
                    storageKey = current.storageKey,
                    reason = "$label check timed out"
                )
            )
        }
    }
}

/**
 * Strictly package-scoped, armed-only Accessibility helper that reads Airtel `*1#`
 * interactive USSD balance summaries and immediately taps **Cancel**.
 *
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

        val parsePacks = session.operator == BdSimOperator.AIRTEL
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
