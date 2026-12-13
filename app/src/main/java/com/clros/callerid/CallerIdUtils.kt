package com.clros.callerid

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat
import com.clros.data.BangladeshNumberUtils
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.GZIPInputStream

object CallerIdUtils {

    private val dialingCodeByIso: Map<String, Int> = CALLER_ID_COUNTRY_PRESETS.associate {
        it.iso.uppercase(Locale.US) to it.dialingCode
    }

    /**
     * Extracts a dialable phone number from cellular numbers or SIP URIs such as
     * "sip:+8801712345678@sip.example.com" -> "+8801712345678".
     */
    fun extractNumberFromSipOrSim(rawHandle: String?): String {
        if (rawHandle.isNullOrBlank()) return ""
        var cleaned = rawHandle.trim()
        val lower = cleaned.lowercase(Locale.US)
        cleaned = when {
            lower.startsWith("sips:") -> cleaned.substring(5)
            lower.startsWith("sip:") -> cleaned.substring(4)
            lower.startsWith("tel:") -> cleaned.substring(4)
            else -> cleaned
        }
        val atIdx = cleaned.indexOf('@')
        if (atIdx >= 0) {
            cleaned = cleaned.substring(0, atIdx)
        }
        val semiIdx = cleaned.indexOf(';')
        if (semiIdx >= 0) {
            cleaned = cleaned.substring(0, semiIdx)
        }
        val stripped = cleaned.replace(Regex("[^+\\d]"), "")
        if (stripped.startsWith("00") && stripped.length > 7) {
            return "+" + stripped.substring(2)
        }
        return stripped
    }

    /**
     * Normalizes a national/local number for OTP onboarding submission
     * (strips non-digits and leading '0' when length > 7).
     */
    fun normalizeNumberForOtp(rawInput: String): String {
        var digits = rawInput.replace(Regex("\\D"), "")
        if (digits.startsWith("0") && digits.length > 7) {
            digits = digits.substring(1)
        }
        return digits
    }

    /**
     * Computes a stable canonical key for Room storage and O(1) cache lookup so
     * "01712345678", "8801712345678", "+8801712345678", and SIP URIs converge onto one key.
     */
    fun canonicalKey(rawHandle: String?, defaultRegionIso: String = "BD"): String {
        val extracted = extractNumberFromSipOrSim(rawHandle)
        if (extracted.isBlank()) {
            return rawHandle.orEmpty().trim().lowercase(Locale.US)
        }
        val region = defaultRegionIso.trim().uppercase(Locale.US).ifBlank { "BD" }
        val digits = extracted.filter { it.isDigit() }

        // Deterministic Bangladesh E.164 handling (covers JVM tests & local numbers cleanly)
        if (region == "BD") {
            when {
                digits.length == 11 && digits.startsWith("0") -> return "+880${digits.substring(1)}"
                digits.length == 13 && digits.startsWith("880") -> return "+$digits"
                digits.length == 10 && (digits.startsWith("1") || digits.startsWith("96")) -> return "+880$digits"
            }
        }

        // Android framework E.164 formatter (zero external dependency)
        val frameworkE164 = runCatching {
            PhoneNumberUtils.formatNumberToE164(extracted, region)
        }.getOrNull()
        if (!frameworkE164.isNullOrBlank()) return frameworkE164

        // Fallback deterministic E.164 using known dialing codes
        val presetDialCode = dialingCodeByIso[region]
        if (extracted.startsWith("+") && digits.length in 7..15) {
            return "+$digits"
        }
        if (presetDialCode != null && digits.length in 7..15) {
            val codeStr = presetDialCode.toString()
            if (digits.startsWith(codeStr) && digits.length > codeStr.length + 5) {
                return "+$digits"
            }
            val national = if (digits.startsWith("0") && digits.length > 7) digits.substring(1) else digits
            if ((codeStr.length + national.length) in 7..15) {
                return "+$codeStr$national"
            }
        }

        return when {
            extracted.startsWith("+") && digits.length >= 7 -> "+$digits"
            digits.length >= 7 -> "digits:$digits"
            else -> extracted
        }
    }

    /**
     * Returns all candidate lookup keys (E.164, raw extracted, digits, and 10-digit suffix)
     * so cache hits match reliably despite country-code or SIP URI formatting differences.
     */
    fun lookupCandidateKeys(rawHandle: String?, defaultRegionIso: String = "BD"): List<String> {
        val extracted = extractNumberFromSipOrSim(rawHandle)
        if (extracted.isBlank()) return emptyList()
        val keys = LinkedHashSet<String>()
        keys.add(canonicalKey(extracted, defaultRegionIso))
        val bdKey = BangladeshNumberUtils.canonicalKey(extracted)
        if (bdKey.isNotBlank()) {
            keys.add("bd:$bdKey")
        }
        val digits = extracted.filter { it.isDigit() }
        if (digits.isNotBlank()) {
            keys.add(extracted)
            keys.add("digits:$digits")
            if (digits.length >= 10) {
                keys.add("d10:${digits.takeLast(10)}")
            }
            if (digits.length in 7..9) {
                keys.add("d:$digits")
            }
        }
        return keys.toList()
    }

    fun isLookupablePhoneNumber(rawHandle: String?): Boolean {
        val extracted = extractNumberFromSipOrSim(rawHandle)
        val digits = extracted.filter { it.isDigit() }
        return digits.length in 7..15
    }

    fun isValidOtp(otp: String?): Boolean {
        val trimmed = otp?.trim().orEmpty()
        return trimmed.length in 4..10 && trimmed.all { it.isDigit() }
    }

    fun getCountryNameByIso(isoCode: String): String {
        val trimmed = isoCode.trim().uppercase(Locale.US)
        if (trimmed.isBlank()) return ""
        return runCatching {
            Locale.Builder().setRegion(trimmed).build().getDisplayCountry(Locale.ENGLISH)
        }.getOrDefault("").ifBlank { trimmed }
    }

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "clros_android_device" }
    }

    fun isGzipEncoded(bytes: ByteArray?): Boolean {
        return bytes != null && bytes.size > 1 &&
            bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    }

    fun decompressGzip(compressed: ByteArray): String {
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gis ->
            return gis.readBytes().toString(StandardCharsets.UTF_8)
        }
    }

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    /**
     * Checks Android device Contacts via PhoneLookup (when READ_CONTACTS is granted).
     * Returns the saved contact's display name or null if not found.
     */
    fun lookupDeviceContactName(context: Context, rawHandle: String?): String? {
        val extracted = extractNumberFromSipOrSim(rawHandle)
        if (extracted.isBlank()) return null
        val granted = ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        return runCatching {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(extracted)
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun formatSpamSubtitle(spamType: String, spamScore: Int): String {
        val cleanType = spamType.trim()
            .replace('_', ' ')
            .lowercase(Locale.US)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        return when {
            cleanType.isNotEmpty() && spamScore > 0 -> "$cleanType • $spamScore reports"
            spamScore > 0 -> "$spamScore spam reports"
            cleanType.isNotEmpty() -> cleanType
            else -> "Reported spam"
        }
    }
}
