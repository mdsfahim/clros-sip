package com.clros.diagnostics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.clros.BuildConfig
import com.clros.data.SecureSessionStore
import com.clros.security.AppCryptoVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class DiagnosticLogSeverity(val label: String) {
    CRASH("CRASH"),
    ERROR("ERROR"),
    WARN("WARN")
}

data class DiagnosticLogEntry(
    val id: String,
    val timestampMillis: Long,
    val severity: DiagnosticLogSeverity,
    val tag: String,
    val message: String,
    val stackTrace: String = ""
)

/**
 * Problem-only local diagnostic error and crash logger.
 *
 * - Captures ONLY warnings, runtime errors, call/registration failures, and uncaught crashes.
 *   Routine or successful operations are never recorded.
 * - Automatically masks phone numbers, SIP usernames/URIs, bearer tokens, passwords, and secrets
 *   before writing to disk and before exporting `.txt` reports.
 * - Uses synchronized append-only local storage in app-private filesDir so fatal crashes flush
 *   synchronously inside the process-wide [Thread.UncaughtExceptionHandler] without relying on
 *   coroutines or SQLite.
 */
object DiagnosticErrorLogger {

    private const val LOG_DIR_NAME = "diagnostic_logs"
    private const val LOG_FILE_NAME = "error_logs.jsonl"
    private const val MAX_ENTRIES = 250
    private const val MAX_MESSAGE_CHARS = 1000
    private const val MAX_STACK_LINES = 40
    private const val MAX_STACK_CHARS = 4000

    private val fileLock = Any()
    private val crashHandlerInstalled = AtomicBoolean(false)
    private val handlingUncaughtCrash = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var customLogFileForTest: File? = null

    @Volatile
    private var previousCrashHandler: Thread.UncaughtExceptionHandler? = null

    private val _isEnabled = MutableStateFlow(true)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

    @Volatile
    private var extraSecretsForTest: List<String> = emptyList()

    private const val TRUECALLER_SECRET_PLACEHOLDER = "your_truecaller_client_secret_here"

    private val runtimeSecretLiterals: List<String> by lazy {
        buildList {
            val rawTruecaller = runCatching { BuildConfig.TRUECALLER_CLIENT_SECRET }.getOrDefault("")
            val cleaned = rawTruecaller
                .replace("\r", "")
                .replace("\n", "")
                .trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
                .trim()
            if (cleaned.length >= 6 && !cleaned.equals(TRUECALLER_SECRET_PLACEHOLDER, ignoreCase = true)) {
                add(cleaned)
                val rawTrimmed = rawTruecaller.trim()
                if (rawTrimmed.length >= 6 && rawTrimmed != cleaned) {
                    add(rawTrimmed)
                }
            }
        }
    }

    // Privacy redaction patterns
    private val bearerRegex = Regex("Bearer\\s+[A-Za-z0-9._\\-+/=]+", RegexOption.IGNORE_CASE)
    private val secretKeyRegex = Regex(
        """("(?:password|passwd|pass|token|access_?token|refresh_?token|authorization|secret|client_?secret|installation_?id|request_?id|session_?cookie|balance|cookie|api_?key|otp|pin)"\s*:\s*)("[^"]*"|[0-9.\-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val kvSecretRegex = Regex(
        """\b(password|passwd|token|access_?token|refresh_?token|authorization|secret|client_?secret|installation_?id|request_?id|session_?cookie|api_?key|cookie)\s*=\s*[^\s,;]+""",
        RegexOption.IGNORE_CASE
    )
    private val headerSecretRegex = Regex(
        """\b(client_?secret|x-api-key|api-key|cookie|set-cookie|installation_?id|request_?id)\s*:\s*[^\s,;"]+""",
        RegexOption.IGNORE_CASE
    )
    private val authHeaderNonBearerRegex = Regex(
        """\b(authorization)\s*:\s*(?:(?:Basic|Digest|Token)\s+[^\s,;"]+|(?!Bearer\b)[^\s,;"]+)""",
        RegexOption.IGNORE_CASE
    )
    private val sipUriRegex = Regex(
        """\b(sips?:)([^@\s;:,>"'()]+)(@[^\s;:,>"'()]+)""",
        RegexOption.IGNORE_CASE
    )
    private val userAtHostRegex = Regex(
        """(?<![A-Za-z0-9._%+\-])([A-Za-z0-9._%+\-]{3,40})(@[A-Za-z0-9.\-]+\.[A-Za-z]{2,})"""
    )
    private val formattedPhoneRegex = Regex(
        """(?<!\d)\+?\d[\d\-\s()]{5,18}\d(?!\d)"""
    )
    private val plainDigitsRegex = Regex("""(?<!\d)\+?\d{7,15}(?!\d)""")

    fun init(context: Context, enabled: Boolean) {
        appContext = context.applicationContext
        _isEnabled.value = enabled
        reloadFromDisk()
    }

    fun setEnabled(context: Context?, enabled: Boolean) {
        _isEnabled.value = enabled
        if (context != null) {
            appContext = context.applicationContext
            runCatching {
                SecureSessionStore(context.applicationContext).setDiagnosticLoggingEnabled(enabled)
            }
        }
    }

    fun installCrashHandler() {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val existing = Thread.getDefaultUncaughtExceptionHandler()
        previousCrashHandler = existing
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingUncaughtCrash.compareAndSet(false, true)) {
                try {
                    if (_isEnabled.value) {
                        val threadName = thread.name.ifBlank { "unknown" }
                        val summary = "Uncaught crash on thread [$threadName]: " +
                            (throwable.message?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName)
                        recordInternal(
                            severity = DiagnosticLogSeverity.CRASH,
                            tag = "CrashHandler",
                            message = summary,
                            throwable = throwable
                        )
                    }
                } catch (_: Throwable) {
                    // Never interfere with system crash propagation
                } finally {
                    handlingUncaughtCrash.set(false)
                }
            }
            existing?.uncaughtException(thread, throwable)
        }
    }

    fun recordWarning(tag: String, message: String, throwable: Throwable? = null) {
        if (!_isEnabled.value) return
        recordInternal(
            severity = DiagnosticLogSeverity.WARN,
            tag = tag,
            message = message,
            throwable = throwable
        )
    }

    fun recordError(tag: String, message: String, throwable: Throwable? = null) {
        if (!_isEnabled.value) return
        recordInternal(
            severity = DiagnosticLogSeverity.ERROR,
            tag = tag,
            message = message,
            throwable = throwable
        )
    }

    fun recordCrash(tag: String, message: String, throwable: Throwable) {
        if (!_isEnabled.value) return
        recordInternal(
            severity = DiagnosticLogSeverity.CRASH,
            tag = tag,
            message = message,
            throwable = throwable
        )
    }

    fun clearLogs() {
        synchronized(fileLock) {
            val file = resolveLogFile()
            if (file != null && file.exists()) {
                runCatching { file.writeText("", Charsets.UTF_8) }
            }
            _entries.value = emptyList()
        }
    }

    fun reloadFromDisk() {
        synchronized(fileLock) {
            val file = resolveLogFile() ?: return
            if (!file.exists()) {
                _entries.value = emptyList()
                return
            }
            val parsed = runCatching {
                file.readLines(Charsets.UTF_8)
                    .mapNotNull { line -> parseLine(line) }
                    .takeLast(MAX_ENTRIES)
                    .reversed()
            }.getOrDefault(emptyList())
            _entries.value = parsed
        }
    }

    /**
     * Masks phone numbers, SIP usernames/URIs, emails/auth IDs, bearer tokens, passwords,
     * and secrets so diagnostic logs can be shared safely.
     */
    fun sanitizeText(raw: String): String {
        if (raw.isEmpty()) return raw
        var out = raw
        // Defense-in-depth: scrub exact runtime build secret literals first so even unexpected
        // framework or HTTP header exceptions can never write them to logs.
        val secretsToScrub = if (extraSecretsForTest.isEmpty()) {
            runtimeSecretLiterals
        } else {
            runtimeSecretLiterals + extraSecretsForTest
        }
        for (secret in secretsToScrub) {
            if (secret.length >= 6 && out.contains(secret)) {
                out = out.replace(secret, "<redacted>")
            }
        }
        out = bearerRegex.replace(out, "Bearer <redacted>")
        out = secretKeyRegex.replace(out, "$1\"<redacted>\"")
        out = kvSecretRegex.replace(out) { m -> "${m.groupValues[1]}=<redacted>" }
        out = headerSecretRegex.replace(out) { m -> "${m.groupValues[1]}: <redacted>" }
        out = authHeaderNonBearerRegex.replace(out) { m -> "${m.groupValues[1]}: <redacted>" }
        out = sipUriRegex.replace(out) { m ->
            val scheme = m.groupValues[1]
            val user = m.groupValues[2]
            val host = m.groupValues[3]
            "$scheme${AppCryptoVault.redactPhoneOrUser(user)}$host"
        }
        out = userAtHostRegex.replace(out) { m ->
            val user = m.groupValues[1]
            val host = m.groupValues[2]
            "${AppCryptoVault.redactPhoneOrUser(user)}$host"
        }
        out = formattedPhoneRegex.replace(out) { m ->
            val value = m.value
            val digitsOnly = value.filter { it.isDigit() }
            if (digitsOnly.length in 7..15 && !looksLikeDateOrTimestamp(value)) {
                AppCryptoVault.redactPhoneOrUser(if (value.startsWith("+")) "+$digitsOnly" else digitsOnly)
            } else {
                value
            }
        }
        out = plainDigitsRegex.replace(out) { m ->
            AppCryptoVault.redactPhoneOrUser(m.value)
        }
        return out
    }

    fun buildPlainTextReport(context: Context): String {
        val currentEntries = _entries.value
        val now = System.currentTimeMillis()
        val callingMode = runCatching {
            SecureSessionStore(context.applicationContext).getCallingMode().name
        }.getOrDefault("UNKNOWN")
        val crashCount = currentEntries.count { it.severity == DiagnosticLogSeverity.CRASH }
        val errorCount = currentEntries.count { it.severity == DiagnosticLogSeverity.ERROR }
        val warnCount = currentEntries.count { it.severity == DiagnosticLogSeverity.WARN }

        return buildString {
            appendLine("============================================================")
            appendLine("CLros Phone - Diagnostic Error & Crash Log")
            appendLine("============================================================")
            appendLine("App Version   : ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Build Type    : ${if (BuildConfig.DEBUG) "debug" else "release"}")
            appendLine("Exported At   : ${formatTimestampUtc(now)}")
            appendLine("Device        : ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Calling Mode  : $callingMode")
            appendLine("Privacy       : Phone numbers, SIP usernames, and credentials are masked.")
            appendLine("Summary       : ${currentEntries.size} issue(s) — $crashCount crash(es), $errorCount error(s), $warnCount warning(s)")
            appendLine("============================================================")
            appendLine()
            if (currentEntries.isEmpty()) {
                appendLine("No errors, warnings, or crashes recorded.")
            } else {
                currentEntries.forEachIndexed { idx, entry ->
                    appendLine("#${idx + 1} [${formatTimestampUtc(entry.timestampMillis)}] [${entry.severity.label}] [${entry.tag}]")
                    appendLine("Message: ${entry.message}")
                    if (entry.stackTrace.isNotBlank()) {
                        appendLine("Stack Trace:")
                        entry.stackTrace.lines().forEach { traceLine ->
                            appendLine("  $traceLine")
                        }
                    }
                    appendLine("------------------------------------------------------------")
                }
            }
        }
    }

    fun createShareableTxtFile(context: Context): File {
        val exportDir = File(context.applicationContext.cacheDir, LOG_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        // Clean up older temporary export files so cache stays tidy
        runCatching {
            exportDir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }
                ?.forEach { old -> runCatching { old.delete() } }
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(exportDir, "clros_error_logs_$stamp.txt")
        outFile.writeText(buildPlainTextReport(context), Charsets.UTF_8)
        return outFile
    }

    fun buildShareTxtIntent(context: Context): Intent {
        val txtFile = createShareableTxtFile(context)
        val authority = "${context.packageName}.updateprovider"
        val uri = FileProvider.getUriForFile(context, authority, txtFile)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "CLros Phone Error Log (v${BuildConfig.VERSION_NAME})"
            )
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached diagnostic error log from CLros Phone v${BuildConfig.VERSION_NAME} (phone numbers and SIP usernames are masked)."
            )
            clipData = ClipData.newRawUri("CLros Phone Error Log", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share error log (.txt)").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun getApproximateStorageBytes(): Long {
        return synchronized(fileLock) {
            resolveLogFile()?.takeIf { it.exists() }?.length() ?: 0L
        }
    }

    internal fun setLogFileForTest(file: File?) {
        synchronized(fileLock) {
            customLogFileForTest = file
            _entries.value = emptyList()
        }
    }

    internal fun setExtraSecretsForTest(secrets: List<String>) {
        extraSecretsForTest = secrets.filter { it.length >= 6 }
    }

    internal fun resetForTest(enabled: Boolean = true) {
        synchronized(fileLock) {
            customLogFileForTest?.let { runCatching { it.delete() } }
            customLogFileForTest = null
            extraSecretsForTest = emptyList()
            _isEnabled.value = enabled
            _entries.value = emptyList()
        }
    }

    private fun recordInternal(
        severity: DiagnosticLogSeverity,
        tag: String,
        message: String,
        throwable: Throwable?
    ) {
        val cleanTag = tag.trim().ifBlank { "App" }.take(48)
        val rawMsg = buildString {
            append(message.trim().ifBlank { throwable?.javaClass?.simpleName ?: "Unknown error" })
            if (throwable != null) {
                val errClass = throwable.javaClass.simpleName
                val errMsg = throwable.message?.trim().orEmpty()
                if (!contains(errClass)) {
                    append(" (")
                    append(errClass)
                    if (errMsg.isNotBlank() && !contains(errMsg)) {
                        append(": ")
                        append(errMsg)
                    }
                    append(")")
                }
            }
        }
        val safeMessage = sanitizeText(rawMsg).take(MAX_MESSAGE_CHARS)
        val safeStack = if (throwable != null) {
            sanitizeText(formatCondensedStackTrace(throwable)).take(MAX_STACK_CHARS)
        } else {
            ""
        }

        val entry = DiagnosticLogEntry(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            severity = severity,
            tag = cleanTag,
            message = safeMessage,
            stackTrace = safeStack
        )

        synchronized(fileLock) {
            val currentNewestFirst = _entries.value
            val updatedNewestFirst = (listOf(entry) + currentNewestFirst).take(MAX_ENTRIES)
            _entries.value = updatedNewestFirst

            val file = resolveLogFile() ?: return
            runCatching {
                file.parentFile?.let { parent -> if (!parent.exists()) parent.mkdirs() }
                if (updatedNewestFirst.size >= MAX_ENTRIES) {
                    // Rewrite bounded rolling log (oldest -> newest)
                    val serialized = updatedNewestFirst.asReversed().joinToString("\n") { serializeEntry(it) } + "\n"
                    file.writeText(serialized, Charsets.UTF_8)
                } else {
                    file.appendText(serializeEntry(entry) + "\n", Charsets.UTF_8)
                }
            }
        }
    }

    private fun resolveLogFile(): File? {
        customLogFileForTest?.let { return it }
        val ctx = appContext ?: return null
        return File(File(ctx.filesDir, LOG_DIR_NAME), LOG_FILE_NAME)
    }

    private fun serializeEntry(entry: DiagnosticLogEntry): String {
        return JSONObject().apply {
            put("id", entry.id)
            put("ts", entry.timestampMillis)
            put("sev", entry.severity.name)
            put("tag", entry.tag)
            put("msg", entry.message)
            if (entry.stackTrace.isNotEmpty()) {
                put("stack", entry.stackTrace)
            }
        }.toString()
    }

    private fun parseLine(line: String): DiagnosticLogEntry? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val sev = runCatching {
                DiagnosticLogSeverity.valueOf(obj.optString("sev", DiagnosticLogSeverity.ERROR.name))
            }.getOrDefault(DiagnosticLogSeverity.ERROR)
            DiagnosticLogEntry(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                timestampMillis = obj.optLong("ts", System.currentTimeMillis()),
                severity = sev,
                tag = obj.optString("tag", "App"),
                message = obj.optString("msg", ""),
                stackTrace = obj.optString("stack", "")
            )
        }.getOrNull()
    }

    private fun formatCondensedStackTrace(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val lines = sw.toString().lines().filter { it.isNotBlank() }
        return if (lines.size <= MAX_STACK_LINES) {
            lines.joinToString("\n")
        } else {
            lines.take(MAX_STACK_LINES).joinToString("\n") + "\n... (${lines.size - MAX_STACK_LINES} more lines)"
        }
    }

    private fun looksLikeDateOrTimestamp(value: String): Boolean {
        // Avoid redacting ISO dates like 2026-12-14 or version numbers like 1.2.7.3
        return Regex("""^\d{4}-\d{2}-\d{2}$""").matches(value.trim())
    }

    fun formatTimestampUtc(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    fun formatLocalTime(millis: Long): String {
        val fmt = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(millis))
    }
}
