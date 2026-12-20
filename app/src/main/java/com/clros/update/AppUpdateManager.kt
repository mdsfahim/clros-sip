package com.clros.update

import android.Manifest
import android.app.DownloadManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.clros.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Process-wide singleton managing GitHub Releases update detection, exact-architecture APK
 * downloading to `Download/Clros`, SHA-256 verification, GitHub release browser links, and file
 * manager navigation.
 */
object AppUpdateManager {

    private const val PREFS_NAME = "clros_app_update_prefs"
    private const val KEY_LAST_CHECK_AT = "last_check_at_millis"
    private const val KEY_CACHED_ETAG = "cached_etag"
    private const val KEY_CACHED_JSON = "cached_release_json"
    private const val KEY_NOTIFIED_TAG = "last_notified_tag"
    private const val KEY_DISMISSED_POPUP_TAG = "dismissed_popup_tag"
    private const val KEY_SAVED_VERSION = "saved_apk_version"
    private const val KEY_SAVED_VARIANT = "saved_apk_variant"
    private const val KEY_SAVED_FILENAME = "saved_apk_filename"
    private const val KEY_SAVED_URI = "saved_apk_uri"
    private const val KEY_SAVED_PATH = "saved_apk_display_path"
    private const val KEY_SAVED_SIZE = "saved_apk_size"

    private const val LAUNCH_CHECK_COOLDOWN_MS = 15L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 5

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var dismissedInSessionTag: String? = null

    @Volatile
    private var activeDownloadJob: Job? = null

    private val _uiState = MutableStateFlow(
        AppUpdateUiState(installedVersion = BuildConfig.VERSION_NAME)
    )
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    /**
     * Initializes installed variant detection and hydrates any cached release or already-downloaded
     * APK state synchronously/safely on app startup.
     */
    fun init(context: Context) {
        if (BuildConfig.FDROID_BUILD) return
        val appCtx = context.applicationContext
        appContext = appCtx
        if (initialized) return
        val installedVersion = BuildConfig.VERSION_NAME
        val variant = InstalledApkVariantDetector.detect(appCtx)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheckedAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null)
        dismissedInSessionTag = prefs.getString(KEY_DISMISSED_POPUP_TAG, null)

        val cachedRelease = cachedJson?.let {
            AppUpdatePolicy.selectNewestStableRelease(
                rawJson = it,
                currentVersion = installedVersion,
                installedVariant = variant,
                isAccessibilityBuild = BuildConfig.AIRTEL_ACCESSIBILITY_BETA
            )
        }

        val initialStatus = if (cachedRelease != null) {
            val existing = findVerifiedExistingDownload(appCtx, cachedRelease)
            if (existing != null) {
                AppUpdateStatus.ReadyToInstall(cachedRelease, existing)
            } else {
                AppUpdateStatus.UpdateAvailable(cachedRelease)
            }
        } else {
            // Clear stale download metadata if user already upgraded past cached release
            clearSavedDownloadPrefs(prefs)
            if (lastCheckedAt > 0L) AppUpdateStatus.UpToDate else AppUpdateStatus.Idle
        }

        _uiState.value = AppUpdateUiState(
            installedVersion = installedVersion,
            installedVariant = variant,
            status = initialStatus,
            lastCheckedAtMillis = lastCheckedAt,
            showLaunchPopup = false
        )
        initialized = true
    }

    /**
     * Checks GitHub Releases for a newer stable release matching the installed APK architecture.
     *
     * @param force Bypasses the 15-minute launch cooldown (used for manual App Info checks and the
     * 24-hour background job).
     */
    suspend fun checkForUpdates(
        context: Context,
        force: Boolean = false,
        source: UpdateCheckSource = UpdateCheckSource.LAUNCH
    ): AppUpdateUiState = withContext(Dispatchers.IO) {
        if (BuildConfig.FDROID_BUILD) return@withContext _uiState.value
        val appCtx = context.applicationContext
        init(appCtx)

        checkMutex.withLock {
            val currentState = _uiState.value
            // Never clobber an active download or verification pass
            if (currentState.status is AppUpdateStatus.Downloading ||
                currentState.status is AppUpdateStatus.Verifying
            ) {
                return@withLock currentState
            }

            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_AT, 0L)

            if (!force && source == UpdateCheckSource.LAUNCH && (now - lastCheck) < LAUNCH_CHECK_COOLDOWN_MS) {
                val cachedRelease = currentState.activeRelease
                if (cachedRelease != null) {
                    val refreshed = resolveReleaseStatus(appCtx, cachedRelease)
                    val shouldPopup = !isPopupDismissedForTag(prefs, cachedRelease.tagName)
                    _uiState.update {
                        it.copy(
                            status = refreshed,
                            showLaunchPopup = shouldPopup
                        )
                    }
                    maybeNotifyUpdate(appCtx, prefs, cachedRelease)
                }
                return@withLock _uiState.value
            }

            if (source == UpdateCheckSource.MANUAL || currentState.activeRelease == null) {
                _uiState.update { it.copy(status = AppUpdateStatus.Checking) }
            }

            val fetchResult = fetchReleasesFromGitHub(
                installedVersion = currentState.installedVersion,
                installedVariant = currentState.installedVariant,
                cachedEtag = prefs.getString(KEY_CACHED_ETAG, null),
                cachedJson = prefs.getString(KEY_CACHED_JSON, null)
            )

            when (fetchResult) {
                is GitHubFetchOutcome.Success -> {
                    prefs.edit()
                        .putLong(KEY_LAST_CHECK_AT, now)
                        .putString(KEY_CACHED_ETAG, fetchResult.etag)
                        .putString(KEY_CACHED_JSON, fetchResult.rawJson)
                        .apply()

                    val installedVersion = _uiState.value.installedVersion
                    val installedVariant = _uiState.value.installedVariant
                    val release = AppUpdatePolicy.selectNewestStableRelease(
                        rawJson = fetchResult.rawJson,
                        currentVersion = installedVersion,
                        installedVariant = installedVariant,
                        isAccessibilityBuild = BuildConfig.AIRTEL_ACCESSIBILITY_BETA
                    )

                    if (release != null) {
                        val nextStatus = resolveReleaseStatus(appCtx, release)
                        val dismissedForRelease = isPopupDismissedForTag(prefs, release.tagName)
                        val shouldPopup = source == UpdateCheckSource.LAUNCH && !dismissedForRelease
                        _uiState.update {
                            it.copy(
                                status = nextStatus,
                                lastCheckedAtMillis = now,
                                showLaunchPopup = if (dismissedForRelease) false else (it.showLaunchPopup || shouldPopup)
                            )
                        }
                        maybeNotifyUpdate(appCtx, prefs, release)
                    } else {
                        clearSavedDownloadPrefs(prefs)
                        dismissedInSessionTag = null
                        prefs.edit().remove(KEY_DISMISSED_POPUP_TAG).apply()
                        AppUpdateNotifier.cancelUpdateNotification(appCtx)
                        _uiState.update {
                            it.copy(
                                status = AppUpdateStatus.UpToDate,
                                lastCheckedAtMillis = now,
                                showLaunchPopup = false
                            )
                        }
                    }
                }

                is GitHubFetchOutcome.Failure -> {
                    val preservedRelease = currentState.activeRelease
                    val nextStatus = if (source == UpdateCheckSource.MANUAL) {
                        AppUpdateStatus.Error(
                            message = fetchResult.userMessage,
                            release = preservedRelease
                        )
                    } else if (preservedRelease != null) {
                        resolveReleaseStatus(appCtx, preservedRelease)
                    } else {
                        currentState.status.takeUnless { it is AppUpdateStatus.Checking }
                            ?: AppUpdateStatus.Idle
                    }
                    _uiState.update { it.copy(status = nextStatus) }
                }
            }

            _uiState.value
        }
    }

    /**
     * Triggers an asynchronous launch check on the manager's background scope.
     */
    fun triggerLaunchCheck(context: Context) {
        if (BuildConfig.FDROID_BUILD) return
        val appCtx = context.applicationContext
        init(appCtx)
        scope.launch {
            checkForUpdates(appCtx, force = false, source = UpdateCheckSource.LAUNCH)
        }
    }

    /**
     * Triggers a forced manual check (used by Settings -> App Info).
     */
    fun triggerManualCheck(context: Context) {
        if (BuildConfig.FDROID_BUILD) return
        val appCtx = context.applicationContext
        init(appCtx)
        scope.launch {
            checkForUpdates(appCtx, force = true, source = UpdateCheckSource.MANUAL)
        }
    }

    fun dismissLaunchPopup(context: Context? = null) {
        val tag = _uiState.value.activeRelease?.tagName
        if (!tag.isNullOrBlank()) {
            dismissedInSessionTag = tag
            val ctx = context?.applicationContext ?: appContext
            ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_DISMISSED_POPUP_TAG, tag)
                ?.apply()
        }
        _uiState.update { it.copy(showLaunchPopup = false) }
    }

    private fun isPopupDismissedForTag(
        prefs: android.content.SharedPreferences,
        tagName: String
    ): Boolean {
        if (tagName.isBlank()) return false
        if (dismissedInSessionTag == tagName) return true
        val persisted = prefs.getString(KEY_DISMISSED_POPUP_TAG, null)
        if (persisted == tagName) {
            dismissedInSessionTag = persisted
            return true
        }
        return false
    }

    internal fun resetInMemoryForTest() {
        initialized = false
        dismissedInSessionTag = null
        appContext = null
        _uiState.value = AppUpdateUiState(installedVersion = BuildConfig.VERSION_NAME)
    }

    fun revealLaunchPopupIfAvailable() {
        if (_uiState.value.isUpdateAvailable) {
            _uiState.update { it.copy(showLaunchPopup = true) }
        }
    }

    /**
     * Downloads the release APK matching the installed app architecture into `Download/Clros`,
     * verifies its SHA-256 digest when published, and transitions to [AppUpdateStatus.ReadyToInstall].
     */
    fun startDownload(context: Context) {
        if (BuildConfig.FDROID_BUILD) return
        val appCtx = context.applicationContext
        init(appCtx)
        val release = _uiState.value.activeRelease ?: return
        if (activeDownloadJob?.isActive == true) return

        // If the exact APK is already downloaded in Download/Clros, surface Install immediately
        val existing = findVerifiedExistingDownload(appCtx, release)
        if (existing != null) {
            _uiState.update {
                it.copy(status = AppUpdateStatus.ReadyToInstall(release, existing))
            }
            return
        }

        activeDownloadJob = scope.launch {
            try {
                _uiState.update {
                    it.copy(
                        status = AppUpdateStatus.Downloading(
                            release = release,
                            bytesDownloaded = 0L,
                            totalBytes = release.apkSizeBytes
                        )
                    )
                }

                val expectedSha256 = if (!release.sha256AssetUrl.isNullOrBlank()) {
                    fetchExpectedSha256(release.sha256AssetUrl)
                        ?: throw IOException("Could not fetch release SHA-256 checksum. Please try again.")
                } else {
                    null
                }

                val record = downloadAndSaveApk(
                    context = appCtx,
                    release = release,
                    expectedSha256 = expectedSha256
                )

                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                saveDownloadedRecordPrefs(prefs, record)

                _uiState.update {
                    it.copy(status = AppUpdateStatus.ReadyToInstall(release, record))
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(status = AppUpdateStatus.UpdateAvailable(release))
                }
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() }
                    ?: "Download failed. Please check your connection and try again."
                _uiState.update {
                    it.copy(status = AppUpdateStatus.Error(message = message, release = release))
                }
            } finally {
                activeDownloadJob = null
            }
        }
    }

    fun cancelDownload() {
        val job = activeDownloadJob
        activeDownloadJob = null
        job?.cancel()
        val release = _uiState.value.activeRelease
        if (release != null && _uiState.value.status is AppUpdateStatus.Downloading) {
            _uiState.update { it.copy(status = AppUpdateStatus.UpdateAvailable(release)) }
        }
    }

    /**
     * Opens the matching GitHub Release tag page in the user's browser, strictly validating the
     * target URL against HTTPS and the official GitHub host allowlist.
     */
    fun openReleaseOnGitHub(
        context: Context,
        release: GitHubReleaseInfo? = _uiState.value.activeRelease
    ): Boolean {
        val candidateUrl = when {
            release != null && AppUpdatePolicy.isAllowedGitHubUrl(release.htmlUrl) ->
                release.htmlUrl.trim()
            release != null && release.tagName.isNotBlank() ->
                AppUpdatePolicy.releaseTagHtmlUrl(release.tagName)
            else -> AppUpdatePolicy.LATEST_RELEASE_WEB_URL
        }
        if (!AppUpdatePolicy.isAllowedGitHubUrl(candidateUrl)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(candidateUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Opens the official F-Droid listing for CLros Phone in the user's browser or F-Droid client.
     */
    fun openFdroidListing(context: Context): Boolean {
        val url = "https://f-droid.org/packages/mdsfahim.app.clrosphone/"
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Opens the `Download/Clros` directory in the device's file manager with graceful cross-OEM
     * fallbacks (AOSP Files, ColorOS/OPPO, Samsung My Files, HyperOS/MIUI).
     */
    fun openDownloadedFolderInFiles(context: Context): Boolean {
        val folderDocUri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Download/${AppUpdatePolicy.DOWNLOAD_SUBFOLDER_NAME}"
        )

        val candidates = listOf(
            // 1. Standard Android DocumentsUI / Files directory intent pointing directly to Download/Clros
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderDocUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            // 2. Alternate directory MIME used by several OEM file managers
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderDocUri, "resource/folder")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            // 3. Direct document URI without forced MIME type
            Intent(Intent.ACTION_VIEW).apply {
                data = folderDocUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            // 4. System Downloads UI fallback
            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

        for (intent in candidates) {
            val launched = runCatching {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (launched) return true
        }

        // Final best-effort attempt without resolveActivity precheck (Android 11+ package visibility)
        for (intent in listOf(candidates[0], candidates[3])) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun resolveReleaseStatus(context: Context, release: GitHubReleaseInfo): AppUpdateStatus {
        val existing = findVerifiedExistingDownload(context, release)
        return if (existing != null) {
            AppUpdateStatus.ReadyToInstall(release, existing)
        } else {
            AppUpdateStatus.UpdateAvailable(release)
        }
    }

    private fun maybeNotifyUpdate(
        context: Context,
        prefs: android.content.SharedPreferences,
        release: GitHubReleaseInfo
    ) {
        val lastNotified = prefs.getString(KEY_NOTIFIED_TAG, null)
        if (lastNotified == release.tagName) return
        if (AppUpdateNotifier.showUpdateAvailableNotification(context, release)) {
            prefs.edit().putString(KEY_NOTIFIED_TAG, release.tagName).apply()
        }
    }

    private sealed interface GitHubFetchOutcome {
        data class Success(val rawJson: String, val etag: String?) : GitHubFetchOutcome
        data class Failure(val userMessage: String) : GitHubFetchOutcome
    }

    private sealed interface WebFetchOutcome {
        data class Resolved(val rawJson: String) : WebFetchOutcome
        data object Unresolved : WebFetchOutcome
        data class NetworkFailure(val message: String) : WebFetchOutcome
    }

    private sealed interface WebTagProbeResult {
        data class Found(val tagName: String) : WebTagProbeResult
        data object NotFound : WebTagProbeResult
        data object NetworkError : WebTagProbeResult
    }

    private data class AssetProbeResult(
        val exists: Boolean,
        val sizeBytes: Long = 0L
    )

    /**
     * Checks GitHub's non-API public web endpoints first (redirect + Atom feed + expanded assets +
     * raw `CHANGELOG.md`) to avoid unauthenticated `api.github.com` 60 req/hr IP rate limits.
     * Falls back to `api.github.com` only if the non-API path cannot resolve a valid release/asset.
     */
    private fun fetchReleasesFromGitHub(
        installedVersion: String,
        installedVariant: InstalledApkVariant,
        cachedEtag: String?,
        cachedJson: String?
    ): GitHubFetchOutcome {
        when (val webOutcome = fetchLatestReleaseViaWeb(installedVersion, installedVariant)) {
            is WebFetchOutcome.Resolved -> {
                return GitHubFetchOutcome.Success(rawJson = webOutcome.rawJson, etag = cachedEtag)
            }
            is WebFetchOutcome.NetworkFailure -> {
                return GitHubFetchOutcome.Failure(webOutcome.message)
            }
            WebFetchOutcome.Unresolved -> Unit
        }

        // Optional REST API fallback (only when non-API resolution couldn't resolve release/assets).
        // Always send cached ETag even on manual checks so unchanged releases return 304 without
        // consuming unauthenticated API quota.
        val latestOutcome = executeGitHubGet(
            url = AppUpdatePolicy.LATEST_RELEASE_API_URL,
            ifNoneMatch = cachedEtag
        )

        if (latestOutcome is RawHttpOutcome.NotModified && !cachedJson.isNullOrBlank()) {
            return GitHubFetchOutcome.Success(rawJson = cachedJson, etag = cachedEtag)
        }

        if (latestOutcome is RawHttpOutcome.Ok) {
            val parsed = AppUpdatePolicy.selectNewestStableRelease(
                rawJson = latestOutcome.body,
                currentVersion = installedVersion,
                installedVariant = installedVariant,
                isAccessibilityBuild = BuildConfig.AIRTEL_ACCESSIBILITY_BETA
            )
            // If /releases/latest returned a valid stable release (or is already up to date with a stable tag),
            // we are done without a second call. Otherwise query /releases to locate the newest stable release.
            val latestLooksStable = runCatching {
                val obj = org.json.JSONObject(latestOutcome.body)
                !obj.optBoolean("draft", false) &&
                    !obj.optBoolean("prerelease", false) &&
                    AppUpdatePolicy.isStableVersionTag(obj.optString("tag_name", ""))
            }.getOrDefault(false)

            if (parsed != null || latestLooksStable) {
                return GitHubFetchOutcome.Success(rawJson = latestOutcome.body, etag = latestOutcome.etag)
            }
        }

        // Never fire a second API call when already rate-limited (HTTP 403/429).
        if (latestOutcome is RawHttpOutcome.Failed && latestOutcome.isRateLimited) {
            return GitHubFetchOutcome.Failure(latestOutcome.message)
        }

        // Fallback to /releases list (e.g., if latest release was a pre-release or 404)
        val listOutcome = executeGitHubGet(
            url = AppUpdatePolicy.RELEASES_LIST_API_URL,
            ifNoneMatch = null
        )
        return when (listOutcome) {
            is RawHttpOutcome.Ok -> GitHubFetchOutcome.Success(listOutcome.body, listOutcome.etag)
            is RawHttpOutcome.NotModified -> {
                if (!cachedJson.isNullOrBlank()) {
                    GitHubFetchOutcome.Success(cachedJson, cachedEtag)
                } else {
                    GitHubFetchOutcome.Failure("Could not load GitHub release details.")
                }
            }
            is RawHttpOutcome.Failed -> GitHubFetchOutcome.Failure(listOutcome.message)
        }
    }

    private fun fetchLatestReleaseViaWeb(
        installedVersion: String,
        installedVariant: InstalledApkVariant
    ): WebFetchOutcome {
        val redirectProbe = probeLatestStableTagFromWebRedirect()
        val latestStableTag = when (redirectProbe) {
            is WebTagProbeResult.Found -> redirectProbe.tagName
            WebTagProbeResult.NetworkError -> {
                return WebFetchOutcome.NetworkFailure(
                    "Unable to reach GitHub. Check your internet connection."
                )
            }
            WebTagProbeResult.NotFound -> {
                when (val atomProbe = fetchNewestStableTagFromAtomFeed()) {
                    is WebTagProbeResult.Found -> atomProbe.tagName
                    WebTagProbeResult.NetworkError -> {
                        return WebFetchOutcome.NetworkFailure(
                            "Unable to reach GitHub. Check your internet connection."
                        )
                    }
                    WebTagProbeResult.NotFound -> null
                }
            }
        } ?: return WebFetchOutcome.Unresolved

        val versionName = AppUpdatePolicy.normalizeVersion(latestStableTag)
        val isAccessibilityBuild = BuildConfig.AIRTEL_ACCESSIBILITY_BETA
        if (!AppUpdatePolicy.isNewerVersion(versionName, installedVersion, isAccessibilityBuild)) {
            return WebFetchOutcome.Resolved(
                AppUpdatePolicy.buildUpToDateTagCacheJson(latestStableTag)
            )
        }

        // Discover the matching architecture APK and optional SHA-256 asset without api.github.com.
        var resolvedAssets: ParsedWebReleaseAssets? = fetchExpandedAssetsHtml(latestStableTag)
            ?.let { html ->
                AppUpdatePolicy.parseExpandedAssetsHtml(
                    html = html,
                    tagName = latestStableTag,
                    installedVariant = installedVariant,
                    isAccessibilityBuild = isAccessibilityBuild
                )
            }
        var apkSizeBytes = 0L

        if (resolvedAssets == null) {
            for (candidateName in AppUpdatePolicy.candidateApkAssetNames(latestStableTag, installedVariant, isAccessibilityBuild)) {
                val apkUrl = AppUpdatePolicy.releaseDownloadUrl(latestStableTag, candidateName)
                val probe = probeRemoteAssetMetadata(apkUrl)
                if (probe.exists) {
                    apkSizeBytes = probe.sizeBytes
                    val shaName = "sha256-$candidateName.sha256"
                    val shaUrlCandidate = AppUpdatePolicy.releaseDownloadUrl(latestStableTag, shaName)
                    val shaUrl = if (probeRemoteAssetMetadata(shaUrlCandidate).exists) {
                        shaUrlCandidate
                    } else {
                        null
                    }
                    resolvedAssets = ParsedWebReleaseAssets(
                        apkAssetName = AppUpdatePolicy.sanitizeApkFileName(
                            rawName = candidateName,
                            fallbackVersion = versionName,
                            variant = installedVariant,
                            isAccessibilityBuild = isAccessibilityBuild
                        ),
                        apkDownloadUrl = apkUrl,
                        sha256AssetUrl = shaUrl
                    )
                    break
                }
            }
        }

        val assets = resolvedAssets ?: return WebFetchOutcome.Unresolved
        if (apkSizeBytes <= 0L) {
            apkSizeBytes = probeRemoteAssetMetadata(assets.apkDownloadUrl).sizeBytes
        }

        val highlights = fetchChangelogHighlights(
            tagName = latestStableTag,
            versionName = versionName
        )

        val releaseInfo = GitHubReleaseInfo(
            tagName = latestStableTag,
            versionName = versionName,
            releaseTitle = "CLros Phone v$versionName",
            releaseNotes = highlights,
            publishedAt = "",
            apkAssetName = assets.apkAssetName,
            apkDownloadUrl = assets.apkDownloadUrl,
            apkSizeBytes = apkSizeBytes,
            sha256AssetUrl = assets.sha256AssetUrl,
            htmlUrl = AppUpdatePolicy.releaseTagHtmlUrl(latestStableTag),
            variant = installedVariant
        )
        return WebFetchOutcome.Resolved(AppUpdatePolicy.buildReleaseCacheJson(releaseInfo))
    }

    private fun probeLatestStableTagFromWebRedirect(): WebTagProbeResult {
        val methods = listOf("HEAD", "GET")
        var hadHttpResponse = false
        for (method in methods) {
            val result = runCatching {
                val url = AppUpdatePolicy.LATEST_RELEASE_WEB_URL
                if (!AppUpdatePolicy.isAllowedGitHubUrl(url)) {
                    return WebTagProbeResult.NotFound
                }
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = method
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", "CLrosPhone/${BuildConfig.VERSION_NAME} (Android)")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                }
                try {
                    val code = conn.responseCode
                    hadHttpResponse = true
                    if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                        code == HttpURLConnection.HTTP_MOVED_TEMP ||
                        code == HttpURLConnection.HTTP_SEE_OTHER ||
                        code == 307 ||
                        code == 308
                    ) {
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        val tag = AppUpdatePolicy.extractTagFromReleaseRedirectUrl(location)
                        if (tag != null && AppUpdatePolicy.isStableVersionTag(tag)) {
                            WebTagProbeResult.Found(tag)
                        } else {
                            WebTagProbeResult.NotFound
                        }
                    } else if (method == "HEAD" && (code == 405 || code == 501)) {
                        null // Retry once with GET
                    } else {
                        WebTagProbeResult.NotFound
                    }
                } finally {
                    conn.disconnect()
                }
            }
            if (result.isFailure) {
                return WebTagProbeResult.NetworkError
            }
            val value = result.getOrNull()
            if (value != null) return value
        }
        return if (hadHttpResponse) WebTagProbeResult.NotFound else WebTagProbeResult.NetworkError
    }

    private fun fetchNewestStableTagFromAtomFeed(): WebTagProbeResult {
        return runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = AppUpdatePolicy.RELEASES_ATOM_URL,
                acceptHeader = "application/atom+xml, application/xml, text/xml",
                ifNoneMatch = null
            )
            try {
                if (conn.responseCode in 200..299) {
                    val xml = conn.inputStream.bufferedReader().use { it.readText() }
                    val tag = AppUpdatePolicy.extractNewestStableTagFromAtom(xml)
                    if (tag != null) WebTagProbeResult.Found(tag) else WebTagProbeResult.NotFound
                } else {
                    WebTagProbeResult.NotFound
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            WebTagProbeResult.NetworkError
        }
    }

    private fun fetchExpandedAssetsHtml(tagName: String): String? {
        return runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = AppUpdatePolicy.expandedAssetsUrl(tagName),
                acceptHeader = "text/html,application/xhtml+xml",
                ifNoneMatch = null
            )
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun probeRemoteAssetMetadata(assetUrl: String): AssetProbeResult {
        if (!AppUpdatePolicy.isAllowedGitHubUrl(assetUrl)) return AssetProbeResult(exists = false)
        val headProbe = runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = assetUrl,
                acceptHeader = "application/octet-stream, */*",
                ifNoneMatch = null,
                method = "HEAD"
            )
            try {
                val code = conn.responseCode
                when {
                    code in 200..299 -> AssetProbeResult(
                        exists = true,
                        sizeBytes = conn.contentLengthLong.coerceAtLeast(0L)
                    )
                    code == 403 || code == 405 || code == 501 -> null // CDN may disallow HEAD; retry 1-byte Range GET
                    else -> AssetProbeResult(exists = false)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
        if (headProbe != null) return headProbe

        return runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = assetUrl,
                acceptHeader = "application/octet-stream, */*",
                ifNoneMatch = null,
                method = "GET",
                rangeHeader = "bytes=0-0"
            )
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_PARTIAL || code in 200..299) {
                    val totalFromRange = AppUpdatePolicy.parseContentRangeTotalBytes(
                        conn.getHeaderField("Content-Range")
                    )
                    val totalBytes = if (totalFromRange > 0L) {
                        totalFromRange
                    } else if (code == HttpURLConnection.HTTP_OK) {
                        conn.contentLengthLong.coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    AssetProbeResult(exists = true, sizeBytes = totalBytes)
                } else {
                    AssetProbeResult(exists = false)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(AssetProbeResult(exists = false))
    }

    private fun fetchChangelogHighlights(tagName: String, versionName: String): String {
        val candidateRefs = listOf(tagName, "main").distinct()
        for (ref in candidateRefs) {
            val markdown = runCatching {
                val conn = openValidatedHttpsConnection(
                    initialUrl = AppUpdatePolicy.rawChangelogUrl(ref),
                    acceptHeader = "text/plain, text/markdown",
                    ifNoneMatch = null
                )
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.bufferedReader().use { it.readText() }
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (!markdown.isNullOrBlank()) {
                val extracted = AppUpdatePolicy.extractChangelogSection(markdown, versionName)
                if (extracted.isNotBlank()) return extracted
            }
        }
        return ""
    }

    private sealed interface RawHttpOutcome {
        data class Ok(val body: String, val etag: String?) : RawHttpOutcome
        data object NotModified : RawHttpOutcome
        data class Failed(val message: String, val isRateLimited: Boolean = false) : RawHttpOutcome
    }

    private fun executeGitHubGet(url: String, ifNoneMatch: String?): RawHttpOutcome {
        return runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = url,
                acceptHeader = "application/vnd.github+json",
                ifNoneMatch = ifNoneMatch
            )
            try {
                val code = conn.responseCode
                when (code) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> RawHttpOutcome.NotModified
                    in 200..299 -> {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val etag = conn.getHeaderField("ETag")?.trim()
                        RawHttpOutcome.Ok(body = body, etag = etag)
                    }
                    403, 429 -> RawHttpOutcome.Failed(
                        message = "GitHub API rate limit reached. Please try again later.",
                        isRateLimited = true
                    )
                    404 -> RawHttpOutcome.Failed("No published release found yet.")
                    else -> RawHttpOutcome.Failed("GitHub returned HTTP $code.")
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            RawHttpOutcome.Failed("Unable to reach GitHub. Check your internet connection.")
        }
    }

    private fun fetchExpectedSha256(shaUrl: String): String? {
        if (!AppUpdatePolicy.isAllowedGitHubUrl(shaUrl)) return null
        return runCatching {
            val conn = openValidatedHttpsConnection(
                initialUrl = shaUrl,
                acceptHeader = "text/plain, application/octet-stream",
                ifNoneMatch = null
            )
            try {
                if (conn.responseCode in 200..299) {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    AppUpdatePolicy.parseSha256Text(text)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Opens an HTTPS connection while strictly validating the initial URL and EVERY HTTP redirect
     * target against [AppUpdatePolicy.isAllowedGitHubUrl].
     */
    private fun openValidatedHttpsConnection(
        initialUrl: String,
        acceptHeader: String,
        ifNoneMatch: String?,
        method: String = "GET",
        rangeHeader: String? = null
    ): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            if (!AppUpdatePolicy.isAllowedGitHubUrl(currentUrl)) {
                throw IOException("Blocked untrusted download host.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "CLrosPhone/${BuildConfig.VERSION_NAME} (Android)")
                setRequestProperty("Accept", acceptHeader)
                if (redirects == 0 && !ifNoneMatch.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
                if (!rangeHeader.isNullOrBlank()) {
                    setRequestProperty("Range", rangeHeader)
                }
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")?.trim()
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Invalid redirect response from GitHub.")
                }
                redirects++
                if (redirects > MAX_REDIRECTS) {
                    throw IOException("Too many redirects while contacting GitHub.")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
                continue
            }
            return conn
        }
    }

    private suspend fun downloadAndSaveApk(
        context: Context,
        release: GitHubReleaseInfo,
        expectedSha256: String?
    ): DownloadedApkRecord {
        val fileName = AppUpdatePolicy.sanitizeApkFileName(
            rawName = release.apkAssetName,
            fallbackVersion = release.versionName,
            variant = release.variant,
            isAccessibilityBuild = BuildConfig.AIRTEL_ACCESSIBILITY_BETA
        )
        val conn = openValidatedHttpsConnection(
            initialUrl = release.apkDownloadUrl,
            acceptHeader = "application/octet-stream",
            ifNoneMatch = null
        )
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("Download failed with HTTP $code.")
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes

            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                downloadToMediaStoreDownloadsClros(
                    context = context,
                    conn = conn,
                    release = release,
                    fileName = fileName,
                    totalBytes = totalBytes,
                    expectedSha256 = expectedSha256
                )
            } else {
                downloadToLegacyDownloadsClros(
                    context = context,
                    conn = conn,
                    release = release,
                    fileName = fileName,
                    totalBytes = totalBytes,
                    expectedSha256 = expectedSha256
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun downloadToMediaStoreDownloadsClros(
        context: Context,
        conn: HttpURLConnection,
        release: GitHubReleaseInfo,
        fileName: String,
        totalBytes: Long,
        expectedSha256: String?
    ): DownloadedApkRecord {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/${AppUpdatePolicy.DOWNLOAD_SUBFOLDER_NAME}"

        // Clean up any previous copy with the exact same name owned by this app
        runCatching {
            resolver.delete(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf(fileName, "$relativePath%")
            )
        }

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create APK file in ${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}.")

        var bytesRead = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            resolver.openOutputStream(itemUri, "w").use { out ->
                if (out == null) throw IOException("Could not open output stream for APK.")
                conn.inputStream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var lastEmitAt = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytesRead += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitAt >= 100L || (totalBytes > 0L && bytesRead >= totalBytes)) {
                            lastEmitAt = now
                            _uiState.update {
                                it.copy(
                                    status = AppUpdateStatus.Downloading(
                                        release = release,
                                        bytesDownloaded = bytesRead,
                                        totalBytes = totalBytes
                                    )
                                )
                            }
                        }
                    }
                    out.flush()
                }
            }

            if (bytesRead <= 0L) {
                throw IOException("Downloaded APK file was empty.")
            }

            verifyDigestOrThrow(release, expectedSha256, digest)

            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)

            return DownloadedApkRecord(
                versionName = release.versionName,
                variant = release.variant,
                fileName = fileName,
                contentUriString = itemUri.toString(),
                displayPath = "${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}/$fileName",
                sizeBytes = bytesRead
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun downloadToLegacyDownloadsClros(
        context: Context,
        conn: HttpURLConnection,
        release: GitHubReleaseInfo,
        fileName: String,
        totalBytes: Long,
        expectedSha256: String?
    ): DownloadedApkRecord {
        val hasLegacyWrite = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            AppUpdatePolicy.DOWNLOAD_SUBFOLDER_NAME
        )
        val targetDir = if (hasLegacyWrite && (publicDir.exists() || publicDir.mkdirs())) {
            publicDir
        } else {
            val appFallback = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                AppUpdatePolicy.DOWNLOAD_SUBFOLDER_NAME
            )
            appFallback.mkdirs()
            appFallback
        }

        val targetFile = File(targetDir, fileName)
        val tempFile = File(targetDir, "$fileName.part")
        if (tempFile.exists()) tempFile.delete()

        var bytesRead = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            FileOutputStream(tempFile).use { out ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var lastEmitAt = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytesRead += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitAt >= 100L || (totalBytes > 0L && bytesRead >= totalBytes)) {
                            lastEmitAt = now
                            _uiState.update {
                                it.copy(
                                    status = AppUpdateStatus.Downloading(
                                        release = release,
                                        bytesDownloaded = bytesRead,
                                        totalBytes = totalBytes
                                    )
                                )
                            }
                        }
                    }
                    out.flush()
                }
            }

            if (bytesRead <= 0L) {
                throw IOException("Downloaded APK file was empty.")
            }

            verifyDigestOrThrow(release, expectedSha256, digest)

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val fileUri = Uri.fromFile(targetFile)
            val displayPath = if (targetDir == publicDir) {
                "${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}/$fileName"
            } else {
                "Android/data/${context.packageName}/files/${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}/$fileName"
            }

            return DownloadedApkRecord(
                versionName = release.versionName,
                variant = release.variant,
                fileName = fileName,
                contentUriString = fileUri.toString(),
                displayPath = displayPath,
                sizeBytes = bytesRead
            )
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        }
    }

    private fun verifyDigestOrThrow(
        release: GitHubReleaseInfo,
        expectedSha256: String?,
        digest: MessageDigest
    ) {
        if (expectedSha256.isNullOrBlank()) return
        _uiState.update { it.copy(status = AppUpdateStatus.Verifying(release)) }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(expectedSha256, ignoreCase = true)) {
            throw IOException("APK checksum verification failed. Please retry download.")
        }
    }

    private fun findVerifiedExistingDownload(
        context: Context,
        release: GitHubReleaseInfo
    ): DownloadedApkRecord? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedVersion = prefs.getString(KEY_SAVED_VERSION, null)
        val savedVariant = InstalledApkVariant.fromAssetToken(prefs.getString(KEY_SAVED_VARIANT, null))
        val savedFileName = prefs.getString(KEY_SAVED_FILENAME, null)
        val savedUriStr = prefs.getString(KEY_SAVED_URI, null)
        val savedPath = prefs.getString(KEY_SAVED_PATH, null)
        val savedSize = prefs.getLong(KEY_SAVED_SIZE, 0L)

        if (savedVersion == release.versionName &&
            savedVariant == release.variant &&
            savedFileName == release.apkAssetName &&
            !savedUriStr.isNullOrBlank()
        ) {
            val uri = Uri.parse(savedUriStr)
            if (isUriReadable(context, uri)) {
                return DownloadedApkRecord(
                    versionName = savedVersion,
                    variant = savedVariant,
                    fileName = savedFileName,
                    contentUriString = savedUriStr,
                    displayPath = savedPath ?: "${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}/$savedFileName",
                    sizeBytes = savedSize
                )
            }
        }

        // Also probe MediaStore Downloads/Clros for the exact filename on Android 10+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/${AppUpdatePolicy.DOWNLOAD_SUBFOLDER_NAME}"
            runCatching {
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.SIZE),
                    "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ? AND ${MediaStore.Downloads.IS_PENDING} = 0",
                    arrayOf(release.apkAssetName, "$relativePath%"),
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        val size = cursor.getLong(1)
                        if (size > 0L) {
                            val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                            if (isUriReadable(context, uri)) {
                                return DownloadedApkRecord(
                                    versionName = release.versionName,
                                    variant = release.variant,
                                    fileName = release.apkAssetName,
                                    contentUriString = uri.toString(),
                                    displayPath = "${AppUpdatePolicy.DOWNLOAD_DISPLAY_FOLDER}/${release.apkAssetName}",
                                    sizeBytes = size
                                )
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    private fun isUriReadable(context: Context, uri: Uri): Boolean {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return false
            return runCatching {
                val file = File(path)
                file.exists() && file.length() > 0L
            }.getOrDefault(false)
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length != 0L
            } ?: false
        }.getOrDefault(false)
    }

    private fun saveDownloadedRecordPrefs(
        prefs: android.content.SharedPreferences,
        record: DownloadedApkRecord
    ) {
        prefs.edit()
            .putString(KEY_SAVED_VERSION, record.versionName)
            .putString(KEY_SAVED_VARIANT, record.variant.assetToken)
            .putString(KEY_SAVED_FILENAME, record.fileName)
            .putString(KEY_SAVED_URI, record.contentUriString)
            .putString(KEY_SAVED_PATH, record.displayPath)
            .putLong(KEY_SAVED_SIZE, record.sizeBytes)
            .apply()
    }

    private fun clearSavedDownloadPrefs(prefs: android.content.SharedPreferences) {
        prefs.edit()
            .remove(KEY_SAVED_VERSION)
            .remove(KEY_SAVED_VARIANT)
            .remove(KEY_SAVED_FILENAME)
            .remove(KEY_SAVED_URI)
            .remove(KEY_SAVED_PATH)
            .remove(KEY_SAVED_SIZE)
            .apply()
    }
}
