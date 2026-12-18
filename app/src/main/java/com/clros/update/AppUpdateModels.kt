package com.clros.update

import android.content.Context
import android.os.Build
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.ZipFile

/**
 * APK ABI architecture variant published by CLros Phone GitHub Releases.
 */
enum class InstalledApkVariant(
    val assetToken: String,
    val shortLabel: String,
    val displayLabel: String
) {
    ARM64_V8A(
        assetToken = "arm64-v8a",
        shortLabel = "64-bit",
        displayLabel = "64-bit (arm64-v8a)"
    ),
    ARMEABI_V7A(
        assetToken = "armeabi-v7a",
        shortLabel = "32-bit",
        displayLabel = "32-bit (armeabi-v7a)"
    ),
    UNIVERSAL(
        assetToken = "universal",
        shortLabel = "Universal",
        displayLabel = "Universal"
    );

    companion object {
        fun fromAssetToken(token: String?): InstalledApkVariant? =
            entries.firstOrNull { it.assetToken.equals(token?.trim(), ignoreCase = true) }
    }
}

/**
 * Parsed stable GitHub Release metadata paired with the exact APK asset matching the user's
 * installed architecture variant.
 */
data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256AssetUrl: String?,
    val htmlUrl: String,
    val variant: InstalledApkVariant
)

/**
 * Metadata for an APK that has been downloaded and verified inside `Download/Clros`.
 */
data class DownloadedApkRecord(
    val versionName: String,
    val variant: InstalledApkVariant,
    val fileName: String,
    val contentUriString: String,
    val displayPath: String,
    val sizeBytes: Long
)

/**
 * Current lifecycle state of the in-app GitHub updater.
 */
sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object Checking : AppUpdateStatus
    data object UpToDate : AppUpdateStatus
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateStatus
    data class Downloading(
        val release: GitHubReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateStatus {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class Verifying(val release: GitHubReleaseInfo) : AppUpdateStatus
    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val downloaded: DownloadedApkRecord
    ) : AppUpdateStatus

    data class Error(
        val message: String,
        val release: GitHubReleaseInfo? = null
    ) : AppUpdateStatus
}

/**
 * Unified reactive UI state consumed by the Top Settings/Update icon, Launch Update Popup,
 * Settings highlight card, and Settings -> App Info updater section.
 */
data class AppUpdateUiState(
    val installedVersion: String = "",
    val installedVariant: InstalledApkVariant = InstalledApkVariant.UNIVERSAL,
    val status: AppUpdateStatus = AppUpdateStatus.Idle,
    val lastCheckedAtMillis: Long = 0L,
    val showLaunchPopup: Boolean = false
) {
    val activeRelease: GitHubReleaseInfo?
        get() = when (val s = status) {
            is AppUpdateStatus.UpdateAvailable -> s.release
            is AppUpdateStatus.Downloading -> s.release
            is AppUpdateStatus.Verifying -> s.release
            is AppUpdateStatus.ReadyToInstall -> s.release
            is AppUpdateStatus.Error -> s.release
            else -> null
        }

    val isUpdateAvailable: Boolean
        get() = activeRelease != null
}

enum class UpdateCheckSource {
    LAUNCH,
    MANUAL,
    BACKGROUND
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object NeedsUnknownSourcesPermission : InstallLaunchResult
    data object FileMissing : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

/**
 * APK and optional SHA-256 checksum download URLs extracted from GitHub's non-API web release page.
 */
data class ParsedWebReleaseAssets(
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val sha256AssetUrl: String?
)

/**
 * Pure version parsing, GitHub release filtering, host allowlist validation, and SHA-256 helpers.
 */
object AppUpdatePolicy {

    const val GITHUB_REPO_OWNER = "mdsfahim"
    const val GITHUB_REPO_NAME = "clros-sip"
    const val LATEST_RELEASE_WEB_URL =
        "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest"
    const val RELEASES_ATOM_URL =
        "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases.atom"
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest"
    const val RELEASES_LIST_API_URL =
        "https://api.github.com/repos/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases?per_page=15"
    const val DOWNLOAD_SUBFOLDER_NAME = "Clros"
    const val DOWNLOAD_DISPLAY_FOLDER = "Download/$DOWNLOAD_SUBFOLDER_NAME"

    private val STABLE_VERSION_REGEX = Regex("^[0-9]+(?:\\.[0-9]+)*$")
    private val NUMERIC_PREFIX_REGEX = Regex("^([0-9]+(?:\\.[0-9]+)*)(.*)$")
    private val SHA256_HEX_REGEX = Regex("(?i)\\b([0-9a-f]{64})\\b")
    private val RELEASE_TAG_PATH_REGEX = Regex("/releases/tag/([^\"'<>\\s/?#]+)")
    private val HREF_DOWNLOAD_REGEX = Regex(
        """href\s*=\s*["']([^"']*?/releases/download/[^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val CHANGELOG_SECTION_HEADER_REGEX = Regex(
        """^##\s+\[?v?([0-9]+(?:\.[0-9]+)*)\]?(?:\s|$|\(|-|—|:)""",
        RegexOption.IGNORE_CASE
    )
    private val CONTENT_RANGE_TOTAL_REGEX = Regex("""/\s*([0-9]+)\s*$""")

    private val ALLOWED_GITHUB_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    fun expandedAssetsUrl(tagName: String): String =
        "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/expanded_assets/${encodePathSegment(tagName)}"

    fun releaseTagHtmlUrl(tagName: String): String =
        "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/tag/${encodePathSegment(tagName)}"

    fun releaseDownloadUrl(tagName: String, assetFileName: String): String =
        "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/download/${encodePathSegment(tagName)}/${encodePathSegment(assetFileName)}"

    fun rawChangelogUrl(ref: String): String =
        "https://raw.githubusercontent.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/${encodePathSegment(ref)}/CHANGELOG.md"

    private fun encodePathSegment(raw: String): String =
        URLEncoder.encode(raw.trim(), "UTF-8").replace("+", "%20")

    private fun decodePathSegment(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw).trim()

    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true) && trimmed.length > 1 && trimmed[1].isDigit()) {
            trimmed.substring(1)
        } else {
            trimmed
        }
    }

    /**
     * Returns true ONLY for strictly stable numeric version strings such as `1.2.0` or `1.1.9.2`.
     * Rejects beta/alpha/rc/test suffixes like `1.1.9.0beta`, `1.1.8.8a8`, or `1.2.1-rc1`.
     */
    fun isStableVersionTag(raw: String): Boolean {
        val normalized = normalizeVersion(raw)
        return normalized.isNotEmpty() && STABLE_VERSION_REGEX.matches(normalized)
    }

    /**
     * Strips the `WithAccessability` / `WithAccessibility` channel suffix from an installed version
     * when comparing within the Accessibility update track.
     */
    fun stripAccessibilityTrackSuffix(raw: String): String {
        val trimmed = raw.trim()
        val match = Regex("(?i)(?:[-_])?withaccess[ae]bility$").find(trimmed) ?: return trimmed
        return trimmed.substring(0, match.range.first).trim()
    }

    /**
     * Compares [candidate] against [current] across arbitrary dot-separated segments (`1.2.0` vs
     * `1.1.9.2`). If numeric cores match, a stable candidate (`1.2.0`) is considered newer than a
     * pre-release installed build (`1.2.0beta`). When [isAccessibilityBuild] is true, the
     * `WithAccessability` channel tag is treated as the matching Accessibility track for that
     * release rather than a pre-release suffix.
     */
    fun isNewerVersion(
        candidate: String,
        current: String,
        isAccessibilityBuild: Boolean = false
    ): Boolean {
        val candNorm = normalizeVersion(candidate)
        val rawCurrNorm = normalizeVersion(current)
        val currNorm = if (isAccessibilityBuild) {
            stripAccessibilityTrackSuffix(rawCurrNorm)
        } else {
            rawCurrNorm
        }
        if (candNorm.isEmpty() || currNorm.isEmpty()) return false

        val candMatch = NUMERIC_PREFIX_REGEX.matchEntire(candNorm) ?: return false
        val currMatch = NUMERIC_PREFIX_REGEX.matchEntire(currNorm) ?: return false

        val candParts = candMatch.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        val currParts = currMatch.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(candParts.size, currParts.size)

        for (i in 0 until maxLen) {
            val a = candParts.getOrElse(i) { 0 }
            val b = currParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }

        val candSuffix = candMatch.groupValues[2].trim()
        val currSuffix = currMatch.groupValues[2].trim()
        return candSuffix.isEmpty() && currSuffix.isNotEmpty()
    }

    /**
     * Enforces HTTPS-only connections strictly to official GitHub release & asset hosts.
     */
    fun isAllowedGitHubUrl(urlString: String): Boolean {
        if (urlString.isBlank()) return false
        val uri = runCatching { URI(urlString.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
        return host in ALLOWED_GITHUB_HOSTS
    }

    /**
     * Strips directory traversal or unsafe characters from a GitHub release asset filename.
     */
    fun sanitizeApkFileName(
        rawName: String,
        fallbackVersion: String,
        variant: InstalledApkVariant,
        isAccessibilityBuild: Boolean = false
    ): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (cleaned.isNotEmpty() && cleaned.endsWith(".apk", ignoreCase = true) && !cleaned.startsWith(".")) {
            return cleaned
        }
        val safeVer = normalizeVersion(fallbackVersion).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val trackSuffix = if (isAccessibilityBuild) "WithAccessability" else ""
        return "CLros-Phone-v${safeVer}${trackSuffix}-${variant.assetToken}-release.apk"
    }

    fun parseSha256Text(raw: String): String? =
        SHA256_HEX_REGEX.find(raw)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)

    /**
     * Parses either a single GitHub Release JSON object (`/releases/latest`) or a JSON array
     * (`/releases`) and returns the newest stable release whose APK asset strictly matches
     * [installedVariant] and [isAccessibilityBuild] and is newer than [currentVersion].
     */
    fun selectNewestStableRelease(
        rawJson: String,
        currentVersion: String,
        installedVariant: InstalledApkVariant,
        isAccessibilityBuild: Boolean = false
    ): GitHubReleaseInfo? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null

        val releaseObjects = mutableListOf<JSONObject>()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { releaseObjects.add(it) }
            }
        } else if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            releaseObjects.add(obj)
        }

        val candidates = releaseObjects.mapNotNull { obj ->
            parseStableReleaseObject(
                obj = obj,
                currentVersion = currentVersion,
                installedVariant = installedVariant,
                isAccessibilityBuild = isAccessibilityBuild
            )
        }

        return candidates.reduceOrNull { best, next ->
            if (isNewerVersion(next.versionName, best.versionName, isAccessibilityBuild)) next else best
        }
    }

    private fun parseStableReleaseObject(
        obj: JSONObject,
        currentVersion: String,
        installedVariant: InstalledApkVariant,
        isAccessibilityBuild: Boolean
    ): GitHubReleaseInfo? {
        if (obj.optBoolean("draft", false)) return null
        if (obj.optBoolean("prerelease", false)) return null

        val tagName = obj.optString("tag_name", "").trim()
        if (!isStableVersionTag(tagName)) return null

        val versionName = normalizeVersion(tagName)
        if (!isNewerVersion(versionName, currentVersion, isAccessibilityBuild)) return null

        val assets = obj.optJSONArray("assets") ?: return null
        var matchedApkName: String? = null
        var matchedApkUrl: String? = null
        var matchedApkSize = 0L

        val shaAssets = mutableListOf<Pair<String, String>>()

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "").trim()
            val url = asset.optString("browser_download_url", "").trim()
            if (name.isEmpty() || !isAllowedGitHubUrl(url)) continue

            val lower = name.lowercase(Locale.US)
            if (lower.endsWith(".sha256")) {
                shaAssets.add(name to url)
            } else if (lower.endsWith(".apk") && matchesVariantApk(lower, installedVariant, isAccessibilityBuild)) {
                if (matchedApkName == null) {
                    matchedApkName = name
                    matchedApkUrl = url
                    matchedApkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                }
            }
        }

        val apkName = matchedApkName ?: return null
        val apkUrl = matchedApkUrl ?: return null

        val exactShaName = "sha256-$apkName.sha256".lowercase(Locale.US)
        val matchedShaUrl = shaAssets.firstOrNull { (name, _) ->
            name.lowercase(Locale.US) == exactShaName || name.lowercase(Locale.US).contains(apkName.lowercase(Locale.US))
        }?.second ?: shaAssets.firstOrNull { (name, _) ->
            val lower = name.lowercase(Locale.US)
            lower.contains(installedVariant.assetToken) && isAccessibilityAssetName(lower) == isAccessibilityBuild
        }?.second

        val htmlUrl = obj.optString("html_url", "").trim()
            .takeIf { isAllowedGitHubUrl(it) }
            ?: "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/tag/$tagName"

        val title = obj.optString("name", "").trim().ifEmpty { "CLros Phone v$versionName" }
        val body = formatReleaseHighlights(obj.optString("body", ""))

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = title,
            releaseNotes = body,
            publishedAt = obj.optString("published_at", "").trim(),
            apkAssetName = sanitizeApkFileName(apkName, versionName, installedVariant, isAccessibilityBuild),
            apkDownloadUrl = apkUrl,
            apkSizeBytes = matchedApkSize,
            sha256AssetUrl = matchedShaUrl,
            htmlUrl = htmlUrl,
            variant = installedVariant
        )
    }

    private fun isAccessibilityAssetName(lowerAssetName: String): Boolean =
        lowerAssetName.contains("withaccessability") || lowerAssetName.contains("withaccessibility")

    private fun matchesVariantApk(
        lowerAssetName: String,
        variant: InstalledApkVariant,
        isAccessibilityBuild: Boolean = false
    ): Boolean {
        if (isAccessibilityAssetName(lowerAssetName) != isAccessibilityBuild) {
            return false
        }
        return when (variant) {
            InstalledApkVariant.ARM64_V8A ->
                lowerAssetName.contains("arm64-v8a") && !lowerAssetName.contains("universal")
            InstalledApkVariant.ARMEABI_V7A ->
                lowerAssetName.contains("armeabi-v7a") && !lowerAssetName.contains("universal")
            InstalledApkVariant.UNIVERSAL ->
                lowerAssetName.contains("universal")
        }
    }

    /**
     * Extracts concise, headline-only bullet highlights for in-app display, omitting verbose
     * descriptions after `:`, download tables, SHA-256 hashes, and raw compare links.
     */
    fun formatReleaseHighlights(markdownBody: String): String {
        if (markdownBody.isBlank()) return ""
        val lines = markdownBody.replace("\r\n", "\n").lines()
        val kept = mutableListOf<String>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase(Locale.US)
            if (lower.startsWith("### downloads") ||
                lower.startsWith("## downloads") ||
                lower.startsWith("| variant") ||
                lower.startsWith("| ---") ||
                lower.startsWith("**compare:**") ||
                lower.startsWith("**full changelog**") ||
                lower.startsWith("**version:**")
            ) {
                break
            }
            if (line.startsWith("#")) continue
            if (line.startsWith(">")) continue
            val clean = line
                .removePrefix("- ")
                .removePrefix("* ")
                .removePrefix("• ")
                .replace("**", "")
                .replace("`", "")
                .trim()
            val headline = extractHighlightHeadline(clean)
            if (headline.isNotEmpty()) {
                kept.add("• $headline")
            }
            if (kept.size >= 6) break
        }
        return kept.joinToString("\n")
    }

    private fun extractHighlightHeadline(cleanLine: String): String {
        var searchFrom = 0
        while (searchFrom < cleanLine.length) {
            val idx = cleanLine.indexOf(':', startIndex = searchFrom)
            if (idx <= 0) break
            val prevChar = cleanLine[idx - 1]
            val nextChar = cleanLine.getOrNull(idx + 1)
            val isUrlScheme = cleanLine.regionMatches(idx, "://", 0, 3)
            val isTimeOrRatio = prevChar.isDigit() && nextChar?.isDigit() == true
            if (!isUrlScheme && !isTimeOrRatio) {
                val headline = cleanLine.substring(0, idx).trim()
                if (headline.isNotEmpty()) return headline
            }
            searchFrom = idx + 1
        }
        return cleanLine.trim()
    }

    /**
     * Extracts the release tag from a GitHub `/releases/latest` HTTP redirect `Location` value
     * (either full `https://github.com/.../releases/tag/<tag>` or relative path).
     */
    fun extractTagFromReleaseRedirectUrl(locationUrl: String): String? {
        val trimmed = locationUrl.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains("://") && !isAllowedGitHubUrl(trimmed)) return null
        val match = RELEASE_TAG_PATH_REGEX.find(trimmed) ?: return null
        val rawTag = match.groupValues.getOrNull(1)?.trim().orEmpty()
        if (rawTag.isEmpty()) return null
        val decoded = decodePathSegment(rawTag)
        if (decoded.isEmpty() || decoded.contains('/')) return null
        return decoded
    }

    /**
     * Extracts the newest strictly stable release tag from GitHub's public `releases.atom` feed
     * without hitting `api.github.com`.
     */
    fun extractNewestStableTagFromAtom(atomXml: String): String? {
        if (atomXml.isBlank()) return null
        var bestTag: String? = null
        for (match in RELEASE_TAG_PATH_REGEX.findAll(atomXml)) {
            val rawTag = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (rawTag.isEmpty()) continue
            val tag = decodePathSegment(rawTag)
            if (tag.isEmpty() || tag.contains('/') || !isStableVersionTag(tag)) continue
            val currentBest = bestTag
            if (currentBest == null || isNewerVersion(tag, currentBest)) {
                bestTag = tag
            }
        }
        return bestTag
    }

    /**
     * Parses GitHub's non-API `/releases/expanded_assets/<tag>` HTML fragment to find the exact
     * APK asset and optional `.sha256` checksum URL matching [installedVariant] and
     * [isAccessibilityBuild].
     */
    fun parseExpandedAssetsHtml(
        html: String,
        tagName: String,
        installedVariant: InstalledApkVariant,
        isAccessibilityBuild: Boolean = false
    ): ParsedWebReleaseAssets? {
        if (html.isBlank()) return null
        val versionName = normalizeVersion(tagName)
        var matchedApkName: String? = null
        var matchedApkUrl: String? = null
        val shaAssets = mutableListOf<Pair<String, String>>()

        for (match in HREF_DOWNLOAD_REGEX.findAll(html)) {
            val rawHref = match.groupValues.getOrNull(1)
                ?.replace("&amp;", "&")
                ?.trim()
                .orEmpty()
            if (rawHref.isEmpty()) continue
            val fullUrl = when {
                rawHref.startsWith("https://", ignoreCase = true) -> rawHref
                rawHref.startsWith("/") -> "https://github.com$rawHref"
                else -> continue
            }
            if (!isAllowedGitHubUrl(fullUrl)) continue

            val pathOnly = fullUrl.substringBefore('?').substringBefore('#')
            val fileName = decodePathSegment(pathOnly.substringAfterLast('/'))
            if (fileName.isEmpty()) continue

            val lower = fileName.lowercase(Locale.US)
            if (lower.endsWith(".sha256")) {
                shaAssets.add(fileName to fullUrl)
            } else if (lower.endsWith(".apk") && matchesVariantApk(lower, installedVariant, isAccessibilityBuild)) {
                if (matchedApkName == null) {
                    matchedApkName = fileName
                    matchedApkUrl = fullUrl
                }
            }
        }

        val apkName = matchedApkName ?: return null
        val apkUrl = matchedApkUrl ?: return null
        val exactShaName = "sha256-$apkName.sha256".lowercase(Locale.US)
        val matchedShaUrl = shaAssets.firstOrNull { (name, _) ->
            name.lowercase(Locale.US) == exactShaName || name.lowercase(Locale.US).contains(apkName.lowercase(Locale.US))
        }?.second ?: shaAssets.firstOrNull { (name, _) ->
            val lower = name.lowercase(Locale.US)
            lower.contains(installedVariant.assetToken) && isAccessibilityAssetName(lower) == isAccessibilityBuild
        }?.second

        return ParsedWebReleaseAssets(
            apkAssetName = sanitizeApkFileName(apkName, versionName, installedVariant, isAccessibilityBuild),
            apkDownloadUrl = apkUrl,
            sha256AssetUrl = matchedShaUrl
        )
    }

    /**
     * Deterministic APK filenames published by CLros Phone release workflows, used as a zero-API
     * `HEAD` fallback if GitHub's `expanded_assets` HTML markup ever changes.
     */
    fun candidateApkAssetNames(
        tagName: String,
        variant: InstalledApkVariant,
        isAccessibilityBuild: Boolean = false
    ): List<String> {
        val normalized = normalizeVersion(tagName)
        val trimmedTag = tagName.trim()
        return buildList {
            if (isAccessibilityBuild) {
                if (normalized.isNotEmpty()) {
                    add("CLros-Phone-v${normalized}WithAccessability-${variant.assetToken}-release.apk")
                    add("CLros-Phone-v${normalized}WithAccessibility-${variant.assetToken}-release.apk")
                }
                if (trimmedTag.isNotEmpty()) {
                    add("CLros-Phone-${trimmedTag}WithAccessability-${variant.assetToken}-release.apk")
                }
            } else {
                if (normalized.isNotEmpty()) {
                    add("CLros-Phone-v$normalized-${variant.assetToken}-release.apk")
                }
                if (trimmedTag.isNotEmpty()) {
                    add("CLros-Phone-$trimmedTag-${variant.assetToken}-release.apk")
                }
            }
        }.distinct()
    }

    /**
     * Extracts and formats the highlights for [versionName] from `CHANGELOG.md`
     * (e.g., matching `## [1.2.8]` through the next `## ` heading).
     */
    fun extractChangelogSection(changelogMarkdown: String, versionName: String): String {
        val targetVersion = normalizeVersion(versionName)
        if (changelogMarkdown.isBlank() || targetVersion.isEmpty()) return ""

        val lines = changelogMarkdown.replace("\r\n", "\n").lines()
        val sectionLines = mutableListOf<String>()
        var collecting = false

        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.startsWith("## ")) {
                if (collecting) break
                val match = CHANGELOG_SECTION_HEADER_REGEX.find(trimmed)
                val headerVersion = match?.groupValues?.getOrNull(1)?.let { normalizeVersion(it) }
                if (headerVersion != null && headerVersion.equals(targetVersion, ignoreCase = true)) {
                    collecting = true
                }
                continue
            }
            if (collecting) {
                sectionLines.add(raw)
            }
        }

        return formatReleaseHighlights(sectionLines.joinToString("\n"))
    }

    /**
     * Parses the total byte length from an HTTP `Content-Range` header (e.g. `bytes 0-0/18432112`).
     */
    fun parseContentRangeTotalBytes(contentRangeHeader: String?): Long {
        if (contentRangeHeader.isNullOrBlank()) return 0L
        return CONTENT_RANGE_TOTAL_REGEX.find(contentRangeHeader.trim())
            ?.groupValues
            ?.getOrNull(1)
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
    }

    /**
     * Serializes a resolved [GitHubReleaseInfo] into a compact GitHub-Release-compatible JSON
     * payload so cached startup hydration and [selectNewestStableRelease] work identically for
     * both non-API web checks and REST API fallbacks.
     */
    fun buildReleaseCacheJson(release: GitHubReleaseInfo): String {
        val assets = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("name", release.apkAssetName)
                    put("browser_download_url", release.apkDownloadUrl)
                    put("size", release.apkSizeBytes.coerceAtLeast(0L))
                }
            )
            if (!release.sha256AssetUrl.isNullOrBlank()) {
                val shaName = release.sha256AssetUrl
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringAfterLast('/')
                    .ifBlank { "sha256-${release.apkAssetName}.sha256" }
                put(
                    JSONObject().apply {
                        put("name", shaName)
                        put("browser_download_url", release.sha256AssetUrl)
                        put("size", 0L)
                    }
                )
            }
        }
        return JSONObject().apply {
            put("tag_name", release.tagName)
            put("name", release.releaseTitle)
            put("draft", false)
            put("prerelease", false)
            put("html_url", release.htmlUrl)
            put("body", release.releaseNotes)
            put("published_at", release.publishedAt)
            put("assets", assets)
        }.toString()
    }

    /**
     * Builds a minimal GitHub-Release-compatible JSON payload for an up-to-date tag discovered via
     * the non-API web check.
     */
    fun buildUpToDateTagCacheJson(tagName: String): String {
        val versionName = normalizeVersion(tagName)
        return JSONObject().apply {
            put("tag_name", tagName)
            put("name", "CLros Phone v$versionName")
            put("draft", false)
            put("prerelease", false)
            put("html_url", releaseTagHtmlUrl(tagName))
            put("body", "")
            put("published_at", "")
            put("assets", JSONArray())
        }.toString()
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes.toDouble() / 1024.0
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}

/**
 * Determines the exact APK architecture variant currently installed on the device by inspecting
 * the installed APK's native `lib/<abi>/` directories.
 */
object InstalledApkVariantDetector {

    fun detect(context: Context): InstalledApkVariant {
        val sourceDir = runCatching { context.applicationInfo?.sourceDir }.getOrNull()
        val zipEntries = if (!sourceDir.isNullOrBlank()) {
            runCatching {
                ZipFile(sourceDir).use { zf ->
                    val names = mutableListOf<String>()
                    val entries = zf.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (name.startsWith("lib/")) {
                            names.add(name)
                        }
                    }
                    names
                }
            }.getOrNull()
        } else {
            null
        }

        val is64Bit = runCatching { Process.is64Bit() }.getOrDefault(true)
        val supportedAbis = runCatching { Build.SUPPORTED_ABIS ?: emptyArray() }.getOrDefault(emptyArray())
        return classifyFromZipEntries(
            libEntryNames = zipEntries.orEmpty(),
            fallbackSupportedAbis = supportedAbis,
            is64BitProcess = is64Bit
        )
    }

    /**
     * Pure classifier for installed APK entries:
     * - Contains both `arm64-v8a` and `armeabi-v7a` -> [InstalledApkVariant.UNIVERSAL]
     * - Contains only `arm64-v8a` -> [InstalledApkVariant.ARM64_V8A]
     * - Contains only `armeabi-v7a` -> [InstalledApkVariant.ARMEABI_V7A]
     * - No native libs packaged -> falls back to runtime process bitness / supported ABIs.
     */
    fun classifyFromZipEntries(
        libEntryNames: Iterable<String>,
        fallbackSupportedAbis: Array<String>,
        is64BitProcess: Boolean
    ): InstalledApkVariant {
        var hasArm64 = false
        var hasArm32 = false
        for (entry in libEntryNames) {
            val normalized = entry.lowercase(Locale.US)
            if (normalized.startsWith("lib/arm64-v8a/")) {
                hasArm64 = true
            } else if (normalized.startsWith("lib/armeabi-v7a/")) {
                hasArm32 = true
            }
        }
        return when {
            hasArm64 && hasArm32 -> InstalledApkVariant.UNIVERSAL
            hasArm64 -> InstalledApkVariant.ARM64_V8A
            hasArm32 -> InstalledApkVariant.ARMEABI_V7A
            else -> {
                val hasArm64Abi = fallbackSupportedAbis.any { it.equals("arm64-v8a", ignoreCase = true) }
                val hasArm32Abi = fallbackSupportedAbis.any { it.equals("armeabi-v7a", ignoreCase = true) }
                when {
                    is64BitProcess && hasArm64Abi -> InstalledApkVariant.ARM64_V8A
                    !is64BitProcess && hasArm32Abi -> InstalledApkVariant.ARMEABI_V7A
                    hasArm64Abi -> InstalledApkVariant.ARM64_V8A
                    hasArm32Abi -> InstalledApkVariant.ARMEABI_V7A
                    else -> InstalledApkVariant.UNIVERSAL
                }
            }
        }
    }
}
