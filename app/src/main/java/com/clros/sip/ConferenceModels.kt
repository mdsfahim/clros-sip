package com.clros.sip

import com.clros.data.BangladeshNumberUtils

/**
 * Represents a single remote caller participating in or paired alongside an active SIM or SIP call.
 */
data class ConferenceParticipant(
    val id: String,
    val number: String,
    val displayName: String = "",
    val photoUri: String? = null,
    val isOnHold: Boolean = false,
    val isRingingOrDialing: Boolean = false,
    val isInConference: Boolean = false,
    val canSeparate: Boolean = false,
    val canDisconnect: Boolean = true
) {
    val title: String
        get() = displayName.ifBlank { number.ifBlank { "Unknown" } }

    val statusLabel: String
        get() = when {
            isRingingOrDialing -> "Calling…"
            isOnHold -> "On hold"
            isInConference -> "In conference"
            else -> "Connected"
        }
}

/**
 * Multi-call & conference UI state attached to [CallUiState] for both SIM Telecom and SIP Linphone calls.
 */
data class CallConferenceState(
    val isConferenceActive: Boolean = false,
    val participants: List<ConferenceParticipant> = emptyList(),
    val secondaryCallNumber: String = "",
    val secondaryCallName: String = "",
    val secondaryCallStatus: String = "",
    val hasSecondaryCall: Boolean = false,
    val isSecondaryRingingOrDialing: Boolean = false,
    val canAddCall: Boolean = false,
    val canMerge: Boolean = false,
    val canSwap: Boolean = false,
    val canManageParticipants: Boolean = false,
    val carrierMergeUnsupported: Boolean = false
) {
    val participantCount: Int
        get() = participants.size

    val secondaryCallTitle: String
        get() = secondaryCallName.ifBlank { secondaryCallNumber.ifBlank { "On hold" } }

    val summaryNames: String
        get() = participants
            .map { it.title }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
}

/**
 * Outcome of validating a conference action before invoking Telecom or Linphone APIs.
 */
sealed interface ConferenceActionCheck {
    data object Allowed : ConferenceActionCheck
    data class Blocked(val reason: String) : ConferenceActionCheck
}

/**
 * Pure validation rules and user-facing error messages for SIM-only and SIP-only conference calls.
 * Strictly forbids mixing SIM and SIP calls into one conference.
 */
object CallConferencePolicy {

    const val MAX_SIM_CONFERENCE_PARTICIPANTS = 5
    const val MAX_SIP_CONFERENCE_PARTICIPANTS = 6

    fun maxParticipantsFor(isSimCall: Boolean): Int =
        if (isSimCall) MAX_SIM_CONFERENCE_PARTICIPANTS else MAX_SIP_CONFERENCE_PARTICIPANTS

    fun validateAddCall(
        isSimCall: Boolean,
        hasOtherTransportActive: Boolean,
        currentPhase: CallPhase,
        hasIncomingWaitingCall: Boolean,
        existingParticipantNumbers: Collection<String>,
        targetNumber: String
    ): ConferenceActionCheck {
        if (hasOtherTransportActive) {
            return ConferenceActionCheck.Blocked(
                "SIM and SIP calls cannot be merged into one conference"
            )
        }
        val cleaned = targetNumber.trim().replace(" ", "")
        if (cleaned.isEmpty() || !cleaned.any { it.isDigit() || it.isLetter() }) {
            return ConferenceActionCheck.Blocked("Enter a valid number to add")
        }
        if (hasIncomingWaitingCall || currentPhase == CallPhase.INCOMING_RINGING) {
            return ConferenceActionCheck.Blocked("Answer or decline the incoming call first")
        }
        if (currentPhase == CallPhase.IDLE) {
            return ConferenceActionCheck.Blocked("Start a call before adding another caller")
        }
        if (currentPhase == CallPhase.OUTGOING_CALLING) {
            return ConferenceActionCheck.Blocked(
                "Wait for the current call to connect before adding another call"
            )
        }
        val maxAllowed = maxParticipantsFor(isSimCall)
        if (existingParticipantNumbers.size >= maxAllowed) {
            return ConferenceActionCheck.Blocked(
                "Maximum conference limit ($maxAllowed callers) reached"
            )
        }
        val targetCanonical = normalizeComparisonKey(cleaned)
        if (targetCanonical.isNotEmpty() &&
            existingParticipantNumbers.any { normalizeComparisonKey(it) == targetCanonical }
        ) {
            return ConferenceActionCheck.Blocked("This caller is already on the call")
        }
        return ConferenceActionCheck.Allowed
    }

    fun validateMergeCalls(
        isSimCall: Boolean,
        totalCallLegs: Int,
        hasUnansweredSecondaryCall: Boolean,
        carrierSupportsMerge: Boolean
    ): ConferenceActionCheck {
        if (totalCallLegs < 2) {
            return ConferenceActionCheck.Blocked(
                "Add and connect a second call before merging into a conference"
            )
        }
        if (hasUnansweredSecondaryCall) {
            return ConferenceActionCheck.Blocked(
                "Wait for the second call to answer before merging"
            )
        }
        if (isSimCall && !carrierSupportsMerge) {
            return ConferenceActionCheck.Blocked(
                "Your mobile carrier does not support conference calling on this line"
            )
        }
        return ConferenceActionCheck.Allowed
    }

    fun validateSwapCalls(
        hasSecondaryCall: Boolean,
        isSecondaryRingingOrDialing: Boolean
    ): ConferenceActionCheck {
        if (!hasSecondaryCall) {
            return ConferenceActionCheck.Blocked("No second call available to swap")
        }
        if (isSecondaryRingingOrDialing) {
            return ConferenceActionCheck.Blocked("Wait for the outgoing call to connect before swapping")
        }
        return ConferenceActionCheck.Allowed
    }

    fun validateSeparateParticipant(
        isSimCall: Boolean,
        participantFound: Boolean,
        canSeparate: Boolean
    ): ConferenceActionCheck {
        if (!participantFound) {
            return ConferenceActionCheck.Blocked("Participant is no longer in the conference")
        }
        if (!canSeparate) {
            return ConferenceActionCheck.Blocked(
                if (isSimCall) {
                    "Your mobile carrier does not allow separating callers from this conference"
                } else {
                    "Unable to separate this participant right now"
                }
            )
        }
        return ConferenceActionCheck.Allowed
    }

    private fun normalizeComparisonKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutScheme = trimmed
            .removePrefix("sip:")
            .removePrefix("SIP:")
            .substringBefore('@')
            .trim()
        val bdCanonical = BangladeshNumberUtils.canonicalKey(withoutScheme)
        return bdCanonical.ifEmpty { withoutScheme.lowercase() }
    }
}
