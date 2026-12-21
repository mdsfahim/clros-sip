package com.clros

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.clros.data.ContactItem
import com.clros.data.ContactPhoneEntry
import com.clros.data.SecureSessionStore
import com.clros.data.SipNotificationDisplayMode
import com.clros.data.T9SearchEngine
import com.clros.data.local.CallLogEntity
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.DetectedNewSimInfo
import com.clros.simbalance.PendingSimChangePrompt
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalancePackItem
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.simbalance.SimOperatorAuthStep
import com.clros.simbalance.SimOperatorAuthUiState
import com.clros.simbalance.cirkle.CirkleActionParseResult
import com.clros.simbalance.cirkle.CirkleBalanceParser
import com.clros.simbalance.gp.GpDashboardParseResult
import com.clros.simbalance.gp.GpDashboardParser
import com.clros.simbalance.gp.GpLineAccount
import com.clros.simbalance.mybl.MyBlBalanceParser
import com.clros.simbalance.robi.RobiActionParseResult
import com.clros.simbalance.robi.RobiBalanceParser
import com.clros.simbalance.robi.RobiLineAccount
import com.clros.simbalance.teletalk.TeletalkBalanceSummary
import com.clros.simbalance.teletalk.TeletalkHtmlParser
import com.clros.simbalance.teletalk.TeletalkLineAccount
import com.clros.sip.AppCallingMode
import com.clros.sip.CallConferenceState
import com.clros.sip.CallNetworkQuality
import com.clros.sip.CallOverlayStyleViews
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.ConferenceParticipant
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.NetworkQualityTier
import com.clros.sip.NetworkTelemetrySample
import com.clros.sip.SipAccountStatus
import com.clros.telecom.ScheduledCallReminderManager
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.DialerUiState
import com.clros.ui.components.AirtelAccessibilityConsentDialog
import com.clros.ui.components.SimBalanceDetailDialog
import com.clros.ui.components.SimOperatorAuthDialog
import com.clros.ui.components.SimOperatorPickerDialog
import com.clros.ui.screens.ActiveCallScreen
import com.clros.ui.screens.AppUpdateInfoCard
import com.clros.ui.screens.AppUpdatePopupDialog
import com.clros.ui.screens.BalanceSettingsScreen
import com.clros.ui.screens.CallingAccountsScreen
import com.clros.ui.screens.DialerMainScreen
import com.clros.ui.screens.FloatingOverlaySettingsScreen
import com.clros.ui.screens.ScheduleFilterIconButton
import com.clros.ui.screens.SettingsUpdateHighlightCard
import com.clros.ui.screens.TopSettingsOrUpdateIconButton
import com.clros.ui.theme.CLrosSipTheme
import android.Manifest
import com.clros.update.AppUpdateManager
import com.clros.update.AppUpdateNotifier
import com.clros.update.AppUpdatePolicy
import com.clros.update.AppUpdateStatus
import com.clros.update.AppUpdateUiState
import com.clros.update.DownloadedApkRecord
import com.clros.update.GitHubReleaseInfo
import com.clros.update.InstalledApkVariant
import com.clros.update.UpdateCheckSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CLros Phone", appName)
  }

  @Test
  fun `scheduled call reminder creates notification channel`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ScheduledCallReminderManager.ensureChannel(context)
    val nm = context.getSystemService(NotificationManager::class.java)
    assertNotNull(nm?.getNotificationChannel(ScheduledCallReminderManager.CHANNEL_ID))
  }

  @Test
  fun `app update notifier creates update notification channel`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AppUpdateNotifier.ensureChannel(context)
    val nm = context.getSystemService(NotificationManager::class.java)
    assertNotNull(nm?.getNotificationChannel(AppUpdateNotifier.CHANNEL_ID))
  }

  @Test
  fun `github release selector filters prereleases and matches exact installed architecture`() {
    val releasesJson = """
      [
        {
          "tag_name": "v1.3.0-beta1",
          "name": "CLros Phone v1.3.0-beta1",
          "draft": false,
          "prerelease": true,
          "body": "- Beta feature",
          "assets": [
            {
              "name": "CLros-Phone-v1.3.0-beta1-arm64-v8a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.3.0-beta1/CLros-Phone-v1.3.0-beta1-arm64-v8a-release.apk",
              "size": 25000000
            }
          ]
        },
        {
          "tag_name": "v1.2.5",
          "name": "CLros Phone v1.2.5",
          "draft": false,
          "prerelease": false,
          "body": "### Highlights\n- **Faster calling:** Improved audio.",
          "assets": [
            {
              "name": "CLros-Phone-v1.2.5-arm64-v8a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/CLros-Phone-v1.2.5-arm64-v8a-release.apk",
              "size": 24000000
            },
            {
              "name": "SHA256-CLros-Phone-v1.2.5-arm64-v8a-release.apk.sha256",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/SHA256-CLros-Phone-v1.2.5-arm64-v8a-release.apk.sha256",
              "size": 120
            },
            {
              "name": "CLros-Phone-v1.2.5-armeabi-v7a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/CLros-Phone-v1.2.5-armeabi-v7a-release.apk",
              "size": 21000000
            },
            {
              "name": "CLros-Phone-v1.2.5-universal-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/CLros-Phone-v1.2.5-universal-release.apk",
              "size": 34000000
            }
          ]
        }
      ]
    """.trimIndent()

    val arm64Release = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = releasesJson,
      currentVersion = "1.2.0",
      installedVariant = InstalledApkVariant.ARM64_V8A
    )
    assertNotNull(arm64Release)
    assertEquals("1.2.5", arm64Release?.versionName)
    assertEquals("CLros-Phone-v1.2.5-arm64-v8a-release.apk", arm64Release?.apkAssetName)
    assertEquals(InstalledApkVariant.ARM64_V8A, arm64Release?.variant)
    assertNotNull(arm64Release?.sha256AssetUrl)

    val arm32Release = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = releasesJson,
      currentVersion = "1.2.0",
      installedVariant = InstalledApkVariant.ARMEABI_V7A
    )
    assertEquals("CLros-Phone-v1.2.5-armeabi-v7a-release.apk", arm32Release?.apkAssetName)

    val universalRelease = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = releasesJson,
      currentVersion = "1.2.0",
      installedVariant = InstalledApkVariant.UNIVERSAL
    )
    assertEquals("CLros-Phone-v1.2.5-universal-release.apk", universalRelease?.apkAssetName)

    // Already up to date -> null
    assertNull(
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = releasesJson,
        currentVersion = "1.2.5",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )
    )
  }

  @Test
  fun `v1_2_3beta prerelease does not trigger update checker for stable users`() {
    val betaAndStableJson = """
      [
        {
          "tag_name": "v1.2.3beta",
          "name": "CLros Phone v1.2.3beta",
          "draft": false,
          "prerelease": true,
          "body": "### Highlights\n- Carrier balance beta",
          "assets": [
            {
              "name": "CLros-Phone-v1.2.3beta-arm64-v8a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.3beta/CLros-Phone-v1.2.3beta-arm64-v8a-release.apk",
              "size": 25000000
            }
          ]
        },
        {
          "tag_name": "v1.2.3beta",
          "name": "CLros Phone v1.2.3beta (misflagged)",
          "draft": false,
          "prerelease": false,
          "body": "### Highlights\n- Even if prerelease flag were false, beta tag is rejected",
          "assets": [
            {
              "name": "CLros-Phone-v1.2.3beta-arm64-v8a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.3beta/CLros-Phone-v1.2.3beta-arm64-v8a-release.apk",
              "size": 25000000
            }
          ]
        },
        {
          "tag_name": "v1.2.1",
          "name": "CLros Phone v1.2.1",
          "draft": false,
          "prerelease": false,
          "body": "### Highlights\n- Stable release",
          "assets": [
            {
              "name": "CLros-Phone-v1.2.1-arm64-v8a-release.apk",
              "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.1/CLros-Phone-v1.2.1-arm64-v8a-release.apk",
              "size": 24000000
            }
          ]
        }
      ]
    """.trimIndent()

    // Existing 1.2.1 stable user must NOT be prompted to update to 1.2.3beta
    assertNull(
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = betaAndStableJson,
        currentVersion = "1.2.1",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )
    )

    // Tester running 1.2.3beta must NOT be prompted to downgrade to 1.2.1
    assertNull(
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = betaAndStableJson,
        currentVersion = "1.2.3beta",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )
    )

    // When stable v1.2.3 ships later, tester on 1.2.3beta receives the stable upgrade
    val futureStableJson = """
      {
        "tag_name": "v1.2.3",
        "name": "CLros Phone v1.2.3",
        "draft": false,
        "prerelease": false,
        "body": "### Highlights\n- Final stable 1.2.3",
        "assets": [
          {
            "name": "CLros-Phone-v1.2.3-arm64-v8a-release.apk",
            "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.3/CLros-Phone-v1.2.3-arm64-v8a-release.apk",
            "size": 24500000
          }
        ]
      }
    """.trimIndent()
    val stableUpgrade = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = futureStableJson,
      currentVersion = "1.2.3beta",
      installedVariant = InstalledApkVariant.ARM64_V8A
    )
    assertNotNull(stableUpgrade)
    assertEquals("1.2.3", stableUpgrade?.versionName)

    // Stable 1.2.4 triggers update cleanly for both 1.2.1 and 1.2.3beta users
    val stable124Json = futureStableJson.replace("1.2.3", "1.2.4")
    assertEquals(
      "1.2.4",
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = stable124Json,
        currentVersion = "1.2.1",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )?.versionName
    )
    assertEquals(
      "1.2.4",
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = stable124Json,
        currentVersion = "1.2.3beta",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )?.versionName
    )
  }

  @Test
  fun `non-API cache json builders round-trip cleanly through selectNewestStableRelease`() {
    val notes = "• Rate-Limit-Free App Update Checker\n• Airtel (Cirkle) Unavailable"
    val shaUrl = "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.8/sha256-CLros-Phone-v1.2.8-arm64-v8a-release.apk.sha256"
    val release = GitHubReleaseInfo(
      tagName = "v1.2.8",
      versionName = "1.2.8",
      releaseTitle = "CLros Phone v1.2.8",
      releaseNotes = notes,
      publishedAt = "",
      apkAssetName = "CLros-Phone-v1.2.8-arm64-v8a-release.apk",
      apkDownloadUrl = "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.8/CLros-Phone-v1.2.8-arm64-v8a-release.apk",
      apkSizeBytes = 18_432_112L,
      sha256AssetUrl = shaUrl,
      htmlUrl = AppUpdatePolicy.releaseTagHtmlUrl("v1.2.8"),
      variant = InstalledApkVariant.ARM64_V8A
    )
    val cachedJson = AppUpdatePolicy.buildReleaseCacheJson(release)
    val roundTripped = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = cachedJson,
      currentVersion = "1.2.7.4",
      installedVariant = InstalledApkVariant.ARM64_V8A
    )
    assertNotNull(roundTripped)
    assertEquals("v1.2.8", roundTripped!!.tagName)
    assertEquals(18_432_112L, roundTripped.apkSizeBytes)
    assertEquals(notes, roundTripped.releaseNotes)
    assertEquals(shaUrl, roundTripped.sha256AssetUrl)

    val upToDateJson = AppUpdatePolicy.buildUpToDateTagCacheJson("v1.2.8")
    assertNull(
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = upToDateJson,
        currentVersion = "1.2.8",
        installedVariant = InstalledApkVariant.ARM64_V8A
      )
    )
  }

  @Test
  fun `top settings icon swaps to update icon when update is available`() {
    var clicked = 0
    composeTestRule.setContent {
      CLrosSipTheme {
        TopSettingsOrUpdateIconButton(hasUpdate = false, onClick = { clicked++ })
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_settings_gear_icon", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_update_icon", useUnmergedTree = true).assertDoesNotExist()
    composeTestRule.onNodeWithTag("open_settings_button").performClick()
    assertEquals(1, clicked)
  }

  @Test
  fun `top update icon displays when update is available`() {
    composeTestRule.setContent {
      CLrosSipTheme {
        TopSettingsOrUpdateIconButton(hasUpdate = true, onClick = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_update_icon", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_settings_gear_icon", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `app update info card shows download button and settings highlight banner`() {
    val sampleRelease = sampleReleaseInfo()
    var downloadClicked = false
    var githubClicked = false
    var bannerClicked = false
    composeTestRule.setContent {
      CLrosSipTheme {
        Column {
          SettingsUpdateHighlightCard(
            updateState = AppUpdateUiState(
              installedVersion = "1.2.0",
              installedVariant = InstalledApkVariant.ARM64_V8A,
              status = AppUpdateStatus.UpdateAvailable(sampleRelease)
            ),
            onClick = { bannerClicked = true }
          )
          AppUpdateInfoCard(
            updateState = AppUpdateUiState(
              installedVersion = "1.2.0",
              installedVariant = InstalledApkVariant.ARM64_V8A,
              status = AppUpdateStatus.UpdateAvailable(sampleRelease)
            ),
            onCheckForUpdates = {},
            onDownloadUpdate = { downloadClicked = true },
            onCancelDownload = {},
            onOpenGitHub = { githubClicked = true },
            onOpenInFiles = {}
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_update_banner_card").assertIsDisplayed().performClick()
    assertTrue(bannerClicked)
    composeTestRule.onNodeWithTag("app_info_github_button").assertIsDisplayed().performClick()
    assertTrue(githubClicked)
    composeTestRule.onNodeWithTag("app_info_download_update_button").assertIsDisplayed().performClick()
    assertTrue(downloadClicked)
  }

  @Test
  fun `app update info card shows github and open in files after download`() {
    val sampleRelease = sampleReleaseInfo()
    val downloaded = DownloadedApkRecord(
      versionName = sampleRelease.versionName,
      variant = sampleRelease.variant,
      fileName = sampleRelease.apkAssetName,
      contentUriString = "content://downloads/public_downloads/99",
      displayPath = "Download/Clros/${sampleRelease.apkAssetName}",
      sizeBytes = sampleRelease.apkSizeBytes
    )
    var githubClicked = false
    var openFilesClicked = false
    composeTestRule.setContent {
      CLrosSipTheme {
        AppUpdateInfoCard(
          updateState = AppUpdateUiState(
            installedVersion = "1.2.0",
            installedVariant = InstalledApkVariant.ARM64_V8A,
            status = AppUpdateStatus.ReadyToInstall(sampleRelease, downloaded)
          ),
          onCheckForUpdates = {},
          onDownloadUpdate = {},
          onCancelDownload = {},
          onOpenGitHub = { githubClicked = true },
          onOpenInFiles = { openFilesClicked = true }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_info_github_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("app_info_open_files_button").assertIsDisplayed().performClick()
    assertTrue(githubClicked)
    assertTrue(openFilesClicked)
  }

  @Test
  fun `app update popup shows github and open in files actions when downloaded`() {
    val sampleRelease = sampleReleaseInfo()
    val downloaded = DownloadedApkRecord(
      versionName = sampleRelease.versionName,
      variant = sampleRelease.variant,
      fileName = sampleRelease.apkAssetName,
      contentUriString = "content://downloads/public_downloads/99",
      displayPath = "Download/Clros/${sampleRelease.apkAssetName}",
      sizeBytes = sampleRelease.apkSizeBytes
    )
    var githubClicked = false
    var openFilesClicked = false

    composeTestRule.setContent {
      CLrosSipTheme {
        AppUpdatePopupDialog(
          updateState = AppUpdateUiState(
            installedVersion = "1.2.0",
            installedVariant = InstalledApkVariant.ARM64_V8A,
            status = AppUpdateStatus.ReadyToInstall(sampleRelease, downloaded),
            showLaunchPopup = true
          ),
          onDownload = {},
          onCancelDownload = {},
          onOpenGitHub = { githubClicked = true },
          onOpenInFiles = { openFilesClicked = true },
          onOpenAppInfo = {},
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_popup_github_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("update_popup_open_files_button").assertIsDisplayed().performClick()
    assertTrue(githubClicked)
    assertTrue(openFilesClicked)
  }

  @Test
  fun `schedule filter button hides badge when empty and invokes click`() {
    var clicked = false
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 0,
          onClick = { clicked = true }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recents_schedule_badge").assertDoesNotExist()
    composeTestRule.onNodeWithTag("recents_schedule_button").performClick()
    assertTrue(clicked)
  }

  @Test
  fun `schedule filter button shows count badge when schedules exist and caps at 99 plus`() {
    var clickedCount = 0
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 3,
          onClick = { clickedCount++ }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_badge", useUnmergedTree = true)
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("3")))
    composeTestRule.onNodeWithTag("recents_schedule_button").performClick()
    assertEquals(1, clickedCount)
  }

  @Test
  fun `schedule filter button caps large count badge at 99 plus`() {
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 120,
          onClick = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_badge", useUnmergedTree = true)
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("99+")))
  }

  private fun sampleReleaseInfo(): GitHubReleaseInfo = GitHubReleaseInfo(
    tagName = "v1.2.5",
    versionName = "1.2.5",
    releaseTitle = "CLros Phone v1.2.5",
    releaseNotes = "• Faster SIP calling and bug fixes.",
    publishedAt = "2026-12-10T00:00:00Z",
    apkAssetName = "CLros-Phone-v1.2.5-arm64-v8a-release.apk",
    apkDownloadUrl = "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/CLros-Phone-v1.2.5-arm64-v8a-release.apk",
    apkSizeBytes = 24_500_000L,
    sha256AssetUrl = "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.5/SHA256-CLros-Phone-v1.2.5-arm64-v8a-release.apk.sha256",
    htmlUrl = "https://github.com/mdsfahim/clros-sip/releases/tag/v1.2.5",
    variant = InstalledApkVariant.ARM64_V8A
  )

  @Test
  fun `avatar pill and neo brutalist overlays show calling and ringing instead of zero timer before pickup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dialing = CallUiState(
      phase = CallPhase.OUTGOING_CALLING,
      displayName = "Fahim",
      remoteNumber = "01712345678",
      isIncoming = false,
      isSimCall = false,
      accountSlot = 1,
      durationSeconds = 0,
      statusDetail = "Calling…"
    )
    val ringing = dialing.copy(statusDetail = "Ringing…")
    val answered = dialing.copy(phase = CallPhase.CONNECTED, durationSeconds = 7)

    // Avatar Pill
    val avatarBinding = CallOverlayStyleViews.create(
      context = context,
      style = FloatingOverlayStyle.DARK_AVATAR_PILL,
      isDark = true,
      onAnswer = {},
      onDeclineOrHangup = {},
      onToggleSpeaker = {}
    )
    avatarBinding.bind(dialing)
    val avatarDialingTexts = collectVisibleTexts(avatarBinding.outerView)
    assertTrue("Avatar Pill should show Calling… when dialing", avatarDialingTexts.contains("Calling…"))
    assertTrue("Avatar Pill must not show 00:00 while dialing", !avatarDialingTexts.contains("00:00"))

    avatarBinding.bind(ringing)
    assertTrue("Avatar Pill should update to Ringing…", collectVisibleTexts(avatarBinding.outerView).contains("Ringing…"))

    avatarBinding.bind(answered)
    assertTrue("Avatar Pill should show live timer after pickup", collectVisibleTexts(avatarBinding.outerView).contains("00:07"))
    avatarBinding.release()

    // Neo Brutalist
    val brutalBinding = CallOverlayStyleViews.create(
      context = context,
      style = FloatingOverlayStyle.NEO_BRUTALIST,
      isDark = false,
      onAnswer = {},
      onDeclineOrHangup = {},
      onToggleSpeaker = {}
    )
    brutalBinding.bind(dialing)
    val brutalDialingTexts = collectVisibleTexts(brutalBinding.outerView)
    assertTrue("Neo Brutalist should show CALLING · SIP1", brutalDialingTexts.contains("CALLING · SIP1"))
    assertTrue("Neo Brutalist must not show 00:00 while dialing", brutalDialingTexts.none { it.contains("00:00") })

    brutalBinding.bind(ringing)
    assertTrue("Neo Brutalist should update to RINGING · SIP1", collectVisibleTexts(brutalBinding.outerView).contains("RINGING · SIP1"))

    brutalBinding.bind(answered)
    assertTrue("Neo Brutalist should show live timer after pickup", collectVisibleTexts(brutalBinding.outerView).contains("00:07 · SIP1"))
    brutalBinding.release()
  }

  @Test
  fun `myBlBalanceParser parses balance summary packs loan expiry and auth tokens`() {
    val authJson = """
      {
        "status": "SUCCESS",
        "data": {
          "access_token": "tok_abc123",
          "refresh_token": "ref_xyz789",
          "msisdn": "8801911223344"
        },
        "message": "Login successful"
      }
    """.trimIndent()
    val tokens = MyBlBalanceParser.extractAuthTokens(authJson)
    assertNotNull(tokens)
    assertEquals("tok_abc123", tokens!!.accessToken)
    assertEquals("ref_xyz789", tokens.refreshToken)
    assertEquals("01911223344", tokens.normalizedMsisdn)

    val balanceJson = """
      {
        "data": {
          "connection_type": "Prepaid",
          "balance": {
            "remaining_balance": {
              "amount": "54.75",
              "expiry_date": "2027-01-15"
            }
          },
          "loan_balance": "15",
          "internet": [
            {"package_name": "4G Bonus", "remaining": 2048, "total": 4096, "unit": "MB", "expiry_date": "2026-12-20"},
            {"package_name": "Social Pack", "remaining": 2048, "total": 2048, "unit": "MB", "expiry_date": "2026-12-22"}
          ],
          "voice": {"remaining": "45", "unit": "Min"},
          "sms": {"remaining": "120", "unit": "SMS"}
        }
      }
    """.trimIndent()
    val summary = MyBlBalanceParser.parseBalanceDetails(balanceJson)
    assertNotNull(summary)
    assertEquals("৳ 54.75", summary!!.mainBalanceText)
    assertEquals("2027-01-15", summary.expiryText)
    assertEquals("Prepaid", summary.connectionType)
    assertEquals("৳ 15.00", summary.loanBalanceText)
    assertEquals("4.00 GB", summary.internetTotalText)
    assertEquals("45 Min", summary.voiceTotalText)
    assertEquals("120 SMS", summary.smsTotalText)
    assertTrue(summary.packs.size >= 2)
  }

  @Test
  fun `cirkleBalanceParser parses RSC action responses and dashboard metrics`() {
    val rscSendOtp = """
      0:["$@1",["build-id",null]]
      1:{"success":true,"ref":"otp-ref-987","message":"OTP sent"}
    """.trimIndent()
    val sendParsed = CirkleBalanceParser.parseActionResponse(rscSendOtp, 200)
    assertTrue(sendParsed is CirkleActionParseResult.Success)
    assertEquals("otp-ref-987", (sendParsed as CirkleActionParseResult.Success).payload.optString("ref"))

    val rscDashboard = """
      0:["$@1",["build-id",null]]
      1:{"success":true,"data":{"mainBalance":88.4,"balanceUnit":"৳","balanceValidity":"15 Mar 2027","internetBalance":3.5,"internetUnit":"GB","voiceBalance":90,"voiceUnit":"Mins","smsBalance":50,"smsUnit":"SMS","points":420,"loyaltyCategory":"Gold"}}
    """.trimIndent()
    val dash = CirkleBalanceParser.parseDashboard(rscDashboard)
    assertNotNull(dash)
    assertEquals("৳ 88.40", dash!!.mainBalanceDisplay)
    assertEquals("88.40", dash.plainMainBalanceAmount)
    assertEquals("15 Mar 2027", dash.balanceValidity)
    assertEquals("3.50 GB", dash.internetBalanceDisplay)
    assertEquals("90 Mins", dash.voiceBalanceDisplay)
    assertEquals("50 SMS", dash.smsBalanceDisplay)
    assertEquals(420, dash.points)
    assertEquals("Gold", dash.loyaltyCategory)
  }

  @Test
  fun `simOperatorAuthDialog shows banglalink password fallback and airtel otp step`() {
    var toggledToPassword = false
    composeTestRule.setContent {
      CLrosSipTheme {
        SimOperatorAuthDialog(
          state = SimOperatorAuthUiState(
            storageKey = "sub_1",
            slotIndex = 1,
            operator = BdSimOperator.BANGLALINK,
            step = SimOperatorAuthStep.ENTER_NUMBER,
            usePasswordFallback = false,
            phoneInput = "01911223344"
          ),
          onPhoneChange = {},
          onOtpChange = {},
          onPasswordChange = {},
          onSelectUsePassword = { toggledToPassword = it },
          onSendOtp = {},
          onVerifyOtp = {},
          onLoginWithPassword = {},
          onChangeNumber = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_operator_auth_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_auth_tab_otp").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_auth_tab_password").assertIsDisplayed().performClick()
    assertTrue("Banglalink dialog must allow switching to Password fallback", toggledToPassword)
    composeTestRule.onNodeWithTag("sim_auth_send_otp_button").assertIsDisplayed()
  }

  @Test
  fun `simBalanceDetailDialog renders main internet minutes sms expiry and active packs`() {
    val state = SimBalanceUiState(
      storageKey = "sub_2",
      subscriptionId = 2,
      slotIndex = 2,
      carrierLabel = "Banglalink 4G",
      operator = BdSimOperator.BANGLALINK,
      balanceAmount = "54.75",
      expiryDate = "2027-01-15",
      minutes = "45 Min",
      dataPack = "4.00 GB",
      smsPack = "120 SMS",
      extraSummary = "Prepaid • Loan: ৳ 15.00",
      accountMsisdn = "01911-223344",
      packs = listOf(
        SimBalancePackItem(
          title = "4G Bonus",
          amountText = "2.00 GB",
          subtitle = "of 4.00 GB",
          expiryText = "2026-12-20"
        )
      ),
      isSignedIn = true,
      status = SimBalanceStatus.READY
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        SimBalanceDetailDialog(
          state = state,
          onRefreshNow = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_balance_detail_main_value")
      .assertIsDisplayed()
      .assert(hasText("৳54.75"))
    composeTestRule.onNodeWithTag("sim_balance_metric_internet")
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("4.00 GB")))
    composeTestRule.onNodeWithTag("sim_balance_metric_minutes")
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("45 Min")))
    composeTestRule.onNodeWithTag("sim_balance_metric_sms")
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("120 SMS")))
    composeTestRule.onNodeWithTag("sim_balance_metric_expiry")
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("2027-01-15")))
    composeTestRule.onNodeWithTag("sim_balance_detail_packs").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_balance_switch_number").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_balance_sign_out").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `robi gp and teletalk json parsers decode payloads accurately`() {
    // Robi Next.js RSC action & dashboard payload
    val robiRsc = """
      0:["$@1",["build",null]]
      1:{"success":true,"data":{"mainBalance":78.25,"balanceUnit":"৳","balanceValidity":"15 Jan 2027","internetBalance":6.5,"internetUnit":"GB","voiceBalance":120,"voiceUnit":"Mins","smsBalance":40,"smsUnit":"SMS","points":310,"loyaltyCategory":"Dhonnobad"}}
    """.trimIndent()
    val robiAction = RobiBalanceParser.parseActionResponse(robiRsc)
    assertTrue(robiAction is RobiActionParseResult.Success)
    val robiDash = RobiBalanceParser.parseDashboard(robiRsc)
    assertNotNull(robiDash)
    assertEquals("78.25", robiDash!!.plainMainBalanceAmount)
    assertEquals("15 Jan 2027", robiDash.balanceValidity)
    assertEquals("6.50 GB", robiDash.internetBalanceDisplay)
    assertEquals("120 Mins", robiDash.voiceBalanceDisplay)
    assertEquals("40 SMS", robiDash.smsBalanceDisplay)
    assertEquals("Dhonnobad • 310 pts", robiDash.extraSummaryLine)

    // GP __NEXT_DATA__ dashboard HTML & summary round-trip
    val gpHtml = """
      <html><head></head><body>
      <script id="__NEXT_DATA__" type="application/json">
        {"props":{"pageProps":{"dashboard_basic_data":{"balance":42.80,"int_available":"3.25 GB","voice_available":55,"sms_available":15}}}}
      </script></body></html>
    """.trimIndent()
    val gpParsed = GpDashboardParser.parseDashboardHtml(
      pageHtml = gpHtml,
      accountTitle = "Prepaid Line",
      connectionType = "Prepaid"
    )
    assertTrue(gpParsed is GpDashboardParseResult.Success)
    val gpSummary = (gpParsed as GpDashboardParseResult.Success).summary
    assertEquals("42.80", gpSummary.plainMainBalanceAmount)
    assertEquals("3.25 GB", gpSummary.internetAvailable)
    assertEquals("55 Min", gpSummary.voiceDisplay)
    assertEquals("15 SMS", gpSummary.smsDisplay)
    assertEquals("Prepaid Line", gpSummary.accountTitle)
    assertEquals("Prepaid", gpSummary.connectionType)
    val gpRoundTrip = GpDashboardParser.summaryFromJson(GpDashboardParser.summaryToJson(gpSummary))
    assertEquals(gpSummary.mainBalance, gpRoundTrip?.mainBalance)
    assertEquals(gpSummary.internetAvailable, gpRoundTrip?.internetAvailable)

    // Teletalk JSON summary round-trip
    val ttSummary = TeletalkBalanceSummary(
      subscriberName = "Test User",
      mainBalance = "92.00 TK",
      mainValidTill = "31 Dec 2026",
      dataPackage = "5 GB Pack",
      remainingData = "3.10 GB",
      dataValidTill = "20 Dec 2026",
      fetchedAtMs = 5000L
    )
    val ttRestored = TeletalkHtmlParser.summaryFromJson(TeletalkHtmlParser.summaryToJson(ttSummary))
    assertNotNull(ttRestored)
    assertEquals("92.00", ttRestored!!.plainMainBalanceAmount)
    assertEquals("3.10 GB", ttRestored.cleanRemainingData)
  }

  @Test
  fun `robi gp and teletalk session models and cookie helpers enforce clean auth state`() {
    assertEquals(SimBalanceMode.ONLINE_API, SimBalanceMode.fromStoredOrNull("ONLINE_API"))
    assertEquals(SimBalanceMode.OFFLINE_USSD, SimBalanceMode.fromStoredOrNull("OFFLINE_USSD"))
    assertNull(SimBalanceMode.fromStoredOrNull("INVALID"))

    val robiConnected = RobiLineAccount(
      id = "sub_robi",
      msisdn = "01811223344",
      sessionCookie = "sid=abc123",
      sessionExpiresAtMs = System.currentTimeMillis() + 60_000L
    )
    assertTrue(robiConnected.isVerified)
    assertFalse(robiConnected.copy(sessionCookie = "").isVerified)

    val gpConnected = GpLineAccount(
      id = "sub_gp",
      msisdn = "01711223344",
      accessToken = "gp_tok_xyz",
      sessionCookie = "gp=1"
    )
    assertTrue(gpConnected.isConnected)
    assertFalse(gpConnected.copy(accessToken = "", sessionCookie = "").isConnected)

    val teletalkConnected = TeletalkLineAccount(
      id = "sub_tt",
      msisdn = "01511223344",
      password = "secret_teletalk_pass",
      sessionCookie = "tt_sess=ok"
    )
    assertTrue(teletalkConnected.isConnected)
    assertFalse(teletalkConnected.copy(sessionCookie = "", password = "").isConnected)
  }

  @Test
  fun `simOperatorPickerDialog shows inline offline online toggle for gp robi teletalk only`() {
    val sims = listOf(
      TelecomSimInfo(subscriptionId = 1, slotIndex = 1, displayName = "GP", carrierName = "Grameenphone", phoneAccountHandle = null),
      TelecomSimInfo(subscriptionId = 2, slotIndex = 2, displayName = "BL", carrierName = "Banglalink", phoneAccountHandle = null)
    )
    var selectedSlot1Mode: SimBalanceMode? = null
    composeTestRule.setContent {
      CLrosSipTheme {
        SimOperatorPickerDialog(
          activeSims = sims,
          draftOperators = mapOf(
            "sub_1" to BdSimOperator.GRAMEENPHONE,
            "sub_2" to BdSimOperator.BANGLALINK
          ),
          draftModes = mapOf("sub_1" to SimBalanceMode.OFFLINE_USSD),
          onSelectMode = { key, mode -> if (key == "sub_1") selectedSlot1Mode = mode },
          onSaveAndContinue = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_detected_op_1").assertIsDisplayed()
    // Manual operator selection chips must NOT exist
    composeTestRule.onNodeWithTag("sim_op_chip_1_ROBI").assertDoesNotExist()
    composeTestRule.onNodeWithTag("sim_op_chip_2_GRAMEENPHONE").assertDoesNotExist()

    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_offline").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_online").assertIsDisplayed().performClick()
    assertEquals(SimBalanceMode.ONLINE_API, selectedSlot1Mode)

    composeTestRule.onNodeWithTag("sim_detected_op_2").performScrollTo().assertIsDisplayed()
    // Banglalink does not have Offline/Online toggle
    composeTestRule.onNodeWithTag("sim_picker_slot_2_mode_toggle").assertDoesNotExist()
  }

  @Test
  fun `simOperatorPickerDialog shows robi myrobi chip disabled as unavailable while ussd stays active`() {
    val sims = listOf(
      TelecomSimInfo(subscriptionId = 1, slotIndex = 1, displayName = "Robi", carrierName = "Robi", phoneAccountHandle = null)
    )
    var selectedMode: SimBalanceMode? = null
    composeTestRule.setContent {
      CLrosSipTheme {
        SimOperatorPickerDialog(
          activeSims = sims,
          draftOperators = mapOf("sub_1" to BdSimOperator.ROBI),
          draftModes = mapOf("sub_1" to SimBalanceMode.OFFLINE_USSD),
          onSelectMode = { _, mode -> selectedMode = mode },
          onSaveAndContinue = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_detected_op_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_offline")
      .assertIsDisplayed()
      .assertIsEnabled()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_online")
      .assertIsDisplayed()
      .assertIsNotEnabled()
    composeTestRule.onNodeWithText("Unavailable").assertIsDisplayed()
    assertNull(selectedMode)
  }

  @Test
  fun `simOperatorPickerDialog shows unsupported badge with no manual override for foreign sim`() {
    val sims = listOf(
      TelecomSimInfo(
        subscriptionId = 9,
        slotIndex = 1,
        displayName = "AT&T",
        carrierName = "AT&T",
        mcc = "310",
        mnc = "410"
      )
    )
    composeTestRule.setContent {
      CLrosSipTheme {
        SimOperatorPickerDialog(
          activeSims = sims,
          draftOperators = emptyMap(),
          draftModes = emptyMap(),
          onSelectMode = { _, _ -> },
          onSaveAndContinue = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_detected_op_1")
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("Unsupported")))
    composeTestRule.onNodeWithTag("sim_op_chip_1_GRAMEENPHONE").assertDoesNotExist()
    composeTestRule.onNodeWithTag("sim_picker_slot_1_mode_toggle").assertDoesNotExist()
  }

  @Test
  fun `simOperatorAuthDialog shows direct password form for teletalk without otp tab`() {
    composeTestRule.setContent {
      CLrosSipTheme {
        SimOperatorAuthDialog(
          state = SimOperatorAuthUiState(
            storageKey = "sub_3",
            slotIndex = 1,
            operator = BdSimOperator.TELETALK,
            step = SimOperatorAuthStep.ENTER_NUMBER,
            usePasswordFallback = true,
            phoneInput = "01511223344",
            passwordInput = "mypass"
          ),
          onPhoneChange = {},
          onOtpChange = {},
          onPasswordChange = {},
          onSelectUsePassword = {},
          onSendOtp = {},
          onVerifyOtp = {},
          onLoginWithPassword = {},
          onChangeNumber = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_operator_auth_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_auth_tab_otp").assertDoesNotExist()
    composeTestRule.onNodeWithTag("sim_auth_phone_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_auth_password_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_auth_password_submit").assertIsDisplayed()
  }

  @Test
  fun `simBalanceDetailDialog preserves last balance and shows one tap ussd fallback when offline`() {
    var fallbackTriggered = false
    val state = SimBalanceUiState(
      storageKey = "sub_1",
      subscriptionId = 1,
      slotIndex = 1,
      carrierLabel = "Grameenphone",
      operator = BdSimOperator.GRAMEENPHONE,
      balanceMode = SimBalanceMode.ONLINE_API,
      balanceAmount = "61.20",
      dataPack = "2.50 GB",
      minutes = "30 Mins",
      smsPack = "20 SMS",
      isSignedIn = true,
      canFallbackToUssd = true,
      status = SimBalanceStatus.READY,
      errorMessage = "Network unavailable"
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        SimBalanceDetailDialog(
          state = state,
          onRefreshNow = {},
          onCheckViaUssdFallback = { fallbackTriggered = true },
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("sim_balance_detail_main_value")
      .assertIsDisplayed()
      .assert(hasText("৳61.20"))
    composeTestRule.onNodeWithTag("sim_balance_detail_ussd_fallback")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue("One-tap Check via USSD fallback must trigger callback", fallbackTriggered)
    composeTestRule.onNodeWithTag("sim_detail_mode_toggle")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_detail_op_ROBI").assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `activeCallScreen shows merge button and secondary swap banner when two calls are connected`() {
    var mergeClicked = false
    var swapClicked = false
    val state = CallUiState(
      phase = CallPhase.CONNECTED,
      remoteNumber = "01711000002",
      displayName = "Karim",
      accountSlot = 1,
      accountLabel = "SIP 1",
      isSimCall = false,
      durationSeconds = 42,
      conference = CallConferenceState(
        isConferenceActive = false,
        secondaryCallNumber = "01711000001",
        secondaryCallName = "Rahim",
        secondaryCallStatus = "On hold",
        hasSecondaryCall = true,
        isSecondaryRingingOrDialing = false,
        canAddCall = false,
        canMerge = true,
        canSwap = true,
        canManageParticipants = false
      )
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        ActiveCallScreen(
          state = state,
          onToggleMute = {},
          onToggleHold = {},
          onToggleSpeaker = {},
          onToggleKeypad = {},
          onToggleRecording = {},
          onAddCall = {},
          onMergeCalls = { mergeClicked = true },
          onSwapCalls = { swapClicked = true },
          onSendDtmf = {},
          onMinimize = {},
          onHangup = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("call_secondary_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("call_secondary_swap_button")
      .assertIsDisplayed()
      .performClick()
    assertTrue("Swap button must invoke onSwapCalls", swapClicked)

    composeTestRule.onNodeWithTag("call_merge_button")
      .assertIsDisplayed()
      .performClick()
    assertTrue("Merge button must invoke onMergeCalls", mergeClicked)
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `activeCallScreen shows manage conference pill and triggers separate and drop actions in sheet`() {
    var separatedId: String? = null
    var droppedId: String? = null
    val state = CallUiState(
      phase = CallPhase.CONNECTED,
      remoteNumber = "Rahim, Karim",
      displayName = "Conference call",
      accountSlot = 1,
      accountLabel = "Robi",
      isSimCall = true,
      durationSeconds = 95,
      conference = CallConferenceState(
        isConferenceActive = true,
        participants = listOf(
          ConferenceParticipant(
            id = "p1",
            number = "01711000001",
            displayName = "Rahim",
            isInConference = true,
            canSeparate = true,
            canDisconnect = true
          ),
          ConferenceParticipant(
            id = "p2",
            number = "01711000002",
            displayName = "Karim",
            isInConference = true,
            canSeparate = false,
            canDisconnect = true
          )
        ),
        canAddCall = true,
        canMerge = false,
        canSwap = false,
        canManageParticipants = true
      )
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        ActiveCallScreen(
          state = state,
          onToggleMute = {},
          onToggleHold = {},
          onToggleSpeaker = {},
          onToggleKeypad = {},
          onToggleRecording = {},
          onAddCall = {},
          onSeparateParticipant = { separatedId = it },
          onDisconnectParticipant = { droppedId = it },
          onSendDtmf = {},
          onMinimize = {},
          onHangup = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("call_manage_conference_button")
      .assertIsDisplayed()
      .performClick()

    composeTestRule.onNodeWithTag("conference_participants_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("conference_drop_p2")
      .assertIsDisplayed()
      .performClick()
    assertEquals("p2", droppedId)

    composeTestRule.onNodeWithTag("conference_separate_p1")
      .assertIsDisplayed()
      .performClick()
    assertEquals("p1", separatedId)
  }

  @Test
  fun `appUpdateManager persists dismissed popup across restarts until newer version arrives`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val prefs = context.getSharedPreferences("clros_app_update_prefs", Context.MODE_PRIVATE)
      prefs.edit().clear().commit()
      AppUpdateManager.resetInMemoryForTest()

      fun releaseJson(tag: String): String = """
        [
          {
            "tag_name": "$tag",
            "name": "CLros Phone $tag",
            "draft": false,
            "prerelease": false,
            "html_url": "https://github.com/mdsfahim/clros-sip/releases/tag/$tag",
            "body": "Bug fixes and improvements",
            "assets": [
              {
                "name": "CLros-Phone-$tag-arm64-v8a-release.apk",
                "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/$tag/CLros-Phone-$tag-arm64-v8a-release.apk",
                "size": 12345678
              },
              {
                "name": "CLros-Phone-$tag-armeabi-v7a-release.apk",
                "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/$tag/CLros-Phone-$tag-armeabi-v7a-release.apk",
                "size": 11345678
              },
              {
                "name": "CLros-Phone-$tag-universal-release.apk",
                "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/$tag/CLros-Phone-$tag-universal-release.apk",
                "size": 15345678
              }
            ]
          }
        ]
      """.trimIndent()

      prefs.edit()
        .putLong("last_check_at_millis", System.currentTimeMillis())
        .putString("cached_release_json", releaseJson("v9.9.8"))
        .commit()

      // First launch shows the popup
      val firstLaunch = AppUpdateManager.checkForUpdates(context, force = false, source = UpdateCheckSource.LAUNCH)
      assertTrue("First launch should show update popup", firstLaunch.showLaunchPopup)
      assertEquals("v9.9.8", firstLaunch.activeRelease?.tagName)

      // User clicks Later / dismisses popup
      AppUpdateManager.dismissLaunchPopup(context)
      assertFalse("Popup should close immediately after Later", AppUpdateManager.uiState.value.showLaunchPopup)

      // Simulate full cold app restart (clears in-memory state, keeps SharedPreferences)
      AppUpdateManager.resetInMemoryForTest()
      val secondLaunch = AppUpdateManager.checkForUpdates(context, force = false, source = UpdateCheckSource.LAUNCH)
      assertFalse("Dismissed release popup must stay hidden on subsequent launches", secondLaunch.showLaunchPopup)
      assertTrue("Top bar & Settings update indicators must stay available", secondLaunch.isUpdateAvailable)

      // Newer version v9.9.9 arrives -> popup is allowed once again
      prefs.edit()
        .putLong("last_check_at_millis", System.currentTimeMillis())
        .putString("cached_release_json", releaseJson("v9.9.9"))
        .commit()
      AppUpdateManager.resetInMemoryForTest()
      val newerLaunch = AppUpdateManager.checkForUpdates(context, force = false, source = UpdateCheckSource.LAUNCH)
      assertTrue("Newer release tag should show update popup once", newerLaunch.showLaunchPopup)
      assertEquals("v9.9.9", newerLaunch.activeRelease?.tagName)

      AppUpdateManager.resetInMemoryForTest()
      prefs.edit().clear().commit()
    }
  }

  @Test
  fun `appUpdateNotifier uses custom clros update glyph as notification small icon`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val nm = app.getSystemService(NotificationManager::class.java)
    nm.cancelAll()
    val shadowNm = Shadows.shadowOf(nm)

    val release = GitHubReleaseInfo(
      tagName = "v9.9.8",
      versionName = "9.9.8",
      releaseTitle = "CLros Phone v9.9.8",
      releaseNotes = "Improvements",
      publishedAt = "",
      htmlUrl = "https://github.com/mdsfahim/clros-sip/releases/tag/v9.9.8",
      apkAssetName = "CLros-Phone-v9.9.8-universal-release.apk",
      apkDownloadUrl = "https://github.com/mdsfahim/clros-sip/releases/download/v9.9.8/CLros-Phone-v9.9.8-universal-release.apk",
      apkSizeBytes = 12_345_678L,
      sha256AssetUrl = null,
      variant = InstalledApkVariant.UNIVERSAL
    )

    val posted = AppUpdateNotifier.showUpdateAvailableNotification(app, release)
    assertTrue("Notification should be posted when permission is granted", posted)
    val notification = shadowNm.getNotification(AppUpdateNotifier.NOTIFICATION_ID)
    assertNotNull("Update notification must exist", notification)
    assertEquals(R.drawable.ic_stat_app_update, notification.smallIcon.resId)
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `activeCallScreen opens network diagnostics graph with filter pills on SIP call`() {
    val sipState = CallUiState(
      phase = CallPhase.CONNECTED,
      callSessionId = 42L,
      remoteNumber = "01711000001",
      displayName = "Alice VoIP",
      isSimCall = false,
      durationSeconds = 18,
      networkQuality = CallNetworkQuality(
        tier = NetworkQualityTier.GOOD,
        bars = 3,
        mosScore = 4.1f,
        rttMs = 64,
        jitterMs = 12,
        packetLossPercent = 0.5f,
        uploadKbps = 48,
        downloadKbps = 48,
        codecLabel = "OPUS 48kHz",
        qualityHistory = listOf(
          NetworkTelemetrySample(elapsedSeconds = 15, rttMs = 48, jitterMs = 8, packetLossPercent = 0.0f),
          NetworkTelemetrySample(elapsedSeconds = 16, rttMs = 55, jitterMs = 10, packetLossPercent = 0.2f),
          NetworkTelemetrySample(elapsedSeconds = 17, rttMs = 64, jitterMs = 12, packetLossPercent = 0.5f)
        )
      )
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        ActiveCallScreen(
          state = sipState,
          onToggleMute = {},
          onToggleHold = {},
          onToggleSpeaker = {},
          onToggleKeypad = {},
          onToggleRecording = {},
          onAddCall = {},
          onSendDtmf = {},
          onMinimize = {},
          onHangup = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("active_call_network_quality_badge")
      .assertIsDisplayed()
      .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("network_quality_details_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("network_diagnostics_graph_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("network_diagnostics_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("diagnostics_scale_label").assert(hasText("Normalized"))

    composeTestRule.onNodeWithTag("diagnostics_filter_latency").performClick()
    composeTestRule.onNodeWithTag("diagnostics_scale_label").assert(hasText("0–120 ms"))

    composeTestRule.onNodeWithTag("diagnostics_filter_jitter").performClick()
    composeTestRule.onNodeWithTag("diagnostics_scale_label").assert(hasText("0–40 ms"))

    composeTestRule.onNodeWithTag("diagnostics_filter_loss").performClick()
    composeTestRule.onNodeWithTag("diagnostics_scale_label").assert(hasText("0–5%"))

    // Existing telemetry cards remain intact inside the sheet
    composeTestRule.onNodeWithTag("metric_latency_value").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("metric_packet_loss_value").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("metric_jitter_value").performScrollTo().assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `activeCallScreen hides RTP graph and shows carrier signal status card on SIM call`() {
    val simState = CallUiState(
      phase = CallPhase.CONNECTED,
      callSessionId = 43L,
      remoteNumber = "01711000002",
      displayName = "Bob SIM",
      isSimCall = true,
      durationSeconds = 25,
      networkQuality = CallNetworkQuality(
        tier = NetworkQualityTier.EXCELLENT,
        bars = 4
      )
    )

    composeTestRule.setContent {
      CLrosSipTheme {
        ActiveCallScreen(
          state = simState,
          onToggleMute = {},
          onToggleHold = {},
          onToggleSpeaker = {},
          onToggleKeypad = {},
          onToggleRecording = {},
          onAddCall = {},
          onSendDtmf = {},
          onMinimize = {},
          onHangup = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("active_call_network_quality_badge")
      .assertIsDisplayed()
      .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("network_quality_details_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("carrier_signal_status_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("network_diagnostics_graph_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("metric_latency_value").assertDoesNotExist()
  }

  @Test
  fun `floatingOverlaySettingsScreen preserves switch ON and shows awaiting permission guidance`() {
    var toggledTo: Boolean? = null
    composeTestRule.setContent {
      CLrosSipTheme {
        FloatingOverlaySettingsScreen(
          hasOverlayPermission = false,
          isFloatingOverlayEnabled = true,
          selectedStyle = FloatingOverlayStyle.CLASSIC_PILL,
          selectedThemeMode = FloatingOverlayThemeMode.SYSTEM,
          onBack = {},
          onToggleFloatingOverlay = { toggledTo = it },
          onRequestOverlayPermission = {},
          onRecheckPermission = {},
          onOpenOverlayStyle = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("floating_overlay_enable_switch", useUnmergedTree = true).assertIsOn()
    composeTestRule.onNodeWithText("Saved ON • Grant Display over other apps below to resume automatically")
      .assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_overlay_enable_card").performClick()
    assertEquals(false, toggledTo)
  }

  @Test
  fun `airtelAccessibilityConsentDialog shows disclosure restricted settings tip and actions`() {
    var openedAccessibility = false
    var openedAppInfo = false
    var dismissed = false
    composeTestRule.setContent {
      CLrosSipTheme {
        AirtelAccessibilityConsentDialog(
          slotIndex = 2,
          onOpenAccessibilitySettings = { openedAccessibility = true },
          onOpenAppInfoSettings = { openedAppInfo = true },
          onDismiss = { dismissed = true },
          showRestrictedSettingsTip = true
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("airtel_accessibility_consent_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("airtel_consent_restricted_tip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("airtel_consent_open_app_info").performClick()
    composeTestRule.onNodeWithTag("airtel_consent_open_accessibility").performClick()
    composeTestRule.onNodeWithTag("airtel_consent_cancel").performClick()
    assertTrue(openedAppInfo)
    assertTrue(openedAccessibility)
    assertTrue(dismissed)
  }

  @Test
  fun `airtelOfflineDetailDialog renders all five metrics and accessibility status`() {
    val airtelState = SimBalanceUiState(
      storageKey = "sub_2",
      subscriptionId = 2,
      slotIndex = 2,
      carrierLabel = "Airtel",
      operator = BdSimOperator.AIRTEL,
      balanceMode = SimBalanceMode.OFFLINE_USSD,
      balanceAmount = "24.70",
      expiryDate = "01-01-27",
      minutes = "49",
      dataPack = "6.95 GB",
      smsPack = "0",
      status = SimBalanceStatus.READY
    )
    composeTestRule.setContent {
      CLrosSipTheme {
        SimBalanceDetailDialog(
          state = airtelState,
          onRefreshNow = {},
          onDismiss = {},
          isAirtelAccessibilityEnabled = true
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sim_balance_detail_main_value").assert(hasText("৳24.70"))
    composeTestRule.onNodeWithTag("sim_balance_metric_internet").assert(hasAnyDescendant(hasText("6.95 GB")))
    composeTestRule.onNodeWithTag("sim_balance_metric_minutes").assert(hasAnyDescendant(hasText("49 min")))
    composeTestRule.onNodeWithTag("sim_balance_metric_sms").assert(hasAnyDescendant(hasText("0 SMS")))
    composeTestRule.onNodeWithTag("sim_balance_metric_expiry").assert(hasAnyDescendant(hasText("01-01-27")))
    if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
      composeTestRule.onNodeWithTag("sim_detail_airtel_accessibility_note").assertIsDisplayed()
    }
  }

  @Test
  fun `balanceSettingsScreen switches SIP notification detail and SIM notification balance toggles`() {
    var selectedMode = SipNotificationDisplayMode.PROVIDER_NAME
    var showSimOnNotif = true
    var includeSimPacks = false
    composeTestRule.setContent {
      var modeState by remember { mutableStateOf(SipNotificationDisplayMode.PROVIDER_NAME) }
      var simNotifState by remember { mutableStateOf(true) }
      var includePacksState by remember { mutableStateOf(false) }
      CLrosSipTheme {
        BalanceSettingsScreen(
          callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
          sipFeatureEnabled = true,
          universalSipBalanceEnabled = false,
          sipNotificationDisplayMode = modeState,
          simBalanceEnabled = true,
          simBalanceStates = emptyList(),
          showSimBalanceOnNotification = simNotifState,
          includeSimPacksOnNotification = includePacksState,
          onBack = {},
          onToggleUniversalSipBalance = {},
          onSetSipNotificationDisplayMode = {
            selectedMode = it
            modeState = it
          },
          onToggleSimBalance = {},
          onToggleShowSimBalanceOnNotification = {
            showSimOnNotif = it
            simNotifState = it
          },
          onToggleIncludeSimPacksOnNotification = {
            includeSimPacks = it
            includePacksState = it
          },
          onOpenSimOperatorPicker = {},
          onRefreshSimBalance = {},
          onOpenSimBalanceDetail = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("balance_settings_sip_notif_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("notif_display_mode_off").performClick()
    assertEquals(SipNotificationDisplayMode.OFF, selectedMode)
    composeTestRule.onNodeWithTag("notif_display_mode_balance").performClick()
    assertEquals(SipNotificationDisplayMode.BALANCE, selectedMode)
    composeTestRule.onNodeWithTag("notif_display_mode_provider").performClick()
    assertEquals(SipNotificationDisplayMode.PROVIDER_NAME, selectedMode)

    composeTestRule.onNodeWithTag("settings_sim_notif_balance_row").performScrollTo().assertIsDisplayed()
    if (com.clros.util.DeviceCapabilities.hasCellularTelephony(ApplicationProvider.getApplicationContext())) {
      composeTestRule.onNodeWithTag("settings_sim_notif_packs_row").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("settings_sim_notif_packs_row").performClick()
      assertTrue(includeSimPacks)
      composeTestRule.onNodeWithTag("settings_sim_notif_balance_row").performClick()
      assertFalse(showSimOnNotif)
    }
  }

  @Test
  fun `secureSessionStore migrates legacy notification boolean and persists SIP and SIM notification prefs`() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    val store = SecureSessionStore(context)
    // Default when unset is PROVIDER_NAME, SIM balance ON, packs OFF
    assertEquals(SipNotificationDisplayMode.PROVIDER_NAME, store.getSipNotificationDisplayMode())
    assertTrue(store.isShowSimBalanceOnNotification())
    assertFalse(store.isIncludeSimPacksOnNotification())

    // Legacy boolean false -> OFF when mode key has not been written yet
    val prefsField = SecureSessionStore::class.java.getDeclaredField("prefs").apply { isAccessible = true }
    val prefs = prefsField.get(store) as android.content.SharedPreferences
    prefs.edit()
      .remove("pref_sip_notification_display_mode_v1")
      .putBoolean("pref_show_provider_name_on_notification_v1", false)
      .commit()
    assertEquals(SipNotificationDisplayMode.OFF, store.getSipNotificationDisplayMode())

    // Persists explicit BALANCE choice and SIM notification toggles
    store.setSipNotificationDisplayMode(SipNotificationDisplayMode.BALANCE)
    assertEquals(SipNotificationDisplayMode.BALANCE, store.getSipNotificationDisplayMode())
    store.setShowSimBalanceOnNotification(false)
    assertFalse(store.isShowSimBalanceOnNotification())
    store.setIncludeSimPacksOnNotification(true)
    assertTrue(store.isIncludeSimPacksOnNotification())
  }

  @Test
  fun `appUpdatePolicy ignores beta and WithAccessability tags and never matches accessibility asset for universal`() {
    val jsonWithBetaAndAccessibility = """
      [
        {
          "tag_name": "v1.2.9.4WithAccessability",
          "prerelease": true,
          "draft": false,
          "assets": [
            {"name": "CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.9.4WithAccessability/CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk", "size": 20000000}
          ]
        },
        {
          "tag_name": "v1.2.9.4",
          "prerelease": false,
          "draft": false,
          "assets": [
            {"name": "CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.9.4/CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk", "size": 20000000},
            {"name": "CLros-Phone-v1.2.9.4-universal-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.9.4/CLros-Phone-v1.2.9.4-universal-release.apk", "size": 20000000}
          ]
        }
      ]
    """.trimIndent()

    // A beta/WithAccessability tag is never detected as an update
    assertNull(
      AppUpdatePolicy.selectNewestStableRelease(
        rawJson = """[{"tag_name":"v1.2.9.4WithAccessability","prerelease":false,"draft":false,"assets":[{"name":"CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk","browser_download_url":"https://github.com/mdsfahim/clros-sip/releases/download/v1.2.9.4WithAccessability/app.apk","size":100}]}]""",
        currentVersion = "1.2.9beta",
        installedVariant = InstalledApkVariant.UNIVERSAL
      )
    )

    // Stable v1.2.9.4 picks only the clean universal APK for Standard builds
    val stable = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = jsonWithBetaAndAccessibility,
      currentVersion = "1.2.9.3",
      installedVariant = InstalledApkVariant.UNIVERSAL,
      isAccessibilityBuild = false
    )
    assertNotNull(stable)
    assertEquals("1.2.9.4", stable?.versionName)
    assertEquals("CLros-Phone-v1.2.9.4-universal-release.apk", stable?.apkAssetName)

    // Accessibility installs match ONLY the WithAccessability APK and ignore clean Standard APKs
    val accessibility = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = jsonWithBetaAndAccessibility,
      currentVersion = "1.2.9.3WithAccessability",
      installedVariant = InstalledApkVariant.UNIVERSAL,
      isAccessibilityBuild = true
    )
    assertNotNull(accessibility)
    assertEquals("1.2.9.4", accessibility?.versionName)
    assertEquals("CLros-Phone-v1.2.9.4WithAccessability-universal-release.apk", accessibility?.apkAssetName)
  }

  @Test
  fun `6-APK release JSON routes all 3 ABIs across Standard and Accessibility tracks without update loops`() {
    val sixApkJson = """
      [
        {
          "tag_name": "v1.2.10.2",
          "name": "CLros Phone v1.2.10.2",
          "draft": false,
          "prerelease": false,
          "body": "### Highlights\n- **Encrypted Backup & Restore in Settings:** Full details omitted in app.",
          "assets": [
            {"name": "CLros-Phone-v1.2.10.2-arm64-v8a-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-arm64-v8a-release.apk", "size": 24000000},
            {"name": "CLros-Phone-v1.2.10.2-armeabi-v7a-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-armeabi-v7a-release.apk", "size": 22000000},
            {"name": "CLros-Phone-v1.2.10.2-universal-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-universal-release.apk", "size": 34000000},
            {"name": "CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk", "size": 24100000},
            {"name": "CLros-Phone-v1.2.10.2WithAccessability-armeabi-v7a-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-armeabi-v7a-release.apk", "size": 22100000},
            {"name": "CLros-Phone-v1.2.10.2WithAccessability-universal-release.apk", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-universal-release.apk", "size": 34100000},
            {"name": "SHA256-CLros-Phone-v1.2.10.2-arm64-v8a-release.apk.sha256", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/SHA256-CLros-Phone-v1.2.10.2-arm64-v8a-release.apk.sha256", "size": 100},
            {"name": "SHA256-CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk.sha256", "browser_download_url": "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.10.2/SHA256-CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk.sha256", "size": 100}
          ]
        }
      ]
    """.trimIndent()

    for (variant in InstalledApkVariant.entries) {
      val std = AppUpdatePolicy.selectNewestStableRelease(
        rawJson = sixApkJson,
        currentVersion = "1.2.10beta",
        installedVariant = variant,
        isAccessibilityBuild = false
      )
      assertNotNull(std)
      assertEquals("CLros-Phone-v1.2.10.2-${variant.assetToken}-release.apk", std!!.apkAssetName)
      assertEquals("• Encrypted Backup & Restore in Settings", std.releaseNotes)

      val acc = AppUpdatePolicy.selectNewestStableRelease(
        rawJson = sixApkJson,
        currentVersion = "1.2.10betaWithAccessability",
        installedVariant = variant,
        isAccessibilityBuild = true
      )
      assertNotNull(acc)
      assertEquals("CLros-Phone-v1.2.10.2WithAccessability-${variant.assetToken}-release.apk", acc!!.apkAssetName)
      assertEquals("• Encrypted Backup & Restore in Settings", acc.releaseNotes)

      // Matching 1.2.10.2WithAccessability must report up to date (null)
      assertNull(
        AppUpdatePolicy.selectNewestStableRelease(
          rawJson = sixApkJson,
          currentVersion = "1.2.10.2WithAccessability",
          installedVariant = variant,
          isAccessibilityBuild = true
        )
      )
    }

    val accArm64 = AppUpdatePolicy.selectNewestStableRelease(
      rawJson = sixApkJson,
      currentVersion = "1.2.9.4WithAccessability",
      installedVariant = InstalledApkVariant.ARM64_V8A,
      isAccessibilityBuild = true
    )!!
    assertTrue(accArm64.sha256AssetUrl!!.contains("WithAccessability-arm64-v8a"))
  }

  @Test
  fun `sip status collapsed and expanded RemoteViews inflate safely with divider and sim row`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val parent = LinearLayout(context)

    val collapsed = RemoteViews(context.packageName, R.layout.notification_sip_status_collapsed).apply {
      setViewVisibility(R.id.sip_notif_header_icon, View.VISIBLE)
      setImageViewResource(R.id.sip_notif_header_icon, R.drawable.ic_sip_status_online)
      setTextViewText(R.id.sip_notif_title, "CLros Phone • Office (Online)")
      setViewVisibility(R.id.sip_notif_single_body, View.VISIBLE)
      setTextViewText(R.id.sip_notif_single_body, "09649****69 • Amber IT")
    }
    val inflatedCollapsed = collapsed.apply(context, parent)
    assertNotNull(inflatedCollapsed)
    assertEquals(
      "CLros Phone • Office (Online)",
      inflatedCollapsed.findViewById<TextView>(R.id.sip_notif_title)?.text?.toString()
    )

    val expanded = RemoteViews(context.packageName, R.layout.notification_sip_status_expanded).apply {
      setViewVisibility(R.id.sip_big_header_icon, View.VISIBLE)
      setImageViewResource(R.id.sip_big_header_icon, R.drawable.ic_sip_status_online)
      setTextViewText(R.id.sip_big_title, "CLros Phone • Office (Online)")
      setViewVisibility(R.id.sip_big_single_body, View.VISIBLE)
      setTextViewText(R.id.sip_big_single_body, "09649****69 • Amber IT")
      setViewVisibility(R.id.sim_big_divider, View.VISIBLE)
      setViewVisibility(R.id.sim_big_row_1, View.VISIBLE)
      setImageViewResource(R.id.sim_big_row_1_icon, R.drawable.ic_sim_notification_status)
      setTextViewText(R.id.sim_big_row_1_text, "Banglalink • ৳24.70")
    }
    val inflatedExpanded = expanded.apply(context, parent)
    assertNotNull(inflatedExpanded)
    val divider = inflatedExpanded.findViewById<ImageView>(R.id.sim_big_divider)
    assertNotNull(divider)
    assertEquals(View.VISIBLE, divider?.visibility)
    assertEquals(
      "Banglalink • ৳24.70",
      inflatedExpanded.findViewById<TextView>(R.id.sim_big_row_1_text)?.text?.toString()
    )
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `dialerMainScreen keeps Today anchored on async hydration and active Phone tab scrolls back to Today`() {
    val now = System.currentTimeMillis()
    val yesterdayLogs = (1..12).map { idx ->
      CallLogEntity(
        id = idx.toLong(),
        number = "017100000${10 + idx}",
        displayName = "Yesterday Contact $idx",
        direction = "INCOMING",
        durationSeconds = 30,
        statusLabel = "0m 30s",
        timestampMillis = now - 86_400_000L - (idx * 60_000L),
        accountSlot = 1
      )
    }
    val todayLogs = (1..4).map { idx ->
      CallLogEntity(
        id = -100L - idx,
        number = "018100000${10 + idx}",
        displayName = "Today Contact $idx",
        direction = "OUTGOING",
        durationSeconds = 15,
        statusLabel = "0m 15s",
        timestampMillis = now - (idx * 60_000L),
        accountSlot = 1
      )
    }

    val logsState = mutableStateOf(yesterdayLogs)
    composeTestRule.setContent {
      CLrosSipTheme {
        DialerMainScreen(
          uiState = DialerUiState(
            callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            isDialpadOpen = false
          ),
          accountStatus = SipAccountStatus(),
          accounts = emptyList(),
          accountStates = emptyList(),
          activeSims = emptyList(),
          callLogs = logsState.value,
          contacts = emptyList(),
          onSelectTab = {},
          onSelectCallHistoryFilter = {},
          onToggleEditMode = {},
          onToggleLogGroupSelection = {},
          onToggleSelectAllLogs = {},
          onDeleteSelectedLogs = {},
          onCallClick = { _, _ -> },
          onOpenCallDetails = {},
          onOpenContactDetails = {},
          onSearchQueryChange = {},
          onRequestSyncContacts = {},
          onOpenAddContact = {},
          onEditContact = {},
          onDeleteContact = {},
          onOpenDialpad = {},
          onCloseDialpad = {},
          onDialDigit = {},
          onDialBackspace = {},
          onDialClear = {},
          onFillDialpadNumber = {},
          onCallSimFromDialpad = {},
          onCallFromDialpad = {},
          onAddSipAccountFromDialpad = {},
          onDismissSipSwipeHint = {},
          onToggleAccountPaused = {},
          onOpenCallingAccounts = {},
          onOpenSettings = {},
          onRequestSetDefaultDialer = {},
          onEditBeforeCalling = {},
          onAddToExistingContact = {},
          onToggleContactFavorite = {},
          onAddToBlocklist = { _, _ -> },
          onDeleteCallLogGroup = {},
          onNotify = {}
        )
      }
    }

    // Frame 1 shows Yesterday; once Today's logs hydrate asynchronously, Today MUST stay at the top
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("call_history_date_header_Yesterday").assertIsDisplayed()

    logsState.value = todayLogs + yesterdayLogs
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("call_history_date_header_Today").assertIsDisplayed()

    // User manually scrolls down away from Today -> tapping active Phone tab smooth-scrolls back to Today
    composeTestRule.onNodeWithTag("recents_call_log_list").performTouchInput {
      swipeUp()
      swipeUp()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tab_phone").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("call_history_date_header_Today").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `t9 suggestions render strictly below tabs bottom line and strictly above docked dialpad`() {
    val contacts = (1..15).map { idx ->
      val num = "017100000${10 + idx}"
      ContactItem(
        id = "c_$idx",
        name = "T9 Caller $idx",
        phoneNumber = num,
        phoneNumbers = listOf(ContactPhoneEntry(num, "Mobile"))
      )
    }
    val matches = T9SearchEngine.search("0171", contacts)

    composeTestRule.setContent {
      CLrosSipTheme {
        DialerMainScreen(
          uiState = DialerUiState(
            callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            isDialpadOpen = true,
            dialedNumber = "0171",
            dialpadHeightScale = 1.0f
          ),
          accountStatus = SipAccountStatus(),
          accounts = emptyList(),
          accountStates = emptyList(),
          activeSims = emptyList(),
          callLogs = emptyList(),
          contacts = contacts,
          t9Matches = matches,
          onSelectTab = {},
          onSelectCallHistoryFilter = {},
          onToggleEditMode = {},
          onToggleLogGroupSelection = {},
          onToggleSelectAllLogs = {},
          onDeleteSelectedLogs = {},
          onCallClick = { _, _ -> },
          onOpenCallDetails = {},
          onOpenContactDetails = {},
          onSearchQueryChange = {},
          onRequestSyncContacts = {},
          onOpenAddContact = {},
          onEditContact = {},
          onDeleteContact = {},
          onOpenDialpad = {},
          onCloseDialpad = {},
          onDialDigit = {},
          onDialBackspace = {},
          onDialClear = {},
          onFillDialpadNumber = {},
          onCallSimFromDialpad = {},
          onCallFromDialpad = {},
          onAddSipAccountFromDialpad = {},
          onDismissSipSwipeHint = {},
          onToggleAccountPaused = {},
          onOpenCallingAccounts = {},
          onOpenSettings = {},
          onRequestSetDefaultDialer = {},
          onEditBeforeCalling = {},
          onAddToExistingContact = {},
          onToggleContactFavorite = {},
          onAddToBlocklist = { _, _ -> },
          onDeleteCallLogGroup = {},
          onNotify = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tabs_bottom_divider").assertDoesNotExist()
    val tabsRowBounds = composeTestRule.onNodeWithTag("tabs_row").fetchSemanticsNode().boundsInRoot
    val tabPhoneBounds = composeTestRule.onNodeWithTag("tab_phone").fetchSemanticsNode().boundsInRoot
    val t9ContainerBounds = composeTestRule.onNodeWithTag("t9_suggestions_container").fetchSemanticsNode().boundsInRoot
    val firstRowBounds = composeTestRule.onNodeWithTag("t9_suggestion_row_c_1").fetchSemanticsNode().boundsInRoot
    val dialpadBounds = composeTestRule.onNodeWithTag("dialpad_sheet").fetchSemanticsNode().boundsInRoot

    assertTrue(tabsRowBounds.bottom >= tabPhoneBounds.bottom - 1f)
    assertTrue(t9ContainerBounds.top >= tabsRowBounds.bottom - 1f)
    assertTrue(firstRowBounds.top >= tabsRowBounds.bottom - 1f)
    assertTrue(t9ContainerBounds.bottom <= dialpadBounds.top + 1f)
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `t9 suggestions remain below visible top banners and clear collapsed minimized bar`() {
    val contacts = listOf(
      ContactItem(
        id = "c_1",
        name = "Ayman",
        phoneNumber = "01711223344",
        phoneNumbers = listOf(ContactPhoneEntry("01711223344", "Mobile"))
      )
    )
    val matches = T9SearchEngine.search("0171", contacts)
    val isDialpadOpenState = mutableStateOf(true)

    composeTestRule.setContent {
      CLrosSipTheme {
        DialerMainScreen(
          uiState = DialerUiState(
            callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            isDialpadOpen = isDialpadOpenState.value,
            dialedNumber = "0171",
            showSetDefaultDialerBanner = true
          ),
          accountStatus = SipAccountStatus(),
          accounts = emptyList(),
          accountStates = emptyList(),
          pendingSimChangePrompt = PendingSimChangePrompt(
            newSims = listOf(
              DetectedNewSimInfo(
                storageKey = "slot_1_gp",
                slotIndex = 1,
                carrierLabel = "Grameenphone",
                operator = BdSimOperator.GRAMEENPHONE
              )
            )
          ),
          activeSims = emptyList(),
          callLogs = emptyList(),
          contacts = contacts,
          t9Matches = matches,
          onSelectTab = {},
          onSelectCallHistoryFilter = {},
          onToggleEditMode = {},
          onToggleLogGroupSelection = {},
          onToggleSelectAllLogs = {},
          onDeleteSelectedLogs = {},
          onCallClick = { _, _ -> },
          onOpenCallDetails = {},
          onOpenContactDetails = {},
          onSearchQueryChange = {},
          onRequestSyncContacts = {},
          onOpenAddContact = {},
          onEditContact = {},
          onDeleteContact = {},
          onOpenDialpad = {},
          onCloseDialpad = {},
          onDialDigit = {},
          onDialBackspace = {},
          onDialClear = {},
          onFillDialpadNumber = {},
          onCallSimFromDialpad = {},
          onCallFromDialpad = {},
          onAddSipAccountFromDialpad = {},
          onDismissSipSwipeHint = {},
          onToggleAccountPaused = {},
          onOpenCallingAccounts = {},
          onOpenSettings = {},
          onRequestSetDefaultDialer = {},
          onEditBeforeCalling = {},
          onAddToExistingContact = {},
          onToggleContactFavorite = {},
          onAddToBlocklist = { _, _ -> },
          onDeleteCallLogGroup = {},
          onNotify = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tabs_bottom_divider").assertDoesNotExist()
    val tabsRowBounds = composeTestRule.onNodeWithTag("tabs_row").fetchSemanticsNode().boundsInRoot
    val simBannerBounds = composeTestRule.onNodeWithTag("sim_change_detector_banner").fetchSemanticsNode().boundsInRoot
    val t9ContainerBounds = composeTestRule.onNodeWithTag("t9_suggestions_container").fetchSemanticsNode().boundsInRoot
    val firstRowBounds = composeTestRule.onNodeWithTag("t9_suggestion_row_c_1").fetchSemanticsNode().boundsInRoot
    val dialpadBounds = composeTestRule.onNodeWithTag("dialpad_sheet").fetchSemanticsNode().boundsInRoot

    assertTrue(simBannerBounds.top >= tabsRowBounds.bottom - 1f)
    assertTrue(t9ContainerBounds.top >= simBannerBounds.bottom - 1f)
    assertTrue(firstRowBounds.top >= simBannerBounds.bottom - 1f)
    assertTrue(t9ContainerBounds.bottom <= dialpadBounds.top + 1f)

    isDialpadOpenState.value = false
    composeTestRule.waitForIdle()
    val minimizedBarBounds = composeTestRule.onNodeWithTag("t9_minimized_query_bar").fetchSemanticsNode().boundsInRoot
    val collapsedFirstRowBounds = composeTestRule.onNodeWithTag("t9_suggestion_row_c_1").fetchSemanticsNode().boundsInRoot
    assertTrue(minimizedBarBounds.top >= simBannerBounds.bottom - 1f)
    assertTrue(collapsedFirstRowBounds.top >= minimizedBarBounds.bottom - 1f)
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `t9 suggestions stay top-anchored on saved contacts when contacts hydrate after recent logs`() {
    val contacts = (1..12).map { idx ->
      val num = "017100000${10 + idx}"
      ContactItem(
        id = "c_$idx",
        name = "Saved Contact $idx",
        phoneNumber = num,
        phoneNumbers = listOf(ContactPhoneEntry(num, "Mobile"))
      )
    }
    val recentOnlyLogs = (1..5).map { idx ->
      CallLogEntity(
        id = idx.toLong(),
        number = "017199990$idx",
        displayName = "Recent Caller $idx",
        direction = "OUTGOING",
        durationSeconds = 20,
        statusLabel = "0m 20s",
        timestampMillis = 1_750_000_000_000L - idx * 10_000L,
        accountSlot = 1
      )
    }

    val t9MatchesState = mutableStateOf(emptyList<com.clros.data.T9ContactMatch>())
    composeTestRule.setContent {
      CLrosSipTheme {
        DialerMainScreen(
          uiState = DialerUiState(
            callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            isDialpadOpen = true,
            dialedNumber = "0171"
          ),
          accountStatus = SipAccountStatus(),
          accounts = emptyList(),
          accountStates = emptyList(),
          activeSims = emptyList(),
          callLogs = recentOnlyLogs,
          filteredCallLogs = recentOnlyLogs,
          contacts = contacts,
          t9Matches = t9MatchesState.value,
          onSelectTab = {},
          onSelectCallHistoryFilter = {},
          onToggleEditMode = {},
          onToggleLogGroupSelection = {},
          onToggleSelectAllLogs = {},
          onDeleteSelectedLogs = {},
          onCallClick = { _, _ -> },
          onOpenCallDetails = {},
          onOpenContactDetails = {},
          onSearchQueryChange = {},
          onRequestSyncContacts = {},
          onOpenAddContact = {},
          onEditContact = {},
          onDeleteContact = {},
          onOpenDialpad = {},
          onCloseDialpad = {},
          onDialDigit = {},
          onDialBackspace = {},
          onDialClear = {},
          onFillDialpadNumber = {},
          onCallSimFromDialpad = {},
          onCallFromDialpad = {},
          onAddSipAccountFromDialpad = {},
          onDismissSipSwipeHint = {},
          onToggleAccountPaused = {},
          onOpenCallingAccounts = {},
          onOpenSettings = {},
          onRequestSetDefaultDialer = {},
          onEditBeforeCalling = {},
          onAddToExistingContact = {},
          onToggleContactFavorite = {},
          onAddToBlocklist = { _, _ -> },
          onDeleteCallLogGroup = {},
          onNotify = {}
        )
      }
    }

    // Frame 1: only recent logs rendered first (simulating background index delay)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("t9_recent_suggestion_1").assertIsDisplayed()

    // Frame 2: saved contacts hydrate and prepend above recent logs -> must stay anchored at row 0
    t9MatchesState.value = T9SearchEngine.search("0171", contacts)
    composeTestRule.waitForIdle()

    val tabsRowBounds = composeTestRule.onNodeWithTag("tabs_row").fetchSemanticsNode().boundsInRoot
    val firstSavedBounds = composeTestRule.onNodeWithTag("t9_suggestion_row_c_1").fetchSemanticsNode().boundsInRoot
    composeTestRule.onNodeWithTag("t9_suggestion_row_c_1").assertIsDisplayed()
    assertTrue(firstSavedBounds.top >= tabsRowBounds.bottom - 1f)
  }

  @Test
  fun `theme customization hub opens all four category sub-pages`() {
    var openedThemes = false
    var openedDialer = false
    var openedNavigation = false
    var openedRecentInfo = false

    composeTestRule.setContent {
      CLrosSipTheme {
        com.clros.ui.screens.ThemeCustomizationHubScreen(
          themeMode = com.clros.ui.theme.AppThemeMode.SYSTEM,
          colorSource = com.clros.ui.theme.AppColorSource.DEFAULT,
          customColorShade = com.clros.ui.theme.AppCustomColorShade.OCEAN,
          dialpadHeightScale = 1.0f,
          navigationBarStyle = com.clros.data.NavigationBarStyle.STANDARD,
          recentCallsInfoStyle = com.clros.data.RecentCallsInfoStyle.DEFAULT,
          onBack = {},
          onOpenThemes = { openedThemes = true },
          onOpenDialerCustomize = { openedDialer = true },
          onOpenNavigationSettings = { openedNavigation = true },
          onOpenRecentCallsInfoSettings = { openedRecentInfo = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("customization_themes_row").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("customization_dialer_row").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("customization_navigation_row").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("customization_recent_calls_info_row").assertIsDisplayed().performClick()

    assertTrue(openedThemes)
    assertTrue(openedDialer)
    assertTrue(openedNavigation)
    assertTrue(openedRecentInfo)
  }

  @Test
  fun `bottom navigation mode opens inline balance tab without triggering standalone overlay`() {
    var selectedTab: com.clros.ui.DialerTab? = null
    var standaloneBalanceOpened = false
    var balanceSettingsOpened = false
    composeTestRule.setContent {
      CLrosSipTheme {
        DialerMainScreen(
          uiState = DialerUiState(
            callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            navigationBarStyle = com.clros.data.NavigationBarStyle.BOTTOM,
            activeTab = com.clros.ui.DialerTab.BALANCE,
            isDialpadOpen = false
          ),
          accountStatus = SipAccountStatus(),
          accounts = emptyList(),
          accountStates = emptyList(),
          activeSims = emptyList(),
          callLogs = emptyList(),
          filteredCallLogs = emptyList(),
          contacts = emptyList(),
          t9Matches = emptyList(),
          onSelectTab = { selectedTab = it },
          onSelectCallHistoryFilter = {},
          onToggleEditMode = {},
          onToggleLogGroupSelection = {},
          onToggleSelectAllLogs = {},
          onDeleteSelectedLogs = {},
          onCallClick = { _, _ -> },
          onOpenCallDetails = {},
          onOpenContactDetails = {},
          onSearchQueryChange = {},
          onRequestSyncContacts = {},
          onOpenAddContact = {},
          onEditContact = {},
          onDeleteContact = {},
          onOpenDialpad = {},
          onCloseDialpad = {},
          onDialDigit = {},
          onDialBackspace = {},
          onDialClear = {},
          onFillDialpadNumber = {},
          onCallSimFromDialpad = {},
          onCallFromDialpad = {},
          onAddSipAccountFromDialpad = {},
          onDismissSipSwipeHint = {},
          onToggleAccountPaused = {},
          onOpenCallingAccounts = {},
          onOpenSettings = {},
          onOpenBalance = { standaloneBalanceOpened = true },
          onOpenBalanceSettings = { balanceSettingsOpened = true },
          onRequestSetDefaultDialer = {},
          onEditBeforeCalling = {},
          onAddToExistingContact = {},
          onToggleContactFavorite = {},
          onAddToBlocklist = { _, _ -> },
          onDeleteCallLogGroup = {},
          onNotify = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("tabs_row").assertDoesNotExist()
    composeTestRule.onNodeWithTag("open_dialpad_fab").assertDoesNotExist()
    composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("inline_balance_tab_page").assertIsDisplayed()
    composeTestRule.onNodeWithTag("header_balance_settings_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("inline_balance_settings_button").assertIsDisplayed().performClick()
    assertTrue(balanceSettingsOpened)
    composeTestRule.onNodeWithTag("bottom_nav_balance_button").assertIsDisplayed().performClick()
    assertEquals(com.clros.ui.DialerTab.BALANCE, selectedTab)
    assertFalse(standaloneBalanceOpened)
  }

  @Test
  fun `call details groups caller id badges and lookup action inside compact row`() {
    val entry = com.clros.callerid.CallerIdEntry(
      normalizedKey = "+8801711000000",
      displayNumber = "01711000000",
      callerName = "Caller Name",
      address = "Dhaka, Bangladesh",
      isSpam = false
    )
    composeTestRule.setContent {
      CLrosSipTheme {
        com.clros.ui.screens.CallDetailsScreen(
          number = "01711000000",
          displayName = "Saved Contact",
          logsForNumber = emptyList(),
          recordingsForNumber = emptyList(),
          playbackState = com.clros.data.RecordingPlaybackState(),
          callerIdEntry = entry,
          onBack = {},
          onCall = { _, _ -> },
          onSaveContact = {},
          onTogglePlayRecording = {},
          onSeekRecording = {},
          onDismissReceiverTip = {},
          onNotify = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("call_detail_badges_row").assertIsDisplayed()
    composeTestRule.onNodeWithTag("call_detail_truecaller_name").assertIsDisplayed()
    composeTestRule.onNodeWithTag("call_detail_carrier_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("call_detail_lookup_caller_id_button").assertIsDisplayed()
  }

  @Test
  fun `sound notification screen displays call notifications row and toggles vibration styles`() {
    var incomingEnabled = true
    var incomingStyle = com.clros.telecom.IncomingVibrationStyle.BASIC
    var eventEnabled = true
    var eventStyle = com.clros.telecom.CallEventVibrationStyle.GENTLE
    var noiseCancellationEnabled = true

    composeTestRule.setContent {
      CLrosSipTheme {
        com.clros.ui.screens.SoundNotificationScreen(
          incomingVibrationEnabled = incomingEnabled,
          incomingVibrationStyle = incomingStyle,
          callEventVibrationEnabled = eventEnabled,
          callEventVibrationStyle = eventStyle,
          noiseCancellationEnabled = noiseCancellationEnabled,
          onBack = {},
          onToggleNoiseCancellation = { noiseCancellationEnabled = it },
          onToggleIncomingVibration = { incomingEnabled = it },
          onSelectIncomingVibrationStyle = { incomingStyle = it },
          onToggleCallEventVibration = { eventEnabled = it },
          onSelectCallEventVibrationStyle = { eventStyle = it }
        )
      }
    }

    composeTestRule.onNodeWithTag("sound_notifications_call_notifications_row").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_noise_cancellation_row").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_noise_cancellation_row").performClick()
    assertFalse(noiseCancellationEnabled)
    composeTestRule.onNodeWithTag("sound_incoming_vibration_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sound_incoming_vibration_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sound_call_event_vibration_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sound_call_event_vibration_toggle").assertIsDisplayed()

    // Collapsed by default: grid tiles and helper note are hidden
    composeTestRule.onNodeWithTag("incoming_vibration_option_heartbeat").assertDoesNotExist()
    composeTestRule.onNodeWithTag("sound_incoming_vibration_note").assertDoesNotExist()
    composeTestRule.onNodeWithTag("call_event_vibration_option_double").assertDoesNotExist()

    // Expanding Incoming reveals 2-column grid + helper note
    composeTestRule.onNodeWithTag("sound_incoming_vibration_header").performClick()
    composeTestRule.onNodeWithTag("sound_incoming_vibration_note").assertIsDisplayed()
    composeTestRule.onNodeWithTag("incoming_vibration_option_heartbeat").performScrollTo().performClick()
    assertEquals(com.clros.telecom.IncomingVibrationStyle.HEARTBEAT, incomingStyle)

    // Expanding Answer & end collapses Incoming (accordion) and reveals event tiles
    composeTestRule.onNodeWithTag("sound_call_event_vibration_header").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("incoming_vibration_option_heartbeat").assertDoesNotExist()
    composeTestRule.onNodeWithTag("call_event_vibration_option_double").performScrollTo().performClick()
    assertEquals(com.clros.telecom.CallEventVibrationStyle.DOUBLE, eventStyle)
  }

  @Test
  fun `settings screen shows usage statistics row without noise cancellation row`() {
    var openedUsageStats = false
    composeTestRule.setContent {
      CLrosSipTheme {
        com.clros.ui.screens.SettingsScreen(
          themeMode = com.clros.ui.theme.AppThemeMode.SYSTEM,
          colorSource = com.clros.ui.theme.AppColorSource.DEFAULT,
          customColorShade = com.clros.ui.theme.AppCustomColorShade.OCEAN,
          callingMode = com.clros.sip.AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
          isDefaultDialer = true,
          activeSimCount = 1,
          configuredAccountCount = 1,
          autoRecordEnabled = false,
          recordingsCount = 0,
          hasOverlayPermission = true,
          isFloatingOverlayEnabled = true,
          dialpadHeightScale = 1f,
          dualSimCallButtonStyle = com.clros.data.DualSimCallButtonStyle.AUTO,
          onBack = {},
          onOpenThemeCustomizationHub = {},
          onSelectCallingMode = {},
          onRequestDefaultDialerRole = {},
          onOpenCallingAccounts = {},
          onOpenCallRecording = {},
          onOpenUsageStatistics = { openedUsageStats = true },
          onOpenFloatingOverlay = {},
          onOpenBlocklist = {},
          onOpenAdditionalSettings = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("settings_noise_cancellation_row").assertDoesNotExist()
    composeTestRule.onNodeWithTag("settings_usage_statistics_row")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(openedUsageStats)
  }

  @Test
  fun `cirkle extracts RSC error messages and ignores HTML error pages`() {
    val rscError = """
      0:["abc"]
      1:E{"message":"Invalid OTP code entered."}
    """.trimIndent()
    assertEquals(
      "Invalid OTP code entered.",
      CirkleBalanceParser.extractErrorMessage(rscError)
    )
    assertNull(
      CirkleBalanceParser.extractErrorMessage("<html><body>502 Bad Gateway</body></html>")
    )
    assertTrue(
      com.clros.simbalance.cirkle.CirkleApiClient.shouldRetryWithDiscoveredAction(
        com.clros.simbalance.cirkle.CirkleApiClient.RawHttpResult.HttpError(
          code = 404,
          body = "",
          rawCookies = emptyList(),
          headers = mapOf("x-nextjs-action-not-found" to "1")
        )
      )
    )
    assertFalse(
      com.clros.simbalance.cirkle.CirkleApiClient.shouldRetryWithDiscoveredAction(
        com.clros.simbalance.cirkle.CirkleApiClient.RawHttpResult.HttpError(
          code = 409,
          body = """{"error":"Another OTP request is already in progress"}""",
          rawCookies = emptyList(),
          headers = emptyMap()
        )
      )
    )
  }

  @Test
  fun `gpDashboardParser extracts fallback balance and describes response shape`() {
    val accountJson = org.json.JSONObject("""{"data":{"name":"Test","available_balance":"55.25"}}""")
    assertEquals(55.25, GpDashboardParser.extractFallbackBalance(accountJson))

    val htmlWithNullBalance = """
      <html><body><script id="__NEXT_DATA__" type="application/json">
      {"props":{"pageProps":{"dashboard_basic_data":{"balance":null,"int_available":"1.5 GB","voice_available":20,"sms_available":5}}}}
      </script></body></html>
    """.trimIndent()
    val parsed = GpDashboardParser.parseDashboardHtml(
      pageHtml = htmlWithNullBalance,
      accountTitle = "Test",
      connectionType = "Prepaid",
      fallbackBalance = 55.25
    )
    assertTrue(parsed is com.clros.simbalance.gp.GpDashboardParseResult.Success)
    val summary = (parsed as com.clros.simbalance.gp.GpDashboardParseResult.Success).summary
    assertEquals(55.25, summary.mainBalance)
    assertEquals("৳ 55.25", summary.mainBalanceText)

    val shape = GpDashboardParser.describeResponseShape(
      org.json.JSONObject("""{"status":true,"count":3}"""),
      "verify_otp"
    )
    assertTrue(shape.contains("verify_otp.status: bool"))
    assertTrue(shape.contains("verify_otp.count: int"))
  }

  @Test
  fun `myBlApiClient refreshes expired access token once and retries balance fetch`() = kotlinx.coroutines.runBlocking {
    var balanceCalls = 0
    var refreshCalls = 0
    var refreshedPair: Pair<String, String>? = null
    com.clros.simbalance.mybl.MyBlApiClient.transport = object : com.clros.simbalance.mybl.MyBlApiClient.MyBlHttpTransport {
      override fun get(
        urlString: String,
        cookies: MutableMap<String, String>?,
        extraHeaders: Map<String, String>
      ): com.clros.simbalance.mybl.MyBlApiClient.HttpRawResult {
        balanceCalls++
        return if (extraHeaders["Authorization"] == "Bearer old-token") {
          com.clros.simbalance.mybl.MyBlApiClient.HttpRawResult.Error(401, """{"message":"Token expired"}""")
        } else {
          com.clros.simbalance.mybl.MyBlApiClient.HttpRawResult.Success(
            200,
            """{"data":{"main_balance":{"amount":123.45,"unit":"TK"},"internet":{"total":"2 GB"}}}"""
          )
        }
      }

      override fun post(
        urlString: String,
        payload: org.json.JSONObject,
        cookies: MutableMap<String, String>?,
        extraHeaders: Map<String, String>
      ): com.clros.simbalance.mybl.MyBlApiClient.HttpRawResult {
        refreshCalls++
        assertEquals(com.clros.simbalance.mybl.MyBlApiClient.REFRESH_TOKEN_URL, urlString)
        assertEquals("ref-123", payload.getString("refresh_token"))
        return com.clros.simbalance.mybl.MyBlApiClient.HttpRawResult.Success(
          200,
          """{"data":{"access_token":"new-token","refresh_token":"ref-456"}}"""
        )
      }
    }
    try {
      val result = com.clros.simbalance.mybl.MyBlApiClient.fetchAllBalanceDetails(
        accessToken = "old-token",
        refreshToken = "ref-123",
        fallbackMsisdn = "01912345678",
        onTokensRefreshed = { tokens -> refreshedPair = tokens.accessToken to tokens.refreshToken }
      )
      assertTrue(result is com.clros.simbalance.mybl.MyBlApiResult.Success)
      assertEquals(1, refreshCalls)
      assertEquals(2, balanceCalls)
      assertEquals("new-token" to "ref-456", refreshedPair)
    } finally {
      com.clros.simbalance.mybl.MyBlApiClient.resetTransportForTests()
    }
  }

  private fun collectVisibleTexts(view: View): List<String> {
    if (view.visibility != View.VISIBLE) return emptyList()
    val result = mutableListOf<String>()
    if (view is TextView) {
      val text = view.text?.toString().orEmpty()
      if (text.isNotEmpty()) result.add(text)
    }
    if (view is ViewGroup) {
      for (i in 0 until view.childCount) {
        result.addAll(collectVisibleTexts(view.getChildAt(i)))
      }
    }
    return result
  }
}
