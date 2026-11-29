package com.example.security

import android.util.Log
import com.example.BuildConfig

/**
 * Centralized redacted logger for CLros Phone monitors, SIP telemetry, and billing checkups.
 *
 * - Strips bearer tokens, passwords, and long phone numbers before writing to logcat.
 * - Suppresses debug and info messages in release builds to avoid leaking call/monitor state.
 */
object SecureLogger {

    private val bearerRegex = Regex("Bearer\\s+[A-Za-z0-9._\\-+/=]+", RegexOption.IGNORE_CASE)
    private val secretKeyRegex = Regex(
        """("(?:password|token|authorization|secret|balance)"\s*:\s*)("[^"]*"|[0-9.\-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val phoneDigitsRegex = Regex("""(?<!\d)\+?\d{7,15}(?!\d)""")

    fun sanitize(message: String): String {
        if (message.isEmpty()) return message
        var out = bearerRegex.replace(message, "Bearer <redacted>")
        out = secretKeyRegex.replace(out, "$1\"<redacted>\"")
        out = phoneDigitsRegex.replace(out) { match ->
            AppCryptoVault.redactPhoneOrUser(match.value)
        }
        return out
    }

    fun d(tag: String, message: String) {
        if (!BuildConfig.DEBUG) return
        runCatching { Log.d(tag, sanitize(message)) }
    }

    fun i(tag: String, message: String) {
        if (!BuildConfig.DEBUG) return
        runCatching { Log.i(tag, sanitize(message)) }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val safe = sanitize(message)
        runCatching {
            if (throwable != null && BuildConfig.DEBUG) {
                Log.w(tag, safe, throwable)
            } else if (throwable != null) {
                Log.w(tag, "$safe (${throwable.javaClass.simpleName})")
            } else {
                Log.w(tag, safe)
            }
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val safe = sanitize(message)
        runCatching {
            if (throwable != null && BuildConfig.DEBUG) {
                Log.e(tag, safe, throwable)
            } else if (throwable != null) {
                Log.e(tag, "$safe (${throwable.javaClass.simpleName})")
            } else {
                Log.e(tag, safe)
            }
        }
    }
}
