package com.clros.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import com.clros.callerid.CallerIdRepository
import com.clros.callerid.CallerIdUtils
import com.clros.callerid.SpamHandlingMode
import com.clros.data.SecureSessionStore
import com.clros.security.SecureLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android system [CallScreeningService] backing the Default Caller ID & Spam app role
 * (`RoleManager.ROLE_CALL_SCREENING` on Android 10+).
 *
 * Evaluates incoming cellular calls strictly within a short network budget so ringing is never
 * delayed, skips saved device/local contacts, caches Caller ID results in Room, and enforces the
 * user's configured [SpamHandlingMode] (`WARN`, `SILENCE`, or `AUTO_BLOCK`).
 */
class CLrosCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondAllow(callDetails)
            return
        }

        val rawNumber = callDetails.handle?.schemeSpecificPart?.trim().orEmpty()
        if (rawNumber.isBlank()) {
            respondAllow(callDetails)
            return
        }

        serviceScope.launch {
            try {
                val appCtx = applicationContext
                val sessionStore = SecureSessionStore(appCtx)
                val repo = CallerIdRepository.getInstance(appCtx)

                // Always reject numbers explicitly in the user's app blocklist
                if (sessionStore.isNumberBlocked(rawNumber)) {
                    SecureLogger.i(TAG, "CallScreeningService rejecting locally blocked number")
                    respondReject(callDetails, skipCallLog = false)
                    return@launch
                }

                // Never query external Caller ID for saved Contacts
                if (repo.isSavedContact(rawNumber)) {
                    respondAllow(callDetails)
                    return@launch
                }

                val locallyMarkedSpam = sessionStore.isNumberMarkedSpam(rawNumber)
                val cachedEntry = repo.findCachedSync(rawNumber)?.takeIf { it.isFresh() }
                    ?: withTimeoutOrNull(SCREENING_LOOKUP_TIMEOUT_MS) {
                        repo.lookupForCall(
                            rawHandle = rawNumber,
                            fastScreeningBudget = true,
                            skipSavedContacts = true
                        )
                    }
                    ?: repo.findCachedSync(rawNumber)

                val isSpam = locallyMarkedSpam || (cachedEntry?.isSpam == true)
                val mode = repo.getSpamHandlingMode()

                when {
                    isSpam && mode == SpamHandlingMode.AUTO_BLOCK -> {
                        SecureLogger.i(TAG, "Auto-blocking confirmed spam call via CallScreeningService")
                        respondReject(callDetails, skipCallLog = false)
                    }
                    isSpam && mode == SpamHandlingMode.SILENCE -> {
                        SecureLogger.i(TAG, "Silencing confirmed spam call via CallScreeningService")
                        val response = CallResponse.Builder()
                            .setDisallowCall(false)
                            .setRejectCall(false)
                            .setSilenceCall(true)
                            .setSkipCallLog(false)
                            .setSkipNotification(false)
                            .build()
                        respondToCall(callDetails, response)
                    }
                    else -> {
                        respondAllow(callDetails)
                    }
                }
            } catch (err: Throwable) {
                SecureLogger.w(TAG, "CallScreeningService fallback to allow: ${err.message}")
                respondAllow(callDetails)
            }
        }
    }

    private fun respondAllow(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        runCatching { respondToCall(callDetails, response) }
    }

    private fun respondReject(callDetails: Call.Details, skipCallLog: Boolean) {
        val response = CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSkipCallLog(skipCallLog)
            .setSkipNotification(false)
            .build()
        runCatching { respondToCall(callDetails, response) }
    }

    companion object {
        private const val TAG = "CLrosCallScreening"
        private const val SCREENING_LOOKUP_TIMEOUT_MS = 2_400L

        /** Pure decision helper for unit-testing spam screening policy. */
        internal fun decideScreeningAction(
            isBlocked: Boolean,
            isSavedContact: Boolean,
            isSpam: Boolean,
            mode: SpamHandlingMode
        ): ScreeningDecision {
            if (isBlocked) return ScreeningDecision.BLOCK
            if (isSavedContact) return ScreeningDecision.ALLOW
            if (!isSpam) return ScreeningDecision.ALLOW
            return when (mode) {
                SpamHandlingMode.WARN -> ScreeningDecision.ALLOW
                SpamHandlingMode.SILENCE -> ScreeningDecision.SILENCE
                SpamHandlingMode.AUTO_BLOCK -> ScreeningDecision.BLOCK
            }
        }

        enum class ScreeningDecision {
            ALLOW,
            SILENCE,
            BLOCK
        }
    }
}
