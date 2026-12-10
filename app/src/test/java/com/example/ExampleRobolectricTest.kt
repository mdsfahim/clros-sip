package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.sip.CallOverlayStyleViews
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.FloatingOverlayStyle
import com.example.telecom.ScheduledCallReminderManager
import com.example.ui.screens.AppUpdateInfoCard
import com.example.ui.screens.AppUpdatePopupDialog
import com.example.ui.screens.ScheduleFilterIconButton
import com.example.ui.screens.SettingsUpdateHighlightCard
import com.example.ui.screens.TopSettingsOrUpdateIconButton
import com.example.ui.theme.CLrosSipTheme
import com.example.update.AppUpdateNotifier
import com.example.update.AppUpdatePolicy
import com.example.update.AppUpdateStatus
import com.example.update.AppUpdateUiState
import com.example.update.DownloadedApkRecord
import com.example.update.GitHubReleaseInfo
import com.example.update.InstalledApkVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
            onInstallUpdate = {},
            onOpenInFiles = {}
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_update_banner_card").assertIsDisplayed().performClick()
    assertTrue(bannerClicked)
    composeTestRule.onNodeWithTag("app_info_download_update_button").assertIsDisplayed().performClick()
    assertTrue(downloadClicked)
  }

  @Test
  fun `app update info card shows install and open in files after download`() {
    val sampleRelease = sampleReleaseInfo()
    val downloaded = DownloadedApkRecord(
      versionName = sampleRelease.versionName,
      variant = sampleRelease.variant,
      fileName = sampleRelease.apkAssetName,
      contentUriString = "content://downloads/public_downloads/99",
      displayPath = "Download/Clros/${sampleRelease.apkAssetName}",
      sizeBytes = sampleRelease.apkSizeBytes
    )
    var installClicked = false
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
          onInstallUpdate = { installClicked = true },
          onOpenInFiles = { openFilesClicked = true }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_info_install_update_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("app_info_open_files_button").assertIsDisplayed().performClick()
    assertTrue(installClicked)
    assertTrue(openFilesClicked)
  }

  @Test
  fun `app update popup shows install and open in files actions when ready to install`() {
    val sampleRelease = sampleReleaseInfo()
    val downloaded = DownloadedApkRecord(
      versionName = sampleRelease.versionName,
      variant = sampleRelease.variant,
      fileName = sampleRelease.apkAssetName,
      contentUriString = "content://downloads/public_downloads/99",
      displayPath = "Download/Clros/${sampleRelease.apkAssetName}",
      sizeBytes = sampleRelease.apkSizeBytes
    )
    var installClicked = false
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
          onInstall = { installClicked = true },
          onOpenInFiles = { openFilesClicked = true },
          onOpenAppInfo = {},
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_popup_install_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("update_popup_open_files_button").assertIsDisplayed().performClick()
    assertTrue(installClicked)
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
