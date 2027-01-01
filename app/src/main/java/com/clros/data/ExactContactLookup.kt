package com.clros.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * Saved device contact identity resolved strictly by exact digit sequence matching.
 */
data class ResolvedContact(
    val displayName: String,
    val photoUri: String? = null
)

/**
 * Shared process-wide Contacts lookup and header-sanitization helpers used by both incoming SIP
 * and SIM calls, floating overlays, notifications, and foreground dialer lookups.
 *
 * Matching rules:
 * - Strips SIP URI wrappers (`sip:`, `sips:`, `tel:`, `@domain`, `;params`) and formatting
 *   punctuation (spaces, hyphens, parentheses).
 * - Requires exact digit equality (`incomingDigits == savedDigits`), except complete Bangladesh
 *   mobile (`01XXXXXXXXX`) and IPTSP (`096XXXXXXXX`) numbers match their canonical `+880`, `880`,
 *   and `00880` equivalents (11-digit local, 13-digit `880`/`+880`, 15-digit `00880`).
 */
object ExactContactLookup {

    /**
     * Extracts the bare user/number segment from a phone string or SIP URI before digit extraction.
     */
    fun extractComparableNumber(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val withoutScheme = trimmed
            .removePrefix("sip:")
            .removePrefix("SIP:")
            .removePrefix("sips:")
            .removePrefix("SIPS:")
            .removePrefix("tel:")
            .removePrefix("TEL:")
        val beforeAt = withoutScheme.substringBefore('@')
        return beforeAt.substringBefore(';').trim()
    }

    /**
     * Returns only the ASCII digits from the comparable number segment (no prefix rewriting).
     */
    fun normalizeExactDigits(raw: String?): String {
        val comparable = extractComparableNumber(raw)
        if (comparable.isEmpty()) return ""
        return buildString(comparable.length) {
            for (ch in comparable) {
                if (ch in '0'..'9') append(ch)
            }
        }
    }

    /**
     * Normalizes complete Bangladesh `01…` and `096…` numbers (`0…` 11-digit local,
     * `+880…`/`880…` 13-digit, `00880…` 15-digit) to their canonical 11-digit local form so
     * country-code variants match saved local contacts cleanly. All incomplete, over-length, and
     * non-Bangladesh numbers remain strictly unchanged exact digit sequences.
     */
    fun canonicalComparisonKey(raw: String?): String {
        val comparable = extractComparableNumber(raw)
        if (comparable.isEmpty()) return ""
        val hasLeadingPlus = comparable.startsWith("+")
        val digits = buildString(comparable.length) {
            for (ch in comparable) {
                if (ch in '0'..'9') append(ch)
            }
        }
        if (digits.isEmpty()) return ""
        val bdLocal = when {
            !hasLeadingPlus && digits.startsWith("00880") && digits.length == 15 ->
                "0" + digits.drop(5)
            digits.startsWith("880") && digits.length == 13 ->
                "0" + digits.drop(3)
            !hasLeadingPlus && digits.startsWith("0") && digits.length == 11 ->
                digits
            else -> null
        }
        return if (bdLocal != null && (bdLocal.startsWith("01") || bdLocal.startsWith("096"))) {
            bdLocal
        } else {
            digits
        }
    }

    /**
     * Returns `true` iff both inputs contain digits and match either exactly or as equivalent
     * complete Bangladesh `01…` / `096…` (`+880` / `880` / `00880`) numbers.
     */
    fun exactDigitsMatch(a: String?, b: String?): Boolean {
        val aKey = canonicalComparisonKey(a)
        if (aKey.isEmpty()) return false
        val bKey = canonicalComparisonKey(b)
        return bKey.isNotEmpty() && aKey == bKey
    }

    /**
     * Cleans a raw SIP `From:` display name or carrier CNAP `callerDisplayName`.
     *
     * Returns `null` when the header is blank, repeats the caller's number, or consists solely of
     * phone-number formatting characters (digits, `+`, spaces, hyphens, parentheses), preventing
     * numeric headers from masking saved contact names or displaying redundant Caller ID pills.
     */
    fun sanitizeCallerHeaderName(rawHeaderName: String?, remoteNumber: String?): String? {
        val cleaned = rawHeaderName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val remoteTrimmed = remoteNumber?.trim().orEmpty()
        if (remoteTrimmed.isNotEmpty() && cleaned.equals(remoteTrimmed, ignoreCase = true)) {
            return null
        }
        val comparableRemote = extractComparableNumber(remoteTrimmed)
        if (comparableRemote.isNotEmpty() && cleaned.equals(comparableRemote, ignoreCase = true)) {
            return null
        }
        if (exactDigitsMatch(cleaned, remoteTrimmed)) {
            return null
        }
        val looksLikePhoneNumberOnly = cleaned.any { it in '0'..'9' } &&
            cleaned.all { it in '0'..'9' || it == '+' || it == '-' || it == ' ' || it == '(' || it == ')' || it == '.' }
        if (looksLikePhoneNumberOnly) {
            return null
        }
        return cleaned
    }

    /**
     * Resolves the secondary Caller ID label shown alongside a saved contact name.
     *
     * Returns a non-blank label only when the primary title is a saved contact (not itself a
     * Caller ID fallback), the candidate differs from the saved contact name, and the candidate
     * is not merely the caller's phone digits.
     */
    fun resolveSecondaryCallerIdName(
        savedContactName: String,
        isCallerIdPrimary: Boolean,
        candidateCallerIdName: String,
        remoteNumber: String
    ): String {
        if (isCallerIdPrimary || savedContactName.isBlank()) return ""
        val sanitized = sanitizeCallerHeaderName(candidateCallerIdName, remoteNumber) ?: return ""
        if (sanitized.equals(savedContactName.trim(), ignoreCase = true)) return ""
        return sanitized
    }

    /**
     * Resolves a saved device contact directly from [ContactsContract] using exact digit matching.
     *
     * Fast path queries [ContactsContract.PhoneLookup.CONTENT_FILTER_URI] (indexed SQLite lookup)
     * and strictly verifies `exactDigitsMatch(savedNumber, targetDigits)` on every returned row
     * to reject Android's fuzzy suffix/country-code matches. Falls back to scanning phone rows
     * only when `PhoneLookup` returns no exact match for unusual formatting.
     */
    fun findContactByExactDigits(context: Context, rawNumber: String): ResolvedContact? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val targetDigits = normalizeExactDigits(rawNumber)
        if (targetDigits.isEmpty()) return null

        val resolver = context.contentResolver
        val comparableQuery = extractComparableNumber(rawNumber).ifBlank { targetDigits }

        // 1. Indexed fast path via PhoneLookup with strict exact-digit verification per row
        val phoneLookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(comparableQuery)
        )
        val fastMatch = runCatching {
            resolver.query(
                phoneLookupUri,
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.NUMBER,
                    ContactsContract.PhoneLookup.PHOTO_URI
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.PHOTO_URI)
                while (cursor.moveToNext()) {
                    val savedNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (exactDigitsMatch(savedNum, rawNumber)) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                        if (name.isNotEmpty()) {
                            val photo = if (photoIdx >= 0) cursor.getString(photoIdx)?.takeIf { it.isNotBlank() } else null
                            return@use ResolvedContact(displayName = name, photoUri = photo)
                        }
                    }
                }
                null
            }
        }.getOrNull()
        if (fastMatch != null) return fastMatch

        // 2. Fallback scan against Phone.CONTENT_URI for formatting edge cases missed by PhoneLookup
        return runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                while (cursor.moveToNext()) {
                    val savedNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (exactDigitsMatch(savedNum, rawNumber)) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                        if (name.isNotEmpty()) {
                            val photo = if (photoIdx >= 0) cursor.getString(photoIdx)?.takeIf { it.isNotBlank() } else null
                            return@use ResolvedContact(displayName = name, photoUri = photo)
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }
}
