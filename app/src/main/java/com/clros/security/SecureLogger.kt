package com.clros.security

import android.util.Log
import com.clros.BuildConfig
import com.clros.diagnostics.DiagnosticErrorLogger

/**
 * Centralized redacted logger for CLros Phone monitors, SIP telemetry, and billing checkups.
 *
 * - Strips bearer tokens, passwords, SIP usernames, and phone numbers before writing to logcat
 *   or to the local problem-only diagnostic error log.
 * - Suppresses debug and info messages in release builds and never records them in error logs.
 */
object SecureLogger {

    fun sanitize(message: String): String {
        if (message.isEmpty()) return message
        return DiagnosticErrorLogger.sanitizeText(message)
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
        DiagnosticErrorLogger.recordWarning(tag, safe, throwable)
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
        DiagnosticErrorLogger.recordError(tag, safe, throwable)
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
