package com.clros

import android.app.AppOpsManager
import android.media.AudioManager
import android.media.MediaRecorder
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.clros.data.BangladeshNumberUtils
import com.clros.data.CallUsageStatsCalculator
import com.clros.data.ContactItem
import com.clros.data.DialerRepository
import com.clros.data.DualSimCallButtonStyle
import com.clros.data.SipNotificationDisplayMode
import com.clros.data.T9SearchEngine
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.data.local.CallNoteEntity
import com.clros.data.local.ScheduledCallEntity
import com.clros.sip.AppCallingMode
import com.clros.sip.CallAudioRouter
import com.clros.sip.CallConferencePolicy
import com.clros.sip.CallConferenceState
import com.clros.sip.CallNotificationBuilder
import com.clros.sip.CallOverlayController
import com.clros.sip.CallOverlayPresentationPolicy
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.ConferenceActionCheck
import com.clros.sip.ConferenceParticipant
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.CallNetworkQuality
import com.clros.sip.DiagnosticMetricFilter
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.NetworkDiagnosticsGraphPolicy
import com.clros.sip.NetworkQualityTier
import com.clros.sip.NetworkTelemetrySample
import com.clros.sip.OfflineMissedCheckDecision
import com.clros.sip.OfflineMissedCheckSafetyState
import com.clros.sip.OverlayAppOpsStatus
import com.clros.sip.OverlayButtonRenderState
import com.clros.sip.OverlayPermissionChecker
import com.clros.sip.OverlayPermissionSignals
import com.clros.sip.OverlayPreferenceReconciler
import com.clros.sip.OverlayProbeResult
import com.clros.sip.OverlaySwipeGestureEvaluator
import com.clros.security.AppCryptoVault
import com.clros.security.ScreenPrivacyController
import com.clros.security.SecureLogger
import com.clros.sip.MizuBalanceEngine
import com.clros.sip.MizuBalanceSource
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipBalanceTier
import com.clros.sip.SipBillingClient
import com.clros.sip.SipBillingProvider
import com.clros.sip.SipCdrEntry
import com.clros.sip.SipManager
import com.clros.sip.SipServerSuggestion
import com.clros.sip.SipTransportProtocol
import com.clros.sip.buildDisplayNameSuggestions
import com.clros.sip.buildServerSuggestions
import com.clros.sip.isValidOutboundProxy
import com.clros.sip.parseSipPort
import com.clros.simbalance.AirtelArmOutcome
import com.clros.simbalance.AirtelUssdDialogAnalyzer
import com.clros.simbalance.AirtelUssdResult
import com.clros.simbalance.AirtelUssdSessionCoordinator
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.ParsedSimBalanceInfo
import com.clros.simbalance.SimBalanceCheckMethod
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalanceParser
import com.clros.simbalance.SimBalancePolicy
import com.clros.simbalance.SimBalanceUiState
import com.clros.simbalance.SimSwapReconciler
import com.clros.simbalance.cirkle.CirkleApiClient
import com.clros.simbalance.cirkle.CirkleBalanceParser
import com.clros.simbalance.cirkle.CirkleHttpHelper
import com.clros.simbalance.gp.GpApiClient
import com.clros.simbalance.mybl.MyBlApiClient
import com.clros.simbalance.mybl.MyBlBalanceParser
import com.clros.simbalance.robi.RobiApiClient
import com.clros.simbalance.teletalk.TeletalkApiClient
import com.clros.simbalance.teletalk.TeletalkHtmlParser
import com.clros.telecom.AmrWbAudioEncoder
import com.clros.telecom.CallProximityPolicy
import com.clros.telecom.LauncherBadgeHelper
import com.clros.telecom.RecordingStorageHelper
import com.clros.telecom.ScheduledCallReminderManager
import com.clros.telecom.TelecomHelper
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.DialerTab
import com.clros.ui.DialerUiState
import com.clros.ui.DialerViewModel
import com.clros.ui.FeatureSuggestion
import com.clros.ui.FeatureSuggestionEngine
import com.clros.ui.FeatureSuggestionSnapshot
import com.clros.ui.components.AvatarLetterScript
import com.clros.ui.components.BottomMessageBannerDefaults
import com.clros.ui.components.BottomMessageDeduplicator
import com.clros.ui.components.CallerAvatarColors
import com.clros.ui.components.CallerAvatarKind
import com.clros.ui.components.CallerAvatarResolver
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipConnectionState
import com.clros.sip.SipForegroundService
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.components.DialpadCallButtonMode
import com.clros.ui.CallHistoryFilter
import com.clros.ui.components.DialpadTextEditor
import com.clros.ui.components.resolveDialpadCallButtonMode
import com.clros.ui.screens.AddSipAccountDraft
import com.clros.ui.screens.CONTACTS_HASH_SECTION
import com.clros.ui.screens.CONTACTS_STAR_SECTION
import com.clros.ui.screens.LaunchLogoTimeline
import com.clros.ui.screens.LiveDeviceNetworkStatus
import com.clros.ui.screens.OverlayPreviewPhase
import com.clros.ui.screens.OverlayPreviewState
import com.clros.ui.screens.RecentsScrollAnchorPolicy
import com.clros.ui.screens.RecentsTopLogSnapshot
import com.clros.ui.screens.buildContactSections
import com.clros.ui.screens.buildContactsJumpRailEntries
import com.clros.ui.screens.computeSpotlightMenuTopPx
import com.clros.ui.screens.computeTouchMenuOffset
import com.clros.ui.screens.resolveCallNetworkPill
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.DarkAppColors
import com.clros.ui.theme.LightAppColors
import com.clros.ui.theme.ThemePreferenceController
import com.clros.ui.theme.avatarColorForName
import com.clros.ui.theme.buildCustomAppColors
import com.clros.ui.theme.buildDynamicAppColors
import com.clros.update.AppUpdatePolicy
import com.clros.update.InstalledApkVariant
import com.clros.update.InstalledApkVariantDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.linphone.core.MediaEncryption

class ExampleUnitTest {

    @Test
    fun launchLogoTimeline_scalesSmoothlyAcross2Point2Seconds() {
        val tStart = LaunchLogoTimeline.timelineSecondsForElapsedMs(0L)
        val tMid = LaunchLogoTimeline.timelineSecondsForElapsedMs(LaunchLogoTimeline.ACTIVE_PLAYBACK_MS / 2L)
        val tEnd = LaunchLogoTimeline.timelineSecondsForElapsedMs(LaunchLogoTimeline.ACTIVE_PLAYBACK_MS)
        val tSettle = LaunchLogoTimeline.timelineSecondsForElapsedMs(LaunchLogoTimeline.TOTAL_DURATION_MS)

        assertEquals(LaunchLogoTimeline.START_T, tStart, 0.001f)
        assertTrue(tMid > tStart && tMid < tEnd)
        assertEquals(LaunchLogoTimeline.END_T, tEnd, 0.001f)
        assertEquals(LaunchLogoTimeline.END_T, tSettle, 0.001f)

        // Square pops from 0 to full half-size, icon lifts cleanly, and all 10 letters complete by END_T
        assertEquals(0f, LaunchLogoTimeline.squareHalf(0.25f, 210.8f), 0.01f)
        assertEquals(210.8f, LaunchLogoTimeline.squareHalf(2.0f, 210.8f), 0.1f)
        assertTrue(LaunchLogoTimeline.areAllLinesDone(LaunchLogoTimeline.END_T))
        for (i in 0 until 10) {
            assertEquals(0f, LaunchLogoTimeline.letterProgress(5.0f, i), 0.001f)
            assertEquals(1f, LaunchLogoTimeline.letterProgress(LaunchLogoTimeline.END_T, i), 0.001f)
        }

        // Launch logo scale is 30% smaller (0.70x) for balanced mobile proportions
        assertEquals(0.70f, LaunchLogoTimeline.MOBILE_SCALE_FACTOR, 0.0001f)
        assertEquals(
            (1080f / 760f) * 0.70f,
            LaunchLogoTimeline.computeViewportScale(1080f, 2400f),
            0.0001f
        )
        assertEquals(0f, LaunchLogoTimeline.computeViewportScale(0f, 2400f), 0.0001f)
    }

    @Test
    fun micBoostAndFastLaunch_validateAllowedStepsAndDuration() {
        assertEquals(listOf(0, 3, 6, 9, 12), com.clros.data.SecureSessionStore.MIC_BOOST_STEPS_DB)
        assertEquals(0, com.clros.data.SecureSessionStore.normalizeMicBoostDb(-5))
        assertEquals(0, com.clros.data.SecureSessionStore.normalizeMicBoostDb(0))
        assertEquals(3, com.clros.data.SecureSessionStore.normalizeMicBoostDb(2))
        assertEquals(3, com.clros.data.SecureSessionStore.normalizeMicBoostDb(3))
        assertEquals(6, com.clros.data.SecureSessionStore.normalizeMicBoostDb(5))
        assertEquals(9, com.clros.data.SecureSessionStore.normalizeMicBoostDb(10))
        assertEquals(12, com.clros.data.SecureSessionStore.normalizeMicBoostDb(20))
        assertEquals(2_200L, LaunchLogoTimeline.TOTAL_DURATION_MS)
        assertEquals(2_080L, LaunchLogoTimeline.ACTIVE_PLAYBACK_MS)
        assertEquals(900L, LaunchLogoTimeline.REDUCED_MOTION_HOLD_MS)
    }

    @Test
    fun sipNetworkProfilePolicy_handlesAutoHysteresisManualOverridesAndCodecPriority() {
        // 2G cellular triggers LOW_NETWORK immediately in AUTO mode
        val (g2State, g2Healthy) = com.clros.sip.SipNetworkProfilePolicy.evaluateProfile(
            mode = com.clros.sip.SipNetworkQualityMode.AUTO,
            signals = com.clros.sip.SipNetworkSignals(is2gOrSlowCellular = true),
            currentProfile = com.clros.sip.EffectiveSipNetworkProfile.STANDARD,
            consecutiveHealthySamples = 0
        )
        assertEquals(com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK, g2State.profile)
        assertEquals(0, g2Healthy)

        // Crowded Wi-Fi congestion (high loss / RTT / jitter) triggers LOW_NETWORK
        val (crowdedState, _) = com.clros.sip.SipNetworkProfilePolicy.evaluateProfile(
            mode = com.clros.sip.SipNetworkQualityMode.AUTO,
            signals = com.clros.sip.SipNetworkSignals(
                rttMs = 260,
                packetLossPercent = 4.2f,
                jitterMs = 75,
                hasLiveStats = true
            ),
            currentProfile = com.clros.sip.EffectiveSipNetworkProfile.STANDARD,
            consecutiveHealthySamples = 0
        )
        assertEquals(com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK, crowdedState.profile)

        // Recovery requires 4 consecutive healthy readings (hysteresis)
        var profile = com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK
        var healthy = 0
        repeat(3) {
            val (next, count) = com.clros.sip.SipNetworkProfilePolicy.evaluateProfile(
                mode = com.clros.sip.SipNetworkQualityMode.AUTO,
                signals = com.clros.sip.SipNetworkSignals(rttMs = 45, jitterMs = 10, hasLiveStats = true),
                currentProfile = profile,
                consecutiveHealthySamples = healthy
            )
            profile = next.profile
            healthy = count
            assertEquals(com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK, profile)
        }
        val (recovered, resetCount) = com.clros.sip.SipNetworkProfilePolicy.evaluateProfile(
            mode = com.clros.sip.SipNetworkQualityMode.AUTO,
            signals = com.clros.sip.SipNetworkSignals(rttMs = 45, jitterMs = 10, hasLiveStats = true),
            currentProfile = profile,
            consecutiveHealthySamples = healthy
        )
        assertEquals(com.clros.sip.EffectiveSipNetworkProfile.STANDARD, recovered.profile)
        assertEquals(0, resetCount)

        // Manual LOW_NETWORK overrides healthy link
        val (manualLow, _) = com.clros.sip.SipNetworkProfilePolicy.evaluateProfile(
            mode = com.clros.sip.SipNetworkQualityMode.LOW_NETWORK,
            signals = com.clros.sip.SipNetworkSignals(),
            currentProfile = com.clros.sip.EffectiveSipNetworkProfile.STANDARD,
            consecutiveHealthySamples = 0
        )
        assertEquals(com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK, manualLow.profile)

        // Reordering prefers G.729 -> GSM -> Opus -> PCMU while keeping disabled codecs disabled
        val userCodecs = listOf(
            com.clros.sip.SipAudioCodecItem("PCMU", 8000, 1, enabled = true),
            com.clros.sip.SipAudioCodecItem("opus", 48000, 2, enabled = true),
            com.clros.sip.SipAudioCodecItem("GSM", 8000, 1, enabled = false),
            com.clros.sip.SipAudioCodecItem("G729", 8000, 1, enabled = true)
        )
        val reordered = com.clros.sip.SipNetworkProfilePolicy.reorderCodecsForLowNetwork(userCodecs)
        assertEquals(listOf("G729", "opus", "PCMU", "GSM"), reordered.map { it.mimeType })
        assertFalse(reordered.last().enabled)

        assertTrue(
            com.clros.sip.SipNetworkProfilePolicy
                .opusSendFmtp(com.clros.sip.EffectiveSipNetworkProfile.LOW_NETWORK)
                .contains("usedtx=1")
        )
        assertEquals(0x18, com.clros.sip.SipNetworkProfilePolicy.DSCP_SIP_CS3)
        assertEquals(0x2E, com.clros.sip.SipNetworkProfilePolicy.DSCP_AUDIO_EF)
        assertEquals("64/32bit (u)", com.clros.update.InstalledApkVariant.UNIVERSAL.shortLabel)
    }

    @Test
    fun exactContactLookup_matchesExactDigitsAndShowsCallerIdTogether() {
        // Formatting punctuation and SIP URI wrappers are stripped, digits must match exactly
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("01712345678", "017-1234-5678"))
        assertTrue(
            com.clros.data.ExactContactLookup.exactDigitsMatch(
                "sip:01712345678@sip.example.com;user=phone",
                "017 1234 5678"
            )
        )
        // Complete Bangladesh 01... and 096... numbers match +880 / 880 / 00880 equivalents
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("01712345678", "+8801712345678"))
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("01712345678", "8801712345678"))
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("01712345678", "008801712345678"))
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("09649644269", "+8809649644269"))
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("09649644269", "8809649644269"))
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("09649644269", "008809649644269"))
        // Reverse direction and formatted saved contact
        assertTrue(com.clros.data.ExactContactLookup.exactDigitsMatch("+880 1712-345678", "01712345678"))
        // Incomplete, non-BD, or different digits must NOT match
        assertFalse(com.clros.data.ExactContactLookup.exactDigitsMatch("0171234567", "+880171234567"))
        assertFalse(com.clros.data.ExactContactLookup.exactDigitsMatch("07700900123", "+447700900123"))
        assertFalse(com.clros.data.ExactContactLookup.exactDigitsMatch("01712345678", "+8801712345679"))
        assertFalse(com.clros.data.ExactContactLookup.exactDigitsMatch("", ""))

        // Raw numeric SIP / CNAP headers must be ignored so they never mask saved contacts
        assertNull(com.clros.data.ExactContactLookup.sanitizeCallerHeaderName("01712345678", "01712345678"))
        assertNull(com.clros.data.ExactContactLookup.sanitizeCallerHeaderName("+880 1712-345678", "01712345678"))
        assertEquals(
            "Support Desk",
            com.clros.data.ExactContactLookup.sanitizeCallerHeaderName("Support Desk", "01712345678")
        )

        // Saved contact name + distinct Caller ID name coexist; duplicates and digits suppressed
        val callWithBoth = com.clros.sip.CallUiState(
            phase = com.clros.sip.CallPhase.INCOMING_RINGING,
            remoteNumber = "01712345678",
            displayName = "Rahim",
            isCallerIdName = false,
            callerIdName = "Rahim Uddin"
        )
        assertEquals("Rahim", callWithBoth.title)
        assertEquals("Rahim Uddin", callWithBoth.secondaryCallerIdName)
        assertEquals(
            "ID · Rahim Uddin • Incoming Line 1 • UDP 5060",
            com.clros.sip.CallNotificationBuilder.formatCallerSubtitle(
                "Incoming Line 1 • UDP 5060",
                callWithBoth.secondaryCallerIdName
            )
        )
        assertEquals(
            "01712345678 • ID · Rahim Uddin",
            com.clros.sip.CallOverlayController.formatIncomingMetaLine(callWithBoth)
        )

        val duplicateNameCall = callWithBoth.copy(callerIdName = "rahim")
        assertEquals("", duplicateNameCall.secondaryCallerIdName)

        val numericIdCall = callWithBoth.copy(callerIdName = "01712345678")
        assertEquals("", numericIdCall.secondaryCallerIdName)
    }

    @Test
    fun devicePerformanceProfile_classifiesTiersCapsEffectsAndTrimsCaches() {
        assertEquals(
            com.clros.data.DevicePerformanceTier.LOW,
            com.clros.data.DevicePerformanceProfile.classifyTier(
                isLowRamDevice = true,
                totalRamMb = 6144,
                memoryClassMb = 256,
                cpuCores = 8
            )
        )
        assertEquals(
            com.clros.data.DevicePerformanceTier.LOW,
            com.clros.data.DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 3072,
                memoryClassMb = 192,
                cpuCores = 8
            )
        )
        assertEquals(
            com.clros.data.DevicePerformanceTier.LOW,
            com.clros.data.DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 4096,
                memoryClassMb = 192,
                cpuCores = 4
            )
        )
        assertEquals(
            com.clros.data.DevicePerformanceTier.MID,
            com.clros.data.DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 5600,
                memoryClassMb = 256,
                cpuCores = 8
            )
        )
        assertEquals(
            com.clros.data.DevicePerformanceTier.HIGH,
            com.clros.data.DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 8192,
                memoryClassMb = 512,
                cpuCores = 8
            )
        )

        val lowCfg = com.clros.data.DevicePerformanceProfile.configFor(com.clros.data.DevicePerformanceTier.LOW)
        val midCfg = com.clros.data.DevicePerformanceProfile.configFor(com.clros.data.DevicePerformanceTier.MID)
        val highCfg = com.clros.data.DevicePerformanceProfile.configFor(com.clros.data.DevicePerformanceTier.HIGH)
        assertTrue(lowCfg.photoCacheKb < highCfg.photoCacheKb)
        assertTrue(lowCfg.decryptCacheEntries < highCfg.decryptCacheEntries)
        assertTrue(lowCfg.backgroundInitDelayMs > highCfg.backgroundInitDelayMs)
        assertTrue(lowCfg.motionDurationScale < midCfg.motionDurationScale)
        assertTrue(midCfg.motionDurationScale < highCfg.motionDurationScale)
        assertTrue(
            com.clros.data.DevicePerformanceProfile.shouldUseLightweightScreenTransitions(
                com.clros.data.DevicePerformanceTier.LOW
            )
        )
        assertFalse(
            com.clros.data.DevicePerformanceProfile.shouldUseLightweightScreenTransitions(
                com.clros.data.DevicePerformanceTier.MID
            )
        )
        assertFalse(
            com.clros.data.DevicePerformanceProfile.shouldUseLightweightScreenTransitions(
                com.clros.data.DevicePerformanceTier.HIGH
            )
        )

        val lowFrostedOff = com.clros.ui.theme.resolveSurfaceEffectPolicy(
            theme = com.clros.ui.theme.AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 33,
            performanceConfig = lowCfg
        )
        assertEquals(0f, lowFrostedOff.blurRadiusDp, 0.001f)
        assertEquals(0, lowFrostedOff.windowBlurRadiusPx)
        assertEquals(0f, lowFrostedOff.cardShadowElevationDp, 0.001f)
        assertEquals(0f, lowFrostedOff.dynamicShadowElevationDp, 0.001f)
        assertFalse(lowFrostedOff.useAmbientMotion)

        val lowFrostedOn = com.clros.ui.theme.resolveSurfaceEffectPolicy(
            theme = com.clros.ui.theme.AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 33,
            performanceConfig = lowCfg
        )
        assertTrue(lowFrostedOn.realThemeEffectsEnabled)
        assertEquals(0f, lowFrostedOn.blurRadiusDp, 0.001f)
        assertEquals(0, lowFrostedOn.windowBlurRadiusPx)
        assertEquals(0f, lowFrostedOn.cardShadowElevationDp, 0.001f)
        assertEquals(0f, lowFrostedOn.dynamicShadowElevationDp, 0.001f)
        assertFalse(lowFrostedOn.useAmbientMotion)

        val midFrostedOn = com.clros.ui.theme.resolveSurfaceEffectPolicy(
            theme = com.clros.ui.theme.AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 33,
            performanceConfig = midCfg
        )
        assertEquals(10f, midFrostedOn.blurRadiusDp, 0.001f)
        assertEquals(22, midFrostedOn.windowBlurRadiusPx)
        assertTrue(midFrostedOn.useAmbientMotion)

        val highFrostedOn = com.clros.ui.theme.resolveSurfaceEffectPolicy(
            theme = com.clros.ui.theme.AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 33,
            performanceConfig = highCfg
        )
        assertEquals(18f, highFrostedOn.blurRadiusDp, 0.001f)
        assertTrue(highFrostedOn.useAmbientMotion)

        assertEquals(
            com.clros.data.MemoryTrimAction.TRIM_HALF,
            com.clros.data.DevicePerformanceProfile.resolveTrimAction(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        )
        assertEquals(
            com.clros.data.MemoryTrimAction.CLEAR_ALL,
            com.clros.data.DevicePerformanceProfile.resolveTrimAction(android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE)
        )
    }

    @Test
    fun instantContactSync_detectsTimestampChangeAndPatchesCallLogsAcrossBdFormats() {
        val beforeHash = com.clros.data.DeviceCacheSyncHelper.computeContactRowHash(
            contactId = 42L,
            dataId = 7L,
            version = 3L,
            starred = 0L,
            updatedAt = 1_700_000_000_000L
        )
        val afterRenameHash = com.clros.data.DeviceCacheSyncHelper.computeContactRowHash(
            contactId = 42L,
            dataId = 7L,
            version = 3L,
            starred = 0L,
            updatedAt = 1_700_000_005_000L
        )
        val beforeFp = com.clros.data.DeviceCacheSyncHelper.formatContactsFingerprint(
            count = 10,
            maxContactId = 42L,
            totalVersion = 30L,
            maxUpdatedAt = 1_700_000_000_000L,
            rollingHash = beforeHash
        )
        val afterRenameFp = com.clros.data.DeviceCacheSyncHelper.formatContactsFingerprint(
            count = 10,
            maxContactId = 42L,
            totalVersion = 30L,
            maxUpdatedAt = 1_700_000_005_000L,
            rollingHash = afterRenameHash
        )
        assertTrue(
            com.clros.data.DeviceCacheSyncHelper.hasFingerprintChanged(
                saved = beforeFp,
                current = afterRenameFp,
                cachedRowCount = 10
            )
        )
        assertFalse(
            com.clros.data.DeviceCacheSyncHelper.hasFingerprintChanged(
                saved = afterRenameFp,
                current = afterRenameFp,
                cachedRowCount = 10
            )
        )

        val logs = listOf(
            CallLogEntity(id = 1L, number = "+8801712345678", displayName = null),
            CallLogEntity(id = 2L, number = "01712345678", displayName = "Old Name"),
            CallLogEntity(id = 3L, number = "008801712345678", displayName = null),
            CallLogEntity(id = 4L, number = "+8809649644269", displayName = null),
            CallLogEntity(id = 5L, number = "01899998888", displayName = "Other")
        )
        val patchedMobile = DialerRepository.patchCallLogDisplayNames(logs, "01712345678", "Rahim")
        assertEquals("Rahim", patchedMobile[0].displayName)
        assertEquals("Rahim", patchedMobile[1].displayName)
        assertEquals("Rahim", patchedMobile[2].displayName)
        assertNull(patchedMobile[3].displayName)
        assertEquals("Other", patchedMobile[4].displayName)

        val patchedSip = DialerRepository.patchCallLogDisplayNames(patchedMobile, "09649644269", "Office Line")
        assertEquals("Office Line", patchedSip[3].displayName)
        assertEquals("Other", patchedSip[4].displayName)
    }

    @Test
    fun incomingBannerSuppressionAndSwipePhysics_workForAllStates() {
        // Unlocked incoming call with overlay OFF -> banner allowed before full-screen opens
        assertTrue(
            CallNotificationBuilder.shouldUseIncomingBannerChannel(
                otherLineActive = false,
                isDeviceLockedOrScreenOff = false,
                overlayActive = false,
                suppressedBannerAfterSwipe = false,
                fullScreenSuppressedForCall = false
            )
        )
        // Floating overlay active -> quiet shade
        assertFalse(
            CallNotificationBuilder.shouldUseIncomingBannerChannel(
                otherLineActive = false,
                isDeviceLockedOrScreenOff = false,
                overlayActive = true,
                suppressedBannerAfterSwipe = false,
                fullScreenSuppressedForCall = false
            )
        )
        // Full-screen open OR previously opened & minimized (even locked or overlay off) -> quiet shade
        assertFalse(
            CallNotificationBuilder.shouldUseIncomingBannerChannel(
                otherLineActive = false,
                isDeviceLockedOrScreenOff = false,
                overlayActive = false,
                suppressedBannerAfterSwipe = false,
                fullScreenSuppressedForCall = true
            )
        )
        assertFalse(
            CallNotificationBuilder.shouldUseIncomingBannerChannel(
                otherLineActive = false,
                isDeviceLockedOrScreenOff = true,
                overlayActive = false,
                suppressedBannerAfterSwipe = false,
                fullScreenSuppressedForCall = true
            )
        )
        // Other line already active -> quiet shade
        assertFalse(
            CallNotificationBuilder.shouldUseIncomingBannerChannel(
                otherLineActive = true,
                isDeviceLockedOrScreenOff = false,
                overlayActive = false,
                suppressedBannerAfterSwipe = false,
                fullScreenSuppressedForCall = false
            )
        )

        // CallScreenVisibility latches quiet state after stop until resetForIdle
        com.clros.sip.CallScreenVisibility.resetForIdle()
        assertFalse(com.clros.sip.CallScreenVisibility.hasOpenedForActiveCall.value)
        com.clros.sip.CallScreenVisibility.markOpening()
        assertTrue(com.clros.sip.CallScreenVisibility.hasOpenedForActiveCall.value)
        com.clros.sip.CallScreenVisibility.onCallScreenStarted()
        assertTrue(com.clros.sip.CallScreenVisibility.isFullScreenVisible.value)
        com.clros.sip.CallScreenVisibility.onCallScreenStopped()
        assertFalse(com.clros.sip.CallScreenVisibility.isFullScreenVisible.value)
        assertTrue(com.clros.sip.CallScreenVisibility.hasOpenedForActiveCall.value)
        com.clros.sip.CallScreenVisibility.resetForIdle()
        assertFalse(com.clros.sip.CallScreenVisibility.hasOpenedForActiveCall.value)

        // Swipe physics: 1:1 tracking within travel, damped rubber-band beyond max & downward
        val physics = com.clros.ui.screens.IncomingSwipePhysics
        assertEquals(-40f, physics.rubberBandOffset(-40f, maxUpTravelPx = 100f), 0.001f)
        val overDrag = physics.rubberBandOffset(-150f, maxUpTravelPx = 100f)
        assertTrue(overDrag < -100f && overDrag > -150f)
        val downBump = physics.rubberBandOffset(50f, maxUpTravelPx = 100f)
        assertTrue(downBump > 0f && downBump < 16f)

        // Distance threshold commits even at zero velocity
        assertTrue(physics.shouldCommitSwipe(offsetPx = -52f, velocityYPxPerSec = 0f, triggerDistancePx = 52f, flickVelocityPxPerSec = 600f))
        // Fast upward flick commits past 28% travel
        assertTrue(physics.shouldCommitSwipe(offsetPx = -20f, velocityYPxPerSec = -700f, triggerDistancePx = 52f, flickVelocityPxPerSec = 600f))
        // Tiny micro-flick below 28% travel does NOT commit
        assertFalse(physics.shouldCommitSwipe(offsetPx = -8f, velocityYPxPerSec = -900f, triggerDistancePx = 52f, flickVelocityPxPerSec = 600f))
        // Slow short release does NOT commit
        assertFalse(physics.shouldCommitSwipe(offsetPx = -30f, velocityYPxPerSec = -100f, triggerDistancePx = 52f, flickVelocityPxPerSec = 600f))
    }

    @Test
    fun themePreferenceController_defaultsToAppDefaultColorsAndSystemAppearance() {
        assertEquals(AppColorSource.DEFAULT, ThemePreferenceController.colorSource.value)
        assertEquals(AppThemeMode.SYSTEM, ThemePreferenceController.themeMode.value)
    }

    @Test
    fun telecomHelper_resolvesDualSimSlotByIccIdAndSubscriptionId() {
        val sims = listOf(
            TelecomSimInfo(
                slotIndex = 1,
                subscriptionId = 14,
                displayName = "Grameenphone",
                carrierName = "Grameenphone",
                iccId = "898800100000111222"
            ),
            TelecomSimInfo(
                slotIndex = 2,
                subscriptionId = 27,
                displayName = "Robi",
                carrierName = "Robi",
                iccId = "898800200000333444"
            )
        )

        // ICCID ending in '2' on SIM 1 must NOT be misattributed to SIM 2!
        assertEquals(1, TelecomHelper.resolveSimSlotForPhoneAccountId("898800100000111222", sims))
        assertEquals(2, TelecomHelper.resolveSimSlotForPhoneAccountId("898800200000333444", sims))

        // Subscription ID matching
        assertEquals(1, TelecomHelper.resolveSimSlotForPhoneAccountId("14", sims))
        assertEquals(2, TelecomHelper.resolveSimSlotForPhoneAccountId("27", sims))

        // Heuristic fallback when activeSims is empty
        assertEquals(2, TelecomHelper.resolveSimSlotForPhoneAccountId("sim2", emptyList()))
        assertEquals(1, TelecomHelper.resolveSimSlotForPhoneAccountId("sim1", emptyList()))

        // Regression: single-digit subscriptionId=1 must NEVER substring-match SIM 2's ICCID handle
        val redactedSims = listOf(
            TelecomSimInfo(
                slotIndex = 1,
                subscriptionId = 1,
                displayName = "Grameenphone",
                carrierName = "Grameenphone",
                iccId = "" // Android 10+ redacts ICCID for dialer apps
            ),
            TelecomSimInfo(
                slotIndex = 2,
                subscriptionId = 2,
                displayName = "Robi",
                carrierName = "Robi",
                iccId = ""
            )
        )
        assertFalse(TelecomHelper.matchesSubscriptionIdToken("89880020112233445566", 1))
        assertFalse(TelecomHelper.matchesSubscriptionIdToken("89880020112233445566", 2))
        assertTrue(TelecomHelper.matchesSubscriptionIdToken("2", 2))
        assertTrue(TelecomHelper.matchesSubscriptionIdToken("sub_2", 2))

        val matchedSim2BySubId = TelecomHelper.matchSimForCallHandle(
            handleId = "89880020112233445566",
            resolvedSubId = 2,
            phoneAccountLabel = "Robi",
            activeSims = redactedSims
        )
        assertEquals(2, matchedSim2BySubId?.slotIndex)
        assertEquals("Robi", matchedSim2BySubId?.displayName)

        // Same-carrier dual-SIM: unique-label check stays neutral so resolvedSubId selects SIM 2
        val sameCarrierSims = listOf(
            TelecomSimInfo(slotIndex = 1, subscriptionId = 1, displayName = "Robi", carrierName = "Robi"),
            TelecomSimInfo(slotIndex = 2, subscriptionId = 2, displayName = "Robi", carrierName = "Robi")
        )
        val matchedSameCarrierSim2 = TelecomHelper.matchSimForCallHandle(
            handleId = "89880020112233445566",
            resolvedSubId = 2,
            phoneAccountLabel = "Robi",
            activeSims = sameCarrierSims
        )
        assertEquals(2, matchedSameCarrierSim2?.slotIndex)
    }

    @Test
    fun sipModels_fiveAccountsTransportPortAndProxyValidation() {
        assertEquals(5, MAX_SIP_ACCOUNTS)

        assertEquals(SipTransportProtocol.UDP, SipTransportProtocol.fromNameOrDefault(null))
        assertEquals(SipTransportProtocol.UDP, SipTransportProtocol.fromNameOrDefault(""))
        assertEquals(SipTransportProtocol.UDP, SipTransportProtocol.fromNameOrDefault("unknown"))
        assertEquals(SipTransportProtocol.TCP, SipTransportProtocol.fromNameOrDefault("tcp"))
        assertEquals(SipTransportProtocol.TLS, SipTransportProtocol.fromNameOrDefault("TLS"))

        assertEquals(5060, SipTransportProtocol.UDP.defaultPort)
        assertEquals(5060, SipTransportProtocol.TCP.defaultPort)
        assertEquals(5061, SipTransportProtocol.TLS.defaultPort)

        assertEquals(5060, parseSipPort("", SipTransportProtocol.UDP))
        assertEquals(5060, parseSipPort("  ", SipTransportProtocol.TCP))
        assertEquals(5061, parseSipPort("", SipTransportProtocol.TLS))
        assertEquals(5080, parseSipPort("5080", SipTransportProtocol.UDP))
        assertNull(parseSipPort("0", SipTransportProtocol.UDP))
        assertNull(parseSipPort("70000", SipTransportProtocol.UDP))
        assertNull(parseSipPort("abc", SipTransportProtocol.UDP))

        assertTrue(isValidOutboundProxy(""))
        assertTrue(isValidOutboundProxy("proxy.example.com"))
        assertTrue(isValidOutboundProxy("sip:proxy.example.com:5060"))
        assertTrue(isValidOutboundProxy("sips:edge.example.com:5061;transport=tls"))
        assertFalse(isValidOutboundProxy("bad proxy.com"))
        assertFalse(isValidOutboundProxy("ab"))
    }

    @Test
    fun sipModels_buildsSecondAccountDisplayNameAndServerSuggestions() {
        val existing = listOf(
            SipAccountConfig(
                id = "a1",
                displayName = "Office",
                username = "1001",
                password = "secret",
                serverDomain = "sip.company.com",
                serverPort = 5060,
                outboundProxy = "edge.company.com",
                transport = SipTransportProtocol.UDP
            ),
            SipAccountConfig(
                id = "a2",
                displayName = "Support 1",
                username = "1002",
                password = "secret",
                serverDomain = "tls.company.com",
                serverPort = 5061,
                outboundProxy = "",
                transport = SipTransportProtocol.TLS
            )
        )

        val nameSuggestions = buildDisplayNameSuggestions(
            existingAccounts = existing,
            historyNames = listOf("Personal", "Office")
        )
        assertTrue(nameSuggestions.contains("Support 2"))
        assertTrue(nameSuggestions.contains("Office 2"))
        assertTrue(nameSuggestions.contains("Personal"))

        val serverSuggestions = buildServerSuggestions(
            existingAccounts = existing,
            historyServers = listOf(
                SipServerSuggestion(
                    serverDomain = "sip.company.com",
                    serverPort = 5060,
                    transport = SipTransportProtocol.UDP,
                    outboundProxy = "edge.company.com"
                ),
                SipServerSuggestion(
                    serverDomain = "pbx.branch.net",
                    serverPort = 5080,
                    transport = SipTransportProtocol.TCP,
                    outboundProxy = "proxy.branch.net"
                )
            )
        )
        assertEquals(3, serverSuggestions.size)
        assertEquals("tls.company.com", serverSuggestions[0].serverDomain)
        assertEquals(SipTransportProtocol.TLS, serverSuggestions[0].transport)
        assertEquals("tls.company.com • TLS", serverSuggestions[0].displayLabel())
        assertEquals("pbx.branch.net:5080 • TCP", serverSuggestions[2].displayLabel())
        assertEquals("proxy.branch.net", serverSuggestions[2].outboundProxy)
    }

    @Test
    fun buildDynamicAppColors_replacesAccentWhilePreservingSafetyColors() {
        val customPrimary = Color(0xFF3366CC)
        val customContainer = Color(0xFFD8E2FF)
        val customOnContainer = Color(0xFF001A41)

        val lightDynamic = buildDynamicAppColors(
            scheme = lightColorScheme(
                primary = customPrimary,
                primaryContainer = customContainer,
                onPrimaryContainer = customOnContainer
            ),
            darkTheme = false
        )
        assertEquals(customPrimary, lightDynamic.mint)
        assertEquals(customContainer, lightDynamic.mintSoft)
        assertEquals(customOnContainer, lightDynamic.mintOnSoft)
        assertEquals(LightAppColors.destructive, lightDynamic.destructive)
        assertEquals(LightAppColors.warning, lightDynamic.warning)
        assertEquals(LightAppColors.partialGreen, lightDynamic.partialGreen)
        assertEquals(LightAppColors.favoriteGold, lightDynamic.favoriteGold)

        val darkDynamic = buildDynamicAppColors(
            scheme = darkColorScheme(primary = customPrimary),
            darkTheme = true
        )
        assertTrue(darkDynamic.isDark)
        assertEquals(customPrimary, darkDynamic.mint)
        assertEquals(DarkAppColors.destructive, darkDynamic.destructive)
        assertEquals(DarkAppColors.warning, darkDynamic.warning)
        assertEquals(DarkAppColors.partialGreen, darkDynamic.partialGreen)
        assertEquals(DarkAppColors.favoriteGold, darkDynamic.favoriteGold)
    }

    @Test
    fun buildCustomAppColors_supportsEightShadesAndPreservesSafetyColors() {
        assertEquals(8, AppCustomColorShade.entries.size)
        assertEquals(AppCustomColorShade.OCEAN, AppCustomColorShade.fromNameOrDefault(null))
        assertEquals(AppCustomColorShade.VIOLET, AppCustomColorShade.fromNameOrDefault("violet"))
        assertEquals(AppCustomColorShade.OCEAN, AppCustomColorShade.fromNameOrDefault("nonexistent"))

        AppCustomColorShade.entries.forEach { shade ->
            val light = buildCustomAppColors(shade, darkTheme = false)
            assertFalse(light.isDark)
            assertEquals(shade.lightPrimary, light.mint)
            assertEquals(shade.lightSoft, light.mintSoft)
            assertEquals(shade.lightOnSoft, light.mintOnSoft)
            assertEquals(LightAppColors.destructive, light.destructive)
            assertEquals(LightAppColors.warning, light.warning)
            assertEquals(LightAppColors.partialGreen, light.partialGreen)
            assertEquals(LightAppColors.favoriteGold, light.favoriteGold)

            val dark = buildCustomAppColors(shade, darkTheme = true)
            assertTrue(dark.isDark)
            assertEquals(shade.darkPrimary, dark.mint)
            assertEquals(shade.darkSoft, dark.mintSoft)
            assertEquals(shade.darkOnSoft, dark.mintOnSoft)
            assertEquals(DarkAppColors.destructive, dark.destructive)
            assertEquals(DarkAppColors.warning, dark.warning)
            assertEquals(DarkAppColors.partialGreen, dark.partialGreen)
            assertEquals(DarkAppColors.favoriteGold, dark.favoriteGold)
        }
    }

    @Test
    fun callAudioRouter_resetsAudioModeOnlyWhenStuckInVoiceCallMode() {
        assertTrue(CallAudioRouter.shouldResetAudioModeForRing(AudioManager.MODE_IN_COMMUNICATION))
        assertTrue(CallAudioRouter.shouldResetAudioModeForRing(AudioManager.MODE_IN_CALL))
        assertFalse(CallAudioRouter.shouldResetAudioModeForRing(AudioManager.MODE_NORMAL))
        assertFalse(CallAudioRouter.shouldResetAudioModeForRing(AudioManager.MODE_RINGTONE))
    }

    @Test
    fun overlayPreviewState_runsFullInteractiveMockupLifecycle() {
        val initial = OverlayPreviewState()
        assertEquals(OverlayPreviewPhase.READY, initial.phase)
        assertEquals("00:00", initial.formattedTimer())
        assertEquals(initial, initial.tickSecond())
        assertEquals(initial, initial.toggleSpeaker())

        val incoming = initial.startLiveTest()
        assertEquals(OverlayPreviewPhase.INCOMING, incoming.phase)
        assertFalse(incoming.speakerOn)
        assertEquals(0, incoming.elapsedSeconds)
        assertEquals(incoming, incoming.tickSecond())

        val swipedIncoming = incoming.swipeUp()
        assertEquals(OverlayPreviewPhase.SWIPED_AWAY, swipedIncoming.phase)
        assertTrue(swipedIncoming.wasIncomingBeforeSwipe)
        assertEquals(swipedIncoming, swipedIncoming.tickSecond())
        assertEquals(OverlayPreviewPhase.INCOMING, swipedIncoming.restoreFromSwipe().phase)

        val active = incoming.answer()
        assertEquals(OverlayPreviewPhase.ACTIVE, active.phase)
        val afterTicks = active.tickSecond().tickSecond()
        assertEquals("00:02", afterTicks.formattedTimer())

        val speakerEnabled = afterTicks.toggleSpeaker()
        assertTrue(speakerEnabled.speakerOn)

        val swipedActive = speakerEnabled.swipeUp()
        assertEquals(OverlayPreviewPhase.SWIPED_AWAY, swipedActive.phase)
        assertFalse(swipedActive.wasIncomingBeforeSwipe)
        val swipedTicked = swipedActive.tickSecond()
        assertEquals("00:03", swipedTicked.formattedTimer())
        assertEquals(OverlayPreviewPhase.ACTIVE, swipedTicked.restoreFromSwipe().phase)

        val expanded = swipedTicked.restoreFromSwipe().expandFullScreen()
        assertEquals(OverlayPreviewPhase.EXPANDED, expanded.phase)
        val expandedSpeakerOff = expanded.toggleSpeaker()
        assertFalse(expandedSpeakerOff.speakerOn)
        assertEquals(OverlayPreviewPhase.ACTIVE, expandedSpeakerOff.minimizeToPill().phase)

        val ended = expandedSpeakerOff.declineOrHangup()
        assertEquals(OverlayPreviewPhase.ENDED, ended.phase)
        assertFalse(ended.speakerOn)
    }

    @Test
    fun bangladeshNumberUtils_showsOperatorBadgeOnlyForExactCompleteLengths() {
        // Bangladesh local 01 mobile: must be exactly 11 digits
        assertNull(BangladeshNumberUtils.detectOperatorBadge("017"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("0171234567"))
        assertEquals("GP • BD", BangladeshNumberUtils.detectOperatorBadge("01712345678"))
        assertEquals("Grameenphone • BD", BangladeshNumberUtils.detectFullOperatorBadge("01712345678"))
        assertEquals("ROBI • BD", BangladeshNumberUtils.detectOperatorBadge("01846567655"))
        assertEquals("BL • BD", BangladeshNumberUtils.detectOperatorBadge("01912345678"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("017123456789"))

        // Bangladesh 096 SIP/IPTSP: must be exactly 11 local digits or 13 with +880
        assertNull(BangladeshNumberUtils.detectOperatorBadge("0964920061"))
        assertEquals("Bangla Call • BD", BangladeshNumberUtils.detectOperatorBadge("09649200610"))
        assertEquals("Bangla Call • BD", BangladeshNumberUtils.detectFullOperatorBadge("09649200610"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("096492006109"))
        assertEquals("Bangla Call • BD", BangladeshNumberUtils.detectOperatorBadge("+8809649200610"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+88096492006109"))

        // Unknown 096 prefix still falls back cleanly to generic SIP • BD
        assertEquals("SIP • BD", BangladeshNumberUtils.detectOperatorBadge("09691234567"))
        assertEquals("SIP • BD", BangladeshNumberUtils.detectFullOperatorBadge("09691234567"))

        // Known Bangladesh SIP / IPTSP providers (short in Recent Calls, full in Details)
        assertEquals("Brilliant • BD", BangladeshNumberUtils.detectOperatorBadge("09638123456"))
        assertEquals("Brilliant Connect • BD", BangladeshNumberUtils.detectFullOperatorBadge("09638123456"))
        assertEquals("Brilliant • BD", BangladeshNumberUtils.detectOperatorBadge("09658123456"))
        assertEquals("Brilliant Connect • BD", BangladeshNumberUtils.detectFullOperatorBadge("09658123456"))
        assertEquals("LINK3 • BD", BangladeshNumberUtils.detectOperatorBadge("09678123456"))
        assertEquals("LINK3 (DialIP) • BD", BangladeshNumberUtils.detectFullOperatorBadge("09678123456"))
        assertEquals("Alo • BD", BangladeshNumberUtils.detectOperatorBadge("09699123456"))
        assertEquals("Alo Communications • BD", BangladeshNumberUtils.detectFullOperatorBadge("09699123456"))
        assertEquals("Alaap • BD", BangladeshNumberUtils.detectOperatorBadge("09695123456"))
        assertEquals("Alaap • BD", BangladeshNumberUtils.detectOperatorBadge("09696123456"))
        assertEquals("Alaap • BD", BangladeshNumberUtils.detectOperatorBadge("09697123456"))
        assertEquals("Alaap • BD", BangladeshNumberUtils.detectOperatorBadge("09698123456"))
        assertEquals("Alaap • BD", BangladeshNumberUtils.detectFullOperatorBadge("09696123456"))
        assertEquals("AgniTalk • BD", BangladeshNumberUtils.detectOperatorBadge("09606123456"))
        assertEquals("AgniTalk • BD", BangladeshNumberUtils.detectFullOperatorBadge("09606123456"))
        assertEquals("ADN-OrbiTalk • BD", BangladeshNumberUtils.detectOperatorBadge("09610123456"))
        assertEquals("ADN-OrbiTalk • BD", BangladeshNumberUtils.detectFullOperatorBadge("09610123456"))
        assertEquals("BDcom-Kothon • BD", BangladeshNumberUtils.detectOperatorBadge("09666123456"))
        assertEquals("BDcom-Kothon • BD", BangladeshNumberUtils.detectFullOperatorBadge("09666123456"))
        assertEquals("Amber IT • BD", BangladeshNumberUtils.detectOperatorBadge("09611123456"))
        assertEquals("Amber IT • BD", BangladeshNumberUtils.detectFullOperatorBadge("09611123456"))
        assertEquals("FUSIONNET • BD", BangladeshNumberUtils.detectOperatorBadge("16525"))
        assertEquals("FUSIONNET • BD", BangladeshNumberUtils.detectFullOperatorBadge("16525"))
        assertEquals("FUSIONNET • BD", BangladeshNumberUtils.detectOperatorBadge("+88016525"))
        assertEquals("FUSIONNET • BD", BangladeshNumberUtils.detectOperatorBadge("09604123456"))
        assertEquals("Stardust • BD", BangladeshNumberUtils.detectOperatorBadge("09645123456"))
        assertEquals("STARDUST Telecom Ltd • BD", BangladeshNumberUtils.detectFullOperatorBadge("09645123456"))
        assertEquals("Trust • BD", BangladeshNumberUtils.detectOperatorBadge("09660123456"))
        assertEquals("Trust Innovation LTD • BD", BangladeshNumberUtils.detectFullOperatorBadge("09660123456"))
        assertEquals("WEBLINK • BD", BangladeshNumberUtils.detectOperatorBadge("09647123456"))
        assertEquals("AAMRA • BD", BangladeshNumberUtils.detectOperatorBadge("09653123456"))

        // Bangladesh with +880 / 880 country code: must be exactly 13 digits
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+880171234567"))
        assertEquals("GP • BD", BangladeshNumberUtils.detectOperatorBadge("+8801712345678"))
        assertEquals("ROBI • BD", BangladeshNumberUtils.detectOperatorBadge("8801846567655"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+88017123456789"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("88018465676550"))

        // Bangladesh with 00880 prefix: must be exactly 15 digits
        assertNull(BangladeshNumberUtils.detectOperatorBadge("00880171234567"))
        assertEquals("GP • BD", BangladeshNumberUtils.detectOperatorBadge("008801712345678"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("0088017123456789"))

        // International numbers: only show within standard country length bounds
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+1415555123"))
        assertEquals("USA / Canada", BangladeshNumberUtils.detectOperatorBadge("+14155551234"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+141555512345"))

        assertNull(BangladeshNumberUtils.detectOperatorBadge("+91987654321"))
        assertEquals("India", BangladeshNumberUtils.detectOperatorBadge("+919876543210"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+9198765432109"))

        assertEquals("UK", BangladeshNumberUtils.detectOperatorBadge("+447911123456"))
        assertEquals("United Kingdom", BangladeshNumberUtils.detectFullOperatorBadge("+447911123456"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+44791112345"))

        assertEquals("UAE", BangladeshNumberUtils.detectOperatorBadge("+971501234567"))
        assertEquals("United Arab Emirates", BangladeshNumberUtils.detectFullOperatorBadge("+971501234567"))
        assertNull(BangladeshNumberUtils.detectOperatorBadge("+9715012345678"))
    }

    @Test
    fun addSipAccountDraft_tracksQuickFieldsAndServerSuggestions() {
        val emptyDraft = AddSipAccountDraft(server = "sip.example.com")
        assertFalse(emptyDraft.hasQuickRequiredFields)

        val quickDraft = emptyDraft.copy(username = "1001", password = "secret")
        assertTrue(quickDraft.hasQuickRequiredFields)

        val applied = quickDraft.applyServerSuggestion(
            SipServerSuggestion(
                serverDomain = "tls.pbx.net",
                serverPort = 5061,
                transport = SipTransportProtocol.TLS,
                outboundProxy = "edge.pbx.net"
            )
        )
        assertEquals("1001", applied.username)
        assertEquals("secret", applied.password)
        assertEquals("tls.pbx.net", applied.server)
        assertEquals(SipTransportProtocol.TLS, applied.transport)
        assertEquals("", applied.port)
        assertEquals("edge.pbx.net", applied.outboundProxy)
    }

    @Test
    fun computeTouchMenuOffset_anchorsMenuAtPressCoordinatesWithSafeClamping() {
        val density = 2f
        val rowSize = IntSize(width = 800, height = 160) // 400dp x 80dp

        // Center touch (400px, 80px) -> x = 200dp, y = -40dp relative to bottom-left origin
        val center = computeTouchMenuOffset(Offset(400f, 80f), rowSize, density)
        assertEquals(200f, center.x.value, 0.01f)
        assertEquals(-40f, center.y.value, 0.01f)

        // Far-left edge touch clamps to 8dp inset; top edge maps to -80dp
        val farLeft = computeTouchMenuOffset(Offset(0f, 0f), rowSize, density)
        assertEquals(8f, farLeft.x.value, 0.01f)
        assertEquals(-80f, farLeft.y.value, 0.01f)

        // Far-right edge touch clamps to width - 8dp (392dp); bottom edge maps to 0dp
        val farRight = computeTouchMenuOffset(Offset(800f, 160f), rowSize, density)
        assertEquals(392f, farRight.x.value, 0.01f)
        assertEquals(0f, farRight.y.value, 0.01f)

        // Accessibility fallback (Offset.Unspecified) lands neatly at 25% width, 50% height
        val a11yFallback = computeTouchMenuOffset(Offset.Unspecified, rowSize, density)
        assertEquals(100f, a11yFallback.x.value, 0.01f)
        assertEquals(-40f, a11yFallback.y.value, 0.01f)

        // Zero-sized row returns clean default offset
        assertEquals(DpOffset(16.dp, 0.dp), computeTouchMenuOffset(Offset(50f, 20f), IntSize.Zero, density))
    }

    @Test
    fun launcherBadgeHelper_combinesSimSipAndOfflineMissedCountsAndRecentsClearGuard() {
        assertEquals(0, LauncherBadgeHelper.normalizeBadgeCount(0, 0))
        assertEquals(0, LauncherBadgeHelper.normalizeBadgeCount(-2, -1, -3))
        assertEquals(3, LauncherBadgeHelper.normalizeBadgeCount(2, 1))
        assertEquals(6, LauncherBadgeHelper.normalizeBadgeCount(2, 1, 3))
        assertEquals(5, LauncherBadgeHelper.normalizeBadgeCount(0, 5))
        assertEquals(4, LauncherBadgeHelper.normalizeBadgeCount(0, 0, 4))
        assertEquals(
            LauncherBadgeHelper.MAX_BADGE_COUNT,
            LauncherBadgeHelper.normalizeBadgeCount(700, 500, 200)
        )

        // Fresh versioned channel ID ensures Android/ColorOS applies IMPORTANCE_HIGH + showBadge
        assertEquals("clros_call_missed_v2", CallNotificationBuilder.CHANNEL_MISSED_CALL_ID)

        // Clearing guard allows clearing ONLY when actively viewing Recent Calls (Phone tab, no overlays)
        val recentsRoot = DialerUiState(activeTab = DialerTab.PHONE)
        assertTrue(DialerViewModel.isViewingRecentCallsScreen(recentsRoot))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(activeTab = DialerTab.CONTACTS)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showSettingsScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showAudioCodecsScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showUsageStatisticsScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showCallLogImporterScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showBalanceSettingsScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showAppInfoScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(callDetailNumber = "01712345678")))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(contactDetailId = "contact-1")))
    }

    @Test
    fun bottomMessageDeduplicator_suppressesShortDuplicatesAndReplacesDistinctMessages() {
        val deduplicator = BottomMessageDeduplicator(cooldownMs = 2_500L)

        // Blank messages are ignored
        assertNull(deduplicator.offer("   ", nowMs = 1_000L))

        // First trigger is accepted; repeated triggers while active are suppressed
        assertEquals("Enter a number to call", deduplicator.offer("Enter a number to call", nowMs = 1_000L))
        assertNull(deduplicator.offer("Enter a number to call", nowMs = 1_100L))
        assertNull(deduplicator.offer("  Enter a number to call  ", nowMs = 1_500L))

        // Even right after dismissal, re-triggering within the short cooldown stays suppressed
        deduplicator.onDismissed("Enter a number to call")
        assertNull(deduplicator.offer("Enter a number to call", nowMs = 3_400L))

        // Once the cooldown has elapsed, the same message can be shown again
        assertEquals("Enter a number to call", deduplicator.offer("Enter a number to call", nowMs = 3_500L))

        // A different message is accepted immediately while the first is still active
        assertEquals("Saved to Contacts", deduplicator.offer("Saved to Contacts", nowMs = 3_600L))

        // Late dismissal callback from the replaced message must not clear the new active message
        deduplicator.onDismissed("Enter a number to call")
        assertNull(deduplicator.offer("Saved to Contacts", nowMs = 3_700L))

        // Confirm default translucency constant matches ~82% subtle translucency
        assertEquals(0.82f, BottomMessageBannerDefaults.SURFACE_ALPHA, 0.001f)
    }

    @Test
    fun dialerHeightConfig_clampsScaleSafelyAndPreservesUsableKeyBounds() {
        assertEquals(DialerHeightConfig.MIN_SCALE, DialerHeightConfig.clamp(0.10f), 0.0001f)
        assertEquals(DialerHeightConfig.MAX_SCALE, DialerHeightConfig.clamp(3.00f), 0.0001f)
        assertEquals(DialerHeightConfig.DEFAULT_SCALE, DialerHeightConfig.clamp(Float.NaN), 0.0001f)
        assertEquals(DialerHeightConfig.DEFAULT_SCALE, DialerHeightConfig.clamp(Float.POSITIVE_INFINITY), 0.0001f)

        val minKeyHeight = DialerHeightConfig.resolveKeyHeightDp(60f, DialerHeightConfig.MIN_SCALE)
        val defaultKeyHeight = DialerHeightConfig.resolveKeyHeightDp(60f, DialerHeightConfig.DEFAULT_SCALE)
        val maxKeyHeight = DialerHeightConfig.resolveKeyHeightDp(60f, DialerHeightConfig.MAX_SCALE)
        assertTrue("Min key height must remain >= 48dp touch target", minKeyHeight >= 48f)
        assertTrue(defaultKeyHeight > minKeyHeight)
        assertTrue(maxKeyHeight > defaultKeyHeight && maxKeyHeight <= 112f)
        assertEquals(1.60f, DialerHeightConfig.MAX_SCALE, 0.0001f)
        assertEquals(36, DialerHeightConfig.estimatedScreenCoveragePercent(DialerHeightConfig.MIN_SCALE))
        assertEquals(65, DialerHeightConfig.estimatedScreenCoveragePercent(DialerHeightConfig.MAX_SCALE))

        assertEquals("Compact (82%)", DialerHeightConfig.labelForScale(0.82f))
        assertEquals("Standard (100%)", DialerHeightConfig.labelForScale(1.00f))
        assertEquals("Tall (122%)", DialerHeightConfig.labelForScale(1.22f))
        assertEquals("Extra tall (160%)", DialerHeightConfig.labelForScale(1.60f))
    }

    @Test
    fun contactsJumpRail_ordersStarEnglishBanglaHashAndAppliesThreeContactThreshold() {
        val sampleContacts = listOf(
            ContactItem(id = "1", name = "Alice", phoneNumber = "01700000001", isFavorite = true),
            ContactItem(id = "2", name = "Arif", phoneNumber = "01700000002"),
            ContactItem(id = "3", name = "Amin", phoneNumber = "01700000003"),
            ContactItem(id = "4", name = "Babu", phoneNumber = "01700000004"),
            ContactItem(id = "5", name = "Bilal", phoneNumber = "01700000005"), // Only 2 under B -> hidden on rail
            ContactItem(id = "6", name = "করিম", phoneNumber = "01700000006"),
            ContactItem(id = "7", name = "কামাল", phoneNumber = "01700000007"),
            ContactItem(id = "8", name = "কবির", phoneNumber = "01700000008"), // 3 under ক -> shown on rail
            ContactItem(id = "9", name = "খালিদ", phoneNumber = "01700000009"), // Only 1 under খ -> hidden on rail
            ContactItem(id = "10", name = "+8801712345678", phoneNumber = "+8801712345678") // Unnamed -> #
        )

        val sections = buildContactSections(sampleContacts)
        // Strict list order: ★ -> A -> B -> ক -> খ -> #
        assertEquals(
            listOf(CONTACTS_STAR_SECTION, "A", "B", "ক", "খ", CONTACTS_HASH_SECTION),
            sections.keys.toList()
        )
        assertEquals(1, sections[CONTACTS_STAR_SECTION]?.size)

        // Rail shows ★ (always if present), A (>=3), ক (>=3), # (always at end if present); hides B (2) and খ (1)
        val rail = buildContactsJumpRailEntries(sections)
        assertEquals(
            listOf(CONTACTS_STAR_SECTION, "A", "ক", CONTACTS_HASH_SECTION),
            rail
        )
    }

    @Test
    fun amrWbAndRecordingStorage_validateHeaderResamplingAndPublicFolderNaming() {
        assertTrue(AmrWbAudioEncoder.hasValidAwbHeader("#!AMR-WB\n\u003C\u0001\u0002".toByteArray(Charsets.US_ASCII)))
        assertFalse(AmrWbAudioEncoder.hasValidAwbHeader("RIFF1234WAVE".toByteArray(Charsets.US_ASCII)))
        assertEquals(16_000, AmrWbAudioEncoder.AMR_WB_SAMPLE_RATE_HZ)
        assertEquals(23_850, AmrWbAudioEncoder.AMR_WB_BITRATE_BPS)

        // Linear resampler doubles 8 kHz samples cleanly to 16 kHz
        val pcm8k = shortArrayOf(0, 1000, 2000, 3000)
        val pcm16k = AmrWbAudioEncoder.resamplePcm16Mono(pcm8k, 8_000, 16_000)
        assertEquals(8, pcm16k.size)
        assertEquals(0, pcm16k[0].toInt())
        assertEquals(500, pcm16k[1].toInt())
        assertEquals(1000, pcm16k[2].toInt())

        // Public storage metadata checks
        assertEquals("Music/Call Records", RecordingStorageHelper.PUBLIC_DISPLAY_FOLDER)
        assertEquals("audio/amr-wb", RecordingStorageHelper.mimeTypeForExtension("awb"))
        assertTrue(RecordingStorageHelper.isContentUri("content://media/external/audio/media/42"))
        assertFalse(RecordingStorageHelper.isContentUri("/data/user/0/com.clros/files/rec.awb"))

        val fileName = RecordingStorageHelper.buildPublicFileName(
            callerName = "Rahim / Office",
            callerNumber = "+8801712345678",
            isSim = true,
            extension = "awb",
            timestampMillis = 1_700_000_000_000L
        )
        assertTrue(fileName.endsWith(".awb"))
        assertFalse(fileName.contains("/"))
    }

    @Test
    fun featureSuggestionEngine_enforcesMilestonesPriorityAndOneTimeOnly() {
        val fresh = FeatureSuggestionSnapshot(
            successfulRecordingCount = 1,
            autoRecordEnabled = false,
            hasShownAutoRecordSuggestion = false,
            completedCallCount = 2,
            floatingOverlayEnabled = false,
            hasShownFloatingOverlaySuggestion = false
        )
        // Below 3-call/3-recording threshold -> no banner
        assertNull(FeatureSuggestionEngine.nextSuggestion(fresh))

        // 3rd successful recording -> suggests Auto Call Recording (if still off and not shown before)
        val threeRecordings = fresh.copy(successfulRecordingCount = 3)
        assertEquals(FeatureSuggestion.AUTO_CALL_RECORDING, FeatureSuggestionEngine.nextSuggestion(threeRecordings))
        assertNull(FeatureSuggestionEngine.nextSuggestion(threeRecordings.copy(autoRecordEnabled = true)))
        assertNull(FeatureSuggestionEngine.nextSuggestion(threeRecordings.copy(hasShownAutoRecordSuggestion = true)))

        // 3rd completed call -> suggests Floating Call Overlay (if still off and not shown before)
        val threeCalls = fresh.copy(completedCallCount = 3)
        assertEquals(FeatureSuggestion.FLOATING_CALL_OVERLAY, FeatureSuggestionEngine.nextSuggestion(threeCalls))
        assertNull(FeatureSuggestionEngine.nextSuggestion(threeCalls.copy(floatingOverlayEnabled = true)))
        assertNull(FeatureSuggestionEngine.nextSuggestion(threeCalls.copy(hasShownFloatingOverlaySuggestion = true)))

        // Priority order when multiple are eligible at once: Auto-Record -> Floating Overlay
        val allEligible = fresh.copy(
            successfulRecordingCount = 3,
            completedCallCount = 3
        )
        assertEquals(FeatureSuggestion.AUTO_CALL_RECORDING, FeatureSuggestionEngine.nextSuggestion(allEligible))
        assertEquals(
            FeatureSuggestion.FLOATING_CALL_OVERLAY,
            FeatureSuggestionEngine.nextSuggestion(allEligible.copy(hasShownAutoRecordSuggestion = true))
        )
        assertNull(
            FeatureSuggestionEngine.nextSuggestion(
                allEligible.copy(
                    hasShownAutoRecordSuggestion = true,
                    hasShownFloatingOverlaySuggestion = true
                )
            )
        )
    }

    @Test
    fun overlayPermissionChecker_rejectsReinstallFalsePositivesAndProbeFailures() {
        // Genuine grant: Settings true + AppOps MODE_ALLOWED + WindowManager probe passed
        assertTrue(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.ALLOWED,
                    probeResult = OverlayProbeResult.PASSED
                )
            )
        )

        // Worker-thread check before probe cache exists is allowed only if Settings & AppOps agree
        assertTrue(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.ALLOWED,
                    probeResult = OverlayProbeResult.NOT_RUN
                )
            )
        )

        // Reinstall false positive: Settings returns true, but AppOps is MODE_DEFAULT or DENIED
        assertFalse(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.DEFAULT,
                    probeResult = OverlayProbeResult.PASSED
                )
            )
        )
        assertFalse(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.DENIED,
                    probeResult = OverlayProbeResult.NOT_RUN
                )
            )
        )

        // OEM block: Settings + AppOps report allowed, yet WindowManager rejects TYPE_APPLICATION_OVERLAY
        assertFalse(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.ALLOWED,
                    probeResult = OverlayProbeResult.FAILED
                )
            )
        )

        // Settings false always denies regardless of other signals
        assertFalse(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = false,
                    appOpsStatus = OverlayAppOpsStatus.ALLOWED,
                    probeResult = OverlayProbeResult.PASSED
                )
            )
        )

        // If AppOps is unavailable on a device, only a live passed WindowManager probe can grant
        assertFalse(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.UNAVAILABLE,
                    probeResult = OverlayProbeResult.NOT_RUN
                )
            )
        )
        assertTrue(
            OverlayPermissionChecker.evaluateVerdict(
                OverlayPermissionSignals(
                    settingsCanDrawOverlays = true,
                    appOpsStatus = OverlayAppOpsStatus.UNAVAILABLE,
                    probeResult = OverlayProbeResult.PASSED
                )
            )
        )

        // AppOps integer mode mapping
        assertEquals(OverlayAppOpsStatus.ALLOWED, OverlayPermissionChecker.mapAppOpsMode(AppOpsManager.MODE_ALLOWED))
        assertEquals(OverlayAppOpsStatus.DEFAULT, OverlayPermissionChecker.mapAppOpsMode(AppOpsManager.MODE_DEFAULT))
        assertEquals(OverlayAppOpsStatus.DENIED, OverlayPermissionChecker.mapAppOpsMode(AppOpsManager.MODE_IGNORED))
        assertEquals(OverlayAppOpsStatus.DENIED, OverlayPermissionChecker.mapAppOpsMode(AppOpsManager.MODE_ERRORED))
    }

    @Test
    fun callerAvatarResolver_classifiesAllSixVariantsAndAppliesThemeColorRules() {
        // 1a: Saved contact with Latin or Bangla letter
        val latinSaved = CallerAvatarResolver.resolve(isSavedContact = true, displayName = "sarah")
        assertEquals(CallerAvatarKind.SAVED_INITIAL, latinSaved.kind)
        assertEquals("S", latinSaved.initial)

        val banglaSaved = CallerAvatarResolver.resolve(isSavedContact = true, displayName = "করিম")
        assertEquals(CallerAvatarKind.SAVED_INITIAL, banglaSaved.kind)
        assertEquals("ক", banglaSaved.initial)

        // 1b: Saved contact without a displayable letter
        val silhouetteSaved = CallerAvatarResolver.resolve(isSavedContact = true, displayName = "01712345678")
        assertEquals(CallerAvatarKind.SAVED_SILHOUETTE, silhouetteSaved.kind)
        assertNull(silhouetteSaved.initial)

        // 2: Unsaved normal caller
        val unsaved = CallerAvatarResolver.resolve(isSavedContact = false, displayName = null)
        assertEquals(CallerAvatarKind.UNSAVED, unsaved.kind)

        // 3a: Unsaved suspicious caller (3+ missed or short calls in 24h)
        val warning = CallerAvatarResolver.resolve(
            isSavedContact = false,
            displayName = null,
            recentCallCount24h = 3,
            recentMissedOrShortCount24h = 3
        )
        assertEquals(CallerAvatarKind.WARNING, warning.kind)

        // 3b: Unsaved repeated-call burst (6+ calls, capped at 25+)
        val manyCalls = CallerAvatarResolver.resolve(
            isSavedContact = false,
            displayName = null,
            recentCallCount24h = 8,
            recentMissedOrShortCount24h = 5
        )
        assertEquals(CallerAvatarKind.WARNING_MANY_CALLS, manyCalls.kind)
        assertEquals("8+", manyCalls.repeatCountLabel)

        val cappedManyCalls = CallerAvatarResolver.resolve(
            isSavedContact = false,
            displayName = null,
            recentCallCount24h = 40
        )
        assertEquals("25+", cappedManyCalls.repeatCountLabel)

        // 4: Blocked / manually marked Spam always overrides
        val spam = CallerAvatarResolver.resolve(
            isSavedContact = false,
            displayName = null,
            isBlockedOrSpam = true,
            recentCallCount24h = 12
        )
        assertEquals(CallerAvatarKind.SPAM, spam.kind)

        // Theme color rule: Default uses varied palette; System/Custom uses theme accent ONLY for saved contacts
        val singleAccent = Color(0xFF1A73E8)
        assertEquals(
            avatarColorForName("Sarah"),
            CallerAvatarResolver.resolveBackgroundColor(latinSaved, "Sarah", AppColorSource.DEFAULT, singleAccent)
        )
        assertEquals(
            singleAccent,
            CallerAvatarResolver.resolveBackgroundColor(latinSaved, "Sarah", AppColorSource.SYSTEM, singleAccent)
        )
        assertEquals(
            singleAccent,
            CallerAvatarResolver.resolveBackgroundColor(silhouetteSaved, "123", AppColorSource.CUSTOM, singleAccent)
        )
        assertEquals(
            CallerAvatarColors.UnsavedSlate,
            CallerAvatarResolver.resolveBackgroundColor(unsaved, "0171", AppColorSource.CUSTOM, singleAccent)
        )
        assertEquals(
            CallerAvatarColors.WarningAmber,
            CallerAvatarResolver.resolveBackgroundColor(warning, "0171", AppColorSource.SYSTEM, singleAccent)
        )
        assertEquals(
            CallerAvatarColors.ManyCallsOrange,
            CallerAvatarResolver.resolveBackgroundColor(manyCalls, "0171", AppColorSource.CUSTOM, singleAccent)
        )
        assertEquals(
            CallerAvatarColors.SpamRed,
            CallerAvatarResolver.resolveBackgroundColor(spam, "0171", AppColorSource.SYSTEM, singleAccent)
        )
    }

    @Test
    fun callerAvatarResolver_computes24HourBurstStatsCorrectly() {
        val now = 1_700_000_000_000L
        val logs = listOf(
            CallLogEntity(id = 1, number = "+8801846567655", displayName = null, direction = CallDirection.MISSED.name, durationSeconds = 0, timestampMillis = now - 1_000L),
            CallLogEntity(id = 2, number = "01846567655", displayName = null, direction = CallDirection.INCOMING.name, durationSeconds = 5, timestampMillis = now - 60_000L),
            CallLogEntity(id = 3, number = "01846567655", displayName = null, direction = CallDirection.MISSED.name, durationSeconds = 0, timestampMillis = now - 120_000L),
            // Older than 24h -> must be ignored
            CallLogEntity(id = 4, number = "01846567655", displayName = null, direction = CallDirection.MISSED.name, durationSeconds = 0, timestampMillis = now - 90_000_000L)
        )
        val stats = CallerAvatarResolver.computeRecentBurstStats(logs, nowMillis = now)
        val key = BangladeshNumberUtils.canonicalKey("01846567655")
        assertEquals(3, stats[key]?.totalCalls24h)
        assertEquals(3, stats[key]?.missedOrShortCalls24h)
    }

    @Test
    fun callerAvatarResolver_detectsEnglishBanglaScriptsAndAppliesWaveCutoutOnlyToSavedAvatars() {
        // English Latin initials -> LATIN_SERIF
        assertEquals(AvatarLetterScript.LATIN_SERIF, CallerAvatarResolver.detectLetterScript("A"))
        assertEquals(AvatarLetterScript.LATIN_SERIF, CallerAvatarResolver.detectLetterScript("Z"))
        assertEquals(AvatarLetterScript.LATIN_SERIF, CallerAvatarResolver.detectLetterScript("r"))

        // Bangla vowels & consonants -> BANGLA
        assertEquals(AvatarLetterScript.BANGLA, CallerAvatarResolver.detectLetterScript("অ"))
        assertEquals(AvatarLetterScript.BANGLA, CallerAvatarResolver.detectLetterScript("আ"))
        assertEquals(AvatarLetterScript.BANGLA, CallerAvatarResolver.detectLetterScript("ক"))
        assertEquals(AvatarLetterScript.BANGLA, CallerAvatarResolver.detectLetterScript("ম"))
        assertEquals(AvatarLetterScript.BANGLA, CallerAvatarResolver.detectLetterScript("হ"))

        // Other scripts / blank -> OTHER
        assertEquals(AvatarLetterScript.OTHER, CallerAvatarResolver.detectLetterScript("Ω"))
        assertEquals(AvatarLetterScript.OTHER, CallerAvatarResolver.detectLetterScript(null))

        // Wave-cutout style applies ONLY to SAVED_INITIAL and SAVED_SILHOUETTE
        assertTrue(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.SAVED_INITIAL))
        assertTrue(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.SAVED_SILHOUETTE))
        assertFalse(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.UNSAVED))
        assertFalse(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.WARNING))
        assertFalse(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.WARNING_MANY_CALLS))
        assertFalse(CallerAvatarResolver.usesWaveCutoutStyle(CallerAvatarKind.SPAM))

        // Adaptive shadow darkens any palette background color with 38% alpha
        val greenBg = Color(0xFF25C16F)
        val shadow = CallerAvatarResolver.computeAdaptiveShadowColor(greenBg)
        assertEquals(0.38f, shadow.alpha, 0.001f)
        assertTrue(shadow.red < greenBg.red && shadow.green < greenBg.green && shadow.blue < greenBg.blue)
    }

    @Test
    fun resolveDialpadCallButtonMode_handlesSingleSimDualSimAndMultiSipRules() {
        // Only SIP mode always uses SIP-only pill
        assertEquals(
            DialpadCallButtonMode.SIP_ONLY,
            resolveDialpadCallButtonMode(AppCallingMode.ONLY_SIP, 2, 2, DualSimCallButtonStyle.UNIFIED_BUTTON)
        )

        // Single SIM + AUTO style: smart rule based on SIP count (0 -> swipeable, 1 -> 2-part split, 2+ -> unified)
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 0, DualSimCallButtonStyle.AUTO)
        )
        assertEquals(
            DialpadCallButtonMode.SPLIT_ONE_SIM_ONE_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 1, DualSimCallButtonStyle.AUTO)
        )
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 2, DualSimCallButtonStyle.AUTO)
        )
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 4, DualSimCallButtonStyle.AUTO)
        )

        // Single SIM + explicit SWIPE_UP_FOR_SIP style -> always swipeable SIM/SIP pill
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 0, DualSimCallButtonStyle.SWIPE_UP_FOR_SIP)
        )
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 1, DualSimCallButtonStyle.SWIPE_UP_FOR_SIP)
        )
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 3, DualSimCallButtonStyle.SWIPE_UP_FOR_SIP)
        )

        // Single SIM + explicit UNIFIED_BUTTON style -> always unified button opening account chooser
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 0, DualSimCallButtonStyle.UNIFIED_BUTTON)
        )
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 1, DualSimCallButtonStyle.UNIFIED_BUTTON)
        )
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 1, 2, DualSimCallButtonStyle.UNIFIED_BUTTON)
        )

        // Dual SIM -> AUTO & SWIPE_UP_FOR_SIP use swipeable pill; UNIFIED_BUTTON uses unified chooser
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 2, 1, DualSimCallButtonStyle.AUTO)
        )
        assertEquals(
            DialpadCallButtonMode.SWIPEABLE_SIM_SIP,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 2, 1, DualSimCallButtonStyle.SWIPE_UP_FOR_SIP)
        )
        assertEquals(
            DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER,
            resolveDialpadCallButtonMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, 2, 1, DualSimCallButtonStyle.UNIFIED_BUTTON)
        )
    }

    @Test
    fun resolveCallNetworkPill_displaysLiveQualityBarsAndTierTextForSimAndSipCalls() {
        val strongSimDevice = LiveDeviceNetworkStatus(
            isConnected = true,
            transportLabel = "WiFi",
            cellularTechLabel = "4G VoLTE",
            cellularSignalLevel = 4,
            wifiSignalLevel = 3
        )
        val weakSimDevice = LiveDeviceNetworkStatus(
            isConnected = false,
            transportLabel = "Offline",
            cellularTechLabel = "Cellular",
            cellularSignalLevel = 1,
            wifiSignalLevel = null
        )

        // Regular SIM call uses live cellular signal bars & quality tier (not Wi-Fi)
        val regularSim = resolveCallNetworkPill(
            isSimCall = true,
            isWifiCalling = false,
            tier = NetworkQualityTier.GOOD,
            liveNetwork = strongSimDevice
        )
        assertTrue(regularSim.isConnected)
        assertEquals(NetworkQualityTier.EXCELLENT, regularSim.tier)
        assertEquals(4, regularSim.bars)
        assertEquals("Excellent", regularSim.label)

        // VoWiFi SIM call uses live Wi-Fi signal bars & quality tier
        val vowifiSim = resolveCallNetworkPill(
            isSimCall = true,
            isWifiCalling = true,
            tier = NetworkQualityTier.EXCELLENT,
            liveNetwork = strongSimDevice
        )
        assertTrue(vowifiSim.isConnected)
        assertEquals(NetworkQualityTier.GOOD, vowifiSim.tier)
        assertEquals(3, vowifiSim.bars)
        assertEquals("Good", vowifiSim.label)

        // Cellular SIM call when internet data is OFF -> still connected with live cellular quality
        val simWeak = resolveCallNetworkPill(
            isSimCall = true,
            isWifiCalling = false,
            tier = NetworkQualityTier.EXCELLENT,
            liveNetwork = weakSimDevice
        )
        assertTrue(simWeak.isConnected)
        assertEquals(NetworkQualityTier.POOR, simWeak.tier)
        assertEquals(1, simWeak.bars)
        assertEquals("Poor", simWeak.label)

        // SIP VoIP call uses VoIP tier and bars directly
        val sipFair = resolveCallNetworkPill(
            isSimCall = false,
            isWifiCalling = false,
            tier = NetworkQualityTier.FAIR,
            liveNetwork = strongSimDevice,
            bars = 2
        )
        assertTrue(sipFair.isConnected)
        assertEquals(NetworkQualityTier.FAIR, sipFair.tier)
        assertEquals(2, sipFair.bars)
        assertEquals("Fair", sipFair.label)

        // SIP VoIP call when device is offline -> Offline / 0 bars
        val sipOffline = resolveCallNetworkPill(
            isSimCall = false,
            isWifiCalling = false,
            tier = NetworkQualityTier.EXCELLENT,
            liveNetwork = weakSimDevice
        )
        assertFalse(sipOffline.isConnected)
        assertEquals(NetworkQualityTier.DISCONNECTED, sipOffline.tier)
        assertEquals(0, sipOffline.bars)
        assertEquals("Offline", sipOffline.label)
    }

    @Test
    fun callOverlayController_formatsShortSimSlotMiniNumberAndCarrierCountryMetadataWithoutInOut() {
        val savedRobiCall = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            displayName = "Sarah Rahman",
            remoteNumber = "01846567655",
            isIncoming = true,
            isSimCall = true,
            accountSlot = 1,
            accountLabel = "Grameenphone"
        )
        assertEquals("SIM1", CallOverlayController.formatSlotBadge(savedRobiCall))
        assertEquals("01846567655", CallOverlayController.formatMiniNumber(savedRobiCall))
        assertEquals("Robi • BD", CallOverlayController.formatMetaSubtitle(savedRobiCall))

        val activeRobiCall = savedRobiCall.copy(phase = CallPhase.CONNECTED, durationSeconds = 65)
        assertEquals("01:05 • Robi • BD", CallOverlayController.formatMetaSubtitle(activeRobiCall))

        val heldRobiCall = savedRobiCall.copy(phase = CallPhase.ON_HOLD, durationSeconds = 12)
        assertEquals("Hold 00:12 • Robi • BD", CallOverlayController.formatMetaSubtitle(heldRobiCall))

        val unsavedUkCall = CallUiState(
            phase = CallPhase.OUTGOING_CALLING,
            displayName = "",
            remoteNumber = "+447911123456",
            isIncoming = false,
            isSimCall = true,
            accountSlot = 2,
            accountLabel = "Robi"
        )
        assertEquals("SIM2", CallOverlayController.formatSlotBadge(unsavedUkCall))
        assertNull(CallOverlayController.formatMiniNumber(unsavedUkCall))
        assertEquals("Calling… • United Kingdom", CallOverlayController.formatMetaSubtitle(unsavedUkCall))
        assertEquals(
            "Ringing… • United Kingdom",
            CallOverlayController.formatMetaSubtitle(unsavedUkCall.copy(statusDetail = "Ringing…"))
        )
    }

    @Test
    fun computeSpotlightMenuTopPx_opensBelowRowFlipsAboveNearBottomAndClampsSafely() {
        val containerH = 2000f
        val menuH = 420f
        val gap = 16f
        val topInset = 100f
        val bottomInset = 120f

        // Normal middle row -> opens directly below held row (rowBottom + gap)
        val belowTop = computeSpotlightMenuTopPx(
            rowTopPx = 500f,
            rowBottomPx = 640f,
            menuHeightPx = menuH,
            containerHeightPx = containerH,
            gapPx = gap,
            topInsetPx = topInset,
            bottomInsetPx = bottomInset
        )
        assertEquals(656f, belowTop, 0.01f)

        // Bottom-area row where below would clip -> flips cleanly above held row (rowTop - gap - menuH)
        val aboveTop = computeSpotlightMenuTopPx(
            rowTopPx = 1580f,
            rowBottomPx = 1720f,
            menuHeightPx = menuH,
            containerHeightPx = containerH,
            gapPx = gap,
            topInsetPx = topInset,
            bottomInsetPx = bottomInset
        )
        assertEquals(1144f, aboveTop, 0.01f)

        // Very tight viewport where neither side fits without overlap -> clamps within safe top/bottom insets
        val clampedTop = computeSpotlightMenuTopPx(
            rowTopPx = 300f,
            rowBottomPx = 440f,
            menuHeightPx = 500f,
            containerHeightPx = 700f,
            gapPx = gap,
            topInsetPx = 80f,
            bottomInsetPx = 80f
        )
        assertTrue(clampedTop >= 80f && clampedTop <= 120f)
    }

    @Test
    fun sipManagerBackgroundKeepAlive_respectsMasterToggleReceiveCallsAndBackgroundAlive() {
        val fullReceiveBg = SipAccountConfig(
            id = "a1",
            displayName = "Office",
            username = "1001",
            password = "secret",
            receiveIncomingCalls = true,
            keepAliveInBackground = true
        )
        val receiveForegroundOnly = SipAccountConfig(
            id = "a2",
            displayName = "Personal",
            username = "1002",
            password = "secret",
            receiveIncomingCalls = true,
            keepAliveInBackground = false
        )
        val outboundOnly = SipAccountConfig(
            id = "a3",
            displayName = "Outbound",
            username = "1003",
            password = "secret",
            receiveIncomingCalls = false,
            keepAliveInBackground = true
        )

        // Master SIP disabled -> never keep background service alive unless a call is active
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = false,
                accounts = listOf(fullReceiveBg),
                pausedIds = emptySet(),
                hasActiveCall = false
            )
        )
        assertTrue(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = false,
                accounts = listOf(fullReceiveBg),
                pausedIds = emptySet(),
                hasActiveCall = true
            )
        )

        // Receive=Yes + BackgroundAlive=On + unpaused -> keep service alive
        assertTrue(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(fullReceiveBg),
                pausedIds = emptySet(),
                hasActiveCall = false
            )
        )

        // Paused account -> do not keep service alive
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(fullReceiveBg),
                pausedIds = setOf("a1"),
                hasActiveCall = false
            )
        )

        // Receive=Yes + BackgroundAlive=Off -> do not keep service alive in background
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(receiveForegroundOnly),
                pausedIds = emptySet(),
                hasActiveCall = false
            )
        )

        // Receive=No (outbound-only) even if BackgroundAlive flag true -> do not keep service alive
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(outboundOnly),
                pausedIds = emptySet(),
                hasActiveCall = false
            )
        )

        val secondReceiveBg = SipAccountConfig(
            id = "a4",
            displayName = "Backup",
            username = "1004",
            password = "secret",
            receiveIncomingCalls = true,
            keepAliveInBackground = true
        )

        // All saved accounts paused -> hide notification / stop service
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(fullReceiveBg, secondReceiveBg),
                pausedIds = setOf("a1", "a4"),
                hasActiveCall = false
            )
        )

        // One active account + another paused -> keep service alive
        assertTrue(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(fullReceiveBg, secondReceiveBg),
                pausedIds = setOf("a1"),
                hasActiveCall = false
            )
        )

        // Active call overrides all paused accounts
        assertTrue(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = listOf(fullReceiveBg, secondReceiveBg),
                pausedIds = setOf("a1", "a4"),
                hasActiveCall = true
            )
        )

        // No saved accounts and no active call -> stop service
        assertFalse(
            SipManager.shouldKeepServiceAliveInBackground(
                sipFeatureEnabled = true,
                accounts = emptyList(),
                pausedIds = emptySet(),
                hasActiveCall = false
            )
        )
    }

    @Test
    fun resolveDialpadCallButtonMode_returnsSimOnlyWhenSipFeatureDisabledInDefaultMode() {
        assertEquals(
            DialpadCallButtonMode.SIM_ONLY,
            resolveDialpadCallButtonMode(
                callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                activeSimCount = 1,
                sipAccountCount = 2,
                dualSimStyle = DualSimCallButtonStyle.AUTO,
                sipFeatureEnabled = false
            )
        )
        assertEquals(
            DialpadCallButtonMode.SIM_ONLY,
            resolveDialpadCallButtonMode(
                callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                activeSimCount = 2,
                sipAccountCount = 3,
                dualSimStyle = DualSimCallButtonStyle.UNIFIED_BUTTON,
                sipFeatureEnabled = false
            )
        )
        assertEquals(
            DialpadCallButtonMode.SIP_ONLY,
            resolveDialpadCallButtonMode(
                callingMode = AppCallingMode.ONLY_SIP,
                activeSimCount = 1,
                sipAccountCount = 1,
                dualSimStyle = DualSimCallButtonStyle.AUTO,
                sipFeatureEnabled = false
            )
        )
    }

    @Test
    fun t9SearchEngine_returnsAllMatchingContactsWithoutThirtyItemTruncation() {
        val contacts = (1..45).map { idx ->
            ContactItem(
                id = "c_$idx",
                name = "Contact $idx",
                phoneNumber = "01710000${idx.toString().padStart(3, '0')}"
            )
        }
        val matches = T9SearchEngine.search("0171", contacts)
        assertEquals(45, matches.size)
    }

    @Test
    fun formatSipCallOptionsSummary_formatsCompactShrunkStatusLabels() {
        assertEquals(
            "Receive: Yes · Background: On",
            com.clros.ui.screens.formatSipCallOptionsSummary(
                receiveIncomingCalls = true,
                keepAliveInBackground = true
            )
        )
        assertEquals(
            "Receive: Yes · Background: Off",
            com.clros.ui.screens.formatSipCallOptionsSummary(
                receiveIncomingCalls = true,
                keepAliveInBackground = false
            )
        )
        assertEquals(
            "Receive: No",
            com.clros.ui.screens.formatSipCallOptionsSummary(
                receiveIncomingCalls = false,
                keepAliveInBackground = true
            )
        )
        assertEquals(
            "Receive: No",
            com.clros.ui.screens.formatSipCallOptionsSummary(
                receiveIncomingCalls = false,
                keepAliveInBackground = false
            )
        )
    }

    @Test
    fun appCryptoVault_encryptsAndDecryptsWithUniqueIvAndLegacyPassthrough() {
        val secret = "09649644260 • Rahim Office"
        val enc1 = AppCryptoVault.encrypt(secret)
        val enc2 = AppCryptoVault.encrypt(secret)

        assertTrue(AppCryptoVault.isEncrypted(enc1))
        assertTrue(AppCryptoVault.isEncrypted(enc2))
        assertTrue("Fresh random IV must produce distinct ciphertexts", enc1 != enc2)
        assertEquals(secret, AppCryptoVault.decrypt(enc1))
        assertEquals(secret, AppCryptoVault.decrypt(enc2))

        // Already-encrypted payloads are not double-encrypted
        assertEquals(enc1, AppCryptoVault.encrypt(enc1))

        // Legacy plaintext rows remain readable without error
        assertEquals("legacy_plain_01712345678", AppCryptoVault.decrypt("legacy_plain_01712345678"))
        assertNull(AppCryptoVault.encryptNullable(null))
        assertNull(AppCryptoVault.decryptNullable(null))

        // Redaction helpers mask phone numbers and file paths
        assertEquals("096***60", AppCryptoVault.redactPhoneOrUser("09649644260"))
        assertEquals("<redacted.awb>", AppCryptoVault.redactPath("/storage/emulated/0/Music/Call Records/call_123.awb"))
    }

    @Test
    fun screenPrivacyController_defaultsToOff() {
        assertFalse(ScreenPrivacyController.isEnabled.value)
    }

    @Test
    fun secureLogger_sanitizesBearerTokensSecretsAndPhoneNumbers() {
        val raw = """Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig {"password":"mySecret123","balance":10000.00} caller=09649644260"""
        val sanitized = SecureLogger.sanitize(raw)

        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(sanitized.contains("mySecret123"))
        assertFalse(sanitized.contains("10000.00"))
        assertFalse(sanitized.contains("09649644260"))
        assertTrue(sanitized.contains("Bearer <redacted>"))
        assertTrue(sanitized.contains("096***60"))
    }

    @Test
    fun sipBillingClient_detectsAmarIpAndWeblinkOnly() {
        assertEquals(
            SipBillingProvider.AMARIP,
            SipBillingClient.detectBillingProvider(username = "09649644260", serverDomain = "sip.amarip.net")
        )
        assertEquals(
            SipBillingProvider.AMARIP,
            SipBillingClient.detectBillingProvider(username = "1001", serverDomain = "103.170.231.10")
        )
        assertEquals(
            SipBillingProvider.WEBLINK,
            SipBillingClient.detectBillingProvider(username = "09647123456", serverDomain = "103.129.202.202")
        )
        assertEquals(
            SipBillingProvider.WEBLINK,
            SipBillingClient.detectBillingProvider(username = "user1", serverDomain = "billing.webvoice.net")
        )
        assertNull(
            SipBillingClient.detectBillingProvider(username = "09638123456", serverDomain = "sip.brilliant.com.bd")
        )
        assertEquals("https://billing.amarip.net", SipBillingProvider.AMARIP.baseUrl)
        assertEquals("https://billing.webvoice.net", SipBillingProvider.WEBLINK.baseUrl)
        assertEquals("https://t.me/Fahim_Dev", SipBillingClient.TELEGRAM_SUPPORT_URL)
    }

    @Test
    fun sipBillingClient_formatsSmallLargeAndHugeTakaBalancesWithoutClipping() {
        assertEquals("৳1.56", SipBillingClient.formatTakaBalance(1.5594))
        assertEquals("৳10,000.00", SipBillingClient.formatTakaBalance(10_000.0))
        assertEquals("৳99,999.99", SipBillingClient.formatTakaBalance(99_999.99))
        assertEquals("৳1,250,000.00", SipBillingClient.formatTakaBalance(1_250_000.0, compactForTightChip = false))
        assertEquals("৳1.25M", SipBillingClient.formatTakaBalance(1_250_000.0, compactForTightChip = true))
        assertEquals("-৳42.50", SipBillingClient.formatTakaBalance(-42.5))
        assertEquals("৳0.00", SipBillingClient.formatTakaBalance(Double.NaN))

        // Low-balance color thresholds: < 10 red, 10..<20 yellow, >= 20 normal
        assertEquals(SipBalanceTier.CRITICAL_RED, SipBillingClient.resolveBalanceTier(-2.0))
        assertEquals(SipBalanceTier.CRITICAL_RED, SipBillingClient.resolveBalanceTier(0.0))
        assertEquals(SipBalanceTier.CRITICAL_RED, SipBillingClient.resolveBalanceTier(9.99))
        assertEquals(SipBalanceTier.LOW_YELLOW, SipBillingClient.resolveBalanceTier(10.0))
        assertEquals(SipBalanceTier.LOW_YELLOW, SipBillingClient.resolveBalanceTier(15.50))
        assertEquals(SipBalanceTier.LOW_YELLOW, SipBillingClient.resolveBalanceTier(19.99))
        assertEquals(SipBalanceTier.NORMAL, SipBillingClient.resolveBalanceTier(20.0))
        assertEquals(SipBalanceTier.NORMAL, SipBillingClient.resolveBalanceTier(10_000.0))
    }

    @Test
    fun sipBillingClient_enforcesCooldownAndTwoRetryCap() {
        val t0 = 1_700_000_000_000L
        assertTrue(SipBillingClient.shouldRefreshBalance(lastSyncedAtMillis = 0L, nowMillis = t0, force = false))
        assertFalse(
            SipBillingClient.shouldRefreshBalance(
                lastSyncedAtMillis = t0,
                nowMillis = t0 + 30L * 60L * 1000L,
                force = false
            )
        )
        assertTrue(
            SipBillingClient.shouldRefreshBalance(
                lastSyncedAtMillis = t0,
                nowMillis = t0 + SipBillingClient.BALANCE_COOLDOWN_MS,
                force = false
            )
        )
        assertTrue(
            SipBillingClient.shouldRefreshBalance(
                lastSyncedAtMillis = t0,
                nowMillis = t0 + 5_000L,
                force = true
            )
        )

        val baseState = SipAccountBillingUiState(
            accountId = "acc_1",
            accountLabel = "BanglaCall",
            username = "09649644260",
            accountSlot = 1,
            provider = SipBillingProvider.AMARIP
        )
        assertTrue(baseState.copy(failedRetryCount = 0).canRetry)
        assertTrue(baseState.copy(failedRetryCount = 1).canRetry)
        assertFalse(baseState.copy(failedRetryCount = 2).canRetry)
    }

    @Test
    fun sipBillingClient_mapsCdrEntriesToOutgoingIncomingAndMissedCallLogDrafts() {
        val parsedTs = SipBillingClient.parseIsoTimestampMillis("2026-11-29T03:03:33.828000")
        assertTrue("Microseconds ISO timestamp must parse cleanly", parsedTs > 0L)

        val outgoingEntry = SipCdrEntry(
            id = 54167845L,
            callUuid = "39e9c1ae-d6a4-4a6e-8b5e-c14f9dc3ca29",
            callerNumber = "09649644260",
            calleeNumber = "09649200610",
            status = "completed",
            sipStatusCode = 200,
            hangupCause = "switch_bye",
            startTimeRaw = "2026-11-29T03:03:33.828000",
            timestampMillis = parsedTs,
            durationSeconds = 17,
            billableDuration = 17,
            callCost = 0.0,
            ratePerMinute = 0.0
        )
        val outgoingDraft = SipBillingClient.toCallLogDraft(outgoingEntry, "09649644260", accountSlot = 1)
        assertEquals("09649200610", outgoingDraft?.number)
        assertEquals(CallDirection.OUTGOING, outgoingDraft?.direction)
        assertEquals(17, outgoingDraft?.durationSeconds)

        val incomingEntry = outgoingEntry.copy(
            callUuid = "uuid-incoming",
            callerNumber = "01712345678",
            calleeNumber = "09649644260",
            durationSeconds = 42
        )
        val incomingDraft = SipBillingClient.toCallLogDraft(incomingEntry, "09649644260", accountSlot = 1)
        assertEquals("01712345678", incomingDraft?.number)
        assertEquals(CallDirection.INCOMING, incomingDraft?.direction)

        val missedEntry = outgoingEntry.copy(
            callUuid = "uuid-missed",
            callerNumber = "01812345678",
            calleeNumber = "09649644260",
            status = "missed",
            sipStatusCode = 487,
            durationSeconds = 0
        )
        val missedDraft = SipBillingClient.toCallLogDraft(missedEntry, "09649644260", accountSlot = 1)
        assertEquals("01812345678", missedDraft?.number)
        assertEquals(CallDirection.MISSED, missedDraft?.direction)
    }

    @Test
    fun sipManager_selectsStandardRtpForUdpTcpAndSrtpForTlsOnly() {
        assertEquals(
            MediaEncryption.None,
            SipManager.resolveMediaEncryptionForTransport(SipTransportProtocol.UDP)
        )
        assertEquals(
            MediaEncryption.None,
            SipManager.resolveMediaEncryptionForTransport(SipTransportProtocol.TCP)
        )
        assertEquals(
            MediaEncryption.SRTP,
            SipManager.resolveMediaEncryptionForTransport(SipTransportProtocol.TLS)
        )
    }

    @Test
    fun appCryptoVault_envelopeV2RoundTripLegacyV1ReadAndCacheWork() {
        AppCryptoVault.clearCacheForTest()
        val secretNumber = "+8801712345678"
        val encryptedV2 = AppCryptoVault.encrypt(secretNumber)
        assertTrue("New writes must use fast enc:v2 envelope format", encryptedV2.startsWith("enc:v2:"))
        assertTrue(AppCryptoVault.isEncrypted(encryptedV2))
        assertEquals(secretNumber, AppCryptoVault.decrypt(encryptedV2))

        // Clearing cache forces fresh decryption with DEK and repopulates cache
        AppCryptoVault.clearCacheForTest()
        assertEquals(0, AppCryptoVault.cacheSizeForTest())
        assertEquals(secretNumber, AppCryptoVault.decrypt(encryptedV2))
        assertEquals(1, AppCryptoVault.cacheSizeForTest())

        // Legacy enc:v1 rows remain transparently readable and cached
        val legacyV1 = AppCryptoVault.encryptLegacyV1ForTest("Legacy Contact")
        assertTrue(legacyV1.startsWith("enc:v1:"))
        assertTrue(AppCryptoVault.isEncrypted(legacyV1))
        assertEquals("Legacy Contact", AppCryptoVault.decrypt(legacyV1))
        assertEquals(2, AppCryptoVault.cacheSizeForTest())
    }

    @Test
    fun sipBillingClient_balanceOnlyModeSkipsCdrParsingCompletely() {
        val samplePayload = """
            {
              "balance": "14.75",
              "cdr": [
                {
                  "id": 9911,
                  "call_uuid": "uuid-test-1",
                  "caller_number": "09649644260",
                  "callee_number": "01712345678",
                  "status": "completed",
                  "sip_status_code": 200,
                  "hangup_cause": "switch_bye",
                  "start_time": "2026-11-29T03:03:33.828000",
                  "duration": 25,
                  "billable_duration": 25
                }
              ]
            }
        """.trimIndent()

        val balanceOnly = SipBillingClient.parseClientsMePayload(samplePayload, includeCdr = false)
        assertEquals(14.75, balanceOnly?.first ?: -1.0, 0.001)
        assertTrue("Subsequent balance syncs must skip server CDR entries", balanceOnly?.second?.isEmpty() == true)

        val numericPayload = """{"client":{"balance":9.5},"cdr":[{"id":1,"call_uuid":"u1"}]}"""
        val numericResult = SipBillingClient.parseClientsMePayload(numericPayload, includeCdr = false)
        assertEquals(9.5, numericResult?.first ?: -1.0, 0.001)
        assertTrue(numericResult?.second?.isEmpty() == true)
    }

    @Test
    fun sipBillingClient_enforcesDailyCooldownForManualCdrImport() {
        val t0 = 1_750_000_000_000L
        // Unsupported provider is always unavailable
        assertFalse(SipBillingClient.canImportCdrToday(isSupported = false, lastImportAtMillis = 0L, nowMillis = t0))
        // Fresh supported account is available immediately
        assertTrue(SipBillingClient.canImportCdrToday(isSupported = true, lastImportAtMillis = 0L, nowMillis = t0))
        // Within 24 hours after an import -> unavailable
        assertFalse(
            SipBillingClient.canImportCdrToday(
                isSupported = true,
                lastImportAtMillis = t0,
                nowMillis = t0 + 12L * 60L * 60L * 1000L
            )
        )
        assertFalse(
            SipBillingClient.canImportCdrToday(
                isSupported = true,
                lastImportAtMillis = t0,
                nowMillis = t0 + SipBillingClient.MANUAL_CDR_IMPORT_COOLDOWN_MS - 1_000L
            )
        )
        // At or past 24 hours -> available again
        assertTrue(
            SipBillingClient.canImportCdrToday(
                isSupported = true,
                lastImportAtMillis = t0,
                nowMillis = t0 + SipBillingClient.MANUAL_CDR_IMPORT_COOLDOWN_MS
            )
        )
    }

    @Test
    fun dialerRepository_mergeCdrDraftsPreservesExistingDeviceLogsAndDeduplicates() {
        val baseTime = 1_750_000_000_000L
        val existingDeviceCall = com.clros.data.local.CallLogEntity(
            id = 10L,
            number = "01712345678",
            displayName = "Rahim",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 42,
            statusLabel = "Outgoing 0:42",
            timestampMillis = baseTime,
            accountSlot = 1,
            isCdrImported = false,
            cdrUuid = null
        )
        val alreadyImportedCdr = com.clros.data.local.CallLogEntity(
            id = 11L,
            number = "01812345678",
            displayName = null,
            direction = CallDirection.INCOMING.name,
            durationSeconds = 15,
            statusLabel = "Incoming 0:15",
            timestampMillis = baseTime - 3_600_000L,
            accountSlot = 1,
            isCdrImported = true,
            cdrUuid = "cdr-uuid-existing"
        )

        val drafts = listOf(
            // Same call already logged on device (within timestamp/duration window) -> skip duplicate
            com.clros.sip.CdrCallLogDraft(
                cdrUuid = "cdr-uuid-device-match",
                number = "+8801712345678",
                direction = CallDirection.OUTGOING,
                durationSeconds = 43,
                statusLabel = "Outgoing 0:43",
                timestampMillis = baseTime + 5_000L,
                accountSlot = 1
            ),
            // Same UUID already imported earlier -> skip duplicate
            com.clros.sip.CdrCallLogDraft(
                cdrUuid = "cdr-uuid-existing",
                number = "01812345678",
                direction = CallDirection.INCOMING,
                durationSeconds = 15,
                statusLabel = "Incoming 0:15",
                timestampMillis = baseTime - 3_600_000L,
                accountSlot = 1
            ),
            // Brand-new older server call not on device -> keep for merge
            com.clros.sip.CdrCallLogDraft(
                cdrUuid = "cdr-uuid-new-older",
                number = "01912345678",
                direction = CallDirection.MISSED,
                durationSeconds = 0,
                statusLabel = "Missed call",
                timestampMillis = baseTime - 7_200_000L,
                accountSlot = 1
            )
        )

        val toInsert = com.clros.data.DialerRepository.filterNewCdrDraftsForMerge(
            drafts = drafts,
            existingLogs = listOf(existingDeviceCall, alreadyImportedCdr)
        )
        assertEquals(1, toInsert.size)
        assertEquals("cdr-uuid-new-older", toInsert.first().cdrUuid)
        assertEquals("01912345678", toInsert.first().number)
    }

    @Test
    fun bangladeshNumberUtils_suggestsDisplayNamesForComplete11DigitSipUsernames() {
        // Complete 11-digit AmarIP / BanglaCall number -> both AmarIP and BanglaCall chips
        assertEquals(
            listOf("AmarIP", "BanglaCall"),
            BangladeshNumberUtils.suggestSipOperatorDisplayNames("09649123456")
        )
        // Country-code prefixed equivalent also resolves cleanly
        assertEquals(
            listOf("AmarIP", "BanglaCall"),
            BangladeshNumberUtils.suggestSipOperatorDisplayNames("+8809649123456")
        )
        // Complete 11-digit Weblink number -> Weblink chip
        assertEquals(
            listOf("Weblink"),
            BangladeshNumberUtils.suggestSipOperatorDisplayNames("09647123456")
        )
        // Non-restricted Bangladesh 096XX SIP operators resolve to readable display names
        assertEquals(listOf("FusionNet"), BangladeshNumberUtils.suggestSipOperatorDisplayNames("09604123456"))
        assertEquals(listOf("MetroNet"), BangladeshNumberUtils.suggestSipOperatorDisplayNames("09612123456"))

        // Restricted app-only SIP providers NEVER show provider name suggestions
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09678123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09638123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09658123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09666123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09695123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09696123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09611123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09606123456").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("09610123456").isEmpty())

        // Incomplete (< 11 digits) or over-length (> 11 digits) usernames produce no premature chips
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("0964912345").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("096491234567").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipOperatorDisplayNames("01712345678").isEmpty())

        // buildDisplayNameSuggestions surfaces 11-digit operator chips even on the 1st SIP account
        val firstAccountSuggestions = buildDisplayNameSuggestions(
            existingAccounts = emptyList(),
            historyNames = emptyList(),
            query = "",
            username = "09649644260"
        )
        assertEquals(listOf("AmarIP", "BanglaCall"), firstAccountSuggestions)
    }

    @Test
    fun sipBillingClient_gatesAutomaticBalanceFetchOnPerAccountConsent() {
        // Default UNASKED and explicit DECLINED never trigger automatic balance requests
        assertFalse(
            com.clros.sip.SipBillingClient.shouldAutoFetchBalance(
                consent = com.clros.sip.SipBalanceConsent.UNASKED,
                isSupported = true
            )
        )
        assertFalse(
            com.clros.sip.SipBillingClient.shouldAutoFetchBalance(
                consent = com.clros.sip.SipBalanceConsent.DECLINED,
                isSupported = true
            )
        )
        // Unsupported providers never trigger automatic billing API calls even when ENABLED
        assertFalse(
            com.clros.sip.SipBillingClient.shouldAutoFetchBalance(
                consent = com.clros.sip.SipBalanceConsent.ENABLED,
                isSupported = false
            )
        )
        // Only supported + ENABLED allows automatic/direct balance fetch
        assertTrue(
            com.clros.sip.SipBillingClient.shouldAutoFetchBalance(
                consent = com.clros.sip.SipBalanceConsent.ENABLED,
                isSupported = true
            )
        )
        // Stored string parsing falls back cleanly to UNASKED
        assertEquals(
            com.clros.sip.SipBalanceConsent.UNASKED,
            com.clros.sip.SipBalanceConsent.fromStoredOrDefault(null)
        )
        assertEquals(
            com.clros.sip.SipBalanceConsent.ENABLED,
            com.clros.sip.SipBalanceConsent.fromStoredOrDefault("ENABLED")
        )
        assertEquals(
            com.clros.sip.SipBalanceConsent.DECLINED,
            com.clros.sip.SipBalanceConsent.fromStoredOrDefault("DECLINED")
        )
    }

    @Test
    fun sipBillingClient_dailyCdrDiffCheckRespects24HourCapAndResolvesMismatchVsUpToDate() {
        val now = 2_000_000_000_000L
        val oneHourAgo = now - (60L * 60L * 1000L)
        val over24HoursAgo = now - com.clros.sip.SipBillingClient.DAILY_CDR_CHECK_COOLDOWN_MS - 1_000L

        // Daily check gating: max once per 24h and never for unsupported or post-import cooldown
        assertFalse(
            com.clros.sip.SipBillingClient.canCheckCdrToday(
                isSupported = false,
                lastCheckAtMillis = 0L,
                lastImportAtMillis = 0L,
                nowMillis = now
            )
        )
        assertTrue(
            com.clros.sip.SipBillingClient.canCheckCdrToday(
                isSupported = true,
                lastCheckAtMillis = 0L,
                lastImportAtMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            com.clros.sip.SipBillingClient.canCheckCdrToday(
                isSupported = true,
                lastCheckAtMillis = oneHourAgo,
                lastImportAtMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            com.clros.sip.SipBillingClient.canCheckCdrToday(
                isSupported = true,
                lastCheckAtMillis = 0L,
                lastImportAtMillis = oneHourAgo,
                nowMillis = now
            )
        )
        assertTrue(
            com.clros.sip.SipBillingClient.canCheckCdrToday(
                isSupported = true,
                lastCheckAtMillis = over24HoursAgo,
                lastImportAtMillis = over24HoursAgo,
                nowMillis = now
            )
        )

        // Status resolution: Import available ONLY when mismatch > 0, All up-to-date when matched
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.UNSUPPORTED,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = false,
                isChecking = false,
                lastImportAtMillis = 0L,
                lastCheckAtMillis = 0L,
                unmatchedCdrCount = 5,
                authRequired = false,
                checkFailed = false,
                nowMillis = now
            )
        )
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.COOLDOWN_UNAVAILABLE,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = true,
                isChecking = false,
                lastImportAtMillis = oneHourAgo,
                lastCheckAtMillis = oneHourAgo,
                unmatchedCdrCount = 2,
                authRequired = false,
                checkFailed = false,
                nowMillis = now
            )
        )
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.IMPORT_AVAILABLE,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = true,
                isChecking = false,
                lastImportAtMillis = 0L,
                lastCheckAtMillis = oneHourAgo,
                unmatchedCdrCount = 3,
                authRequired = false,
                checkFailed = false,
                nowMillis = now
            )
        )
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.ALL_UP_TO_DATE,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = true,
                isChecking = false,
                lastImportAtMillis = 0L,
                lastCheckAtMillis = oneHourAgo,
                unmatchedCdrCount = 0,
                authRequired = false,
                checkFailed = false,
                nowMillis = now
            )
        )
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.AUTH_REQUIRED,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = true,
                isChecking = false,
                lastImportAtMillis = 0L,
                lastCheckAtMillis = 0L,
                unmatchedCdrCount = 0,
                authRequired = true,
                checkFailed = false,
                nowMillis = now
            )
        )
        assertEquals(
            com.clros.sip.SipCdrImporterStatus.CHECK_FAILED,
            com.clros.sip.SipBillingClient.resolveCdrImporterStatus(
                isSupported = true,
                isChecking = false,
                lastImportAtMillis = 0L,
                lastCheckAtMillis = 0L,
                unmatchedCdrCount = 0,
                authRequired = false,
                checkFailed = true,
                nowMillis = now
            )
        )
    }

    @Test
    fun bangladeshNumberUtils_flagsAllRestrictedAppOnlySipPrefixesAndAllowsThirdPartyProviders() {
        val restrictedSamples = listOf(
            "09695", "09696", "09696123456", "+8809696123456", "8809697123456", "008809698123456",
            "09638", "09638123456", "09658123456",
            "09611", "09611123456",
            "09606", "09606123456",
            "09610", "09610123456",
            "09666", "09666123456",
            "09678", "09678123456"
        )
        restrictedSamples.forEach { sample ->
            assertTrue("Expected $sample to be flagged as restricted", BangladeshNumberUtils.isRestrictedAppOnlySipUsername(sample))
        }

        val allowedSamples = listOf(
            "", "0969", "09649", "09649123456", "+8809649123456",
            "09647123456", "09604123456", "01712345678", "1001"
        )
        allowedSamples.forEach { sample ->
            assertFalse("Expected $sample to NOT be flagged as restricted", BangladeshNumberUtils.isRestrictedAppOnlySipUsername(sample))
        }
    }

    @Test
    fun dialpadTextEditor_insertsAndDeletesAtMidNumberCursorAndSelectionRange() {
        // Insert in middle of number
        val inserted = DialpadTextEditor.insertDigit("017456", selectionStart = 3, selectionEnd = 3, digit = '1')
        assertEquals("0171456", inserted.text)
        assertEquals(4, inserted.cursor)

        // Replace highlighted selection
        val replaced = DialpadTextEditor.insertDigit("01712345", selectionStart = 1, selectionEnd = 3, digit = '8')
        assertEquals("0812345", replaced.text)
        assertEquals(2, replaced.cursor)

        // Backspace in middle of number
        val deletedMid = DialpadTextEditor.deleteBackward("0171456", selectionStart = 4, selectionEnd = 4)
        assertEquals("017456", deletedMid.text)
        assertEquals(3, deletedMid.cursor)

        // Backspace on highlighted range
        val deletedRange = DialpadTextEditor.deleteBackward("0171456", selectionStart = 2, selectionEnd = 5)
        assertEquals("0156", deletedRange.text)
        assertEquals(2, deletedRange.cursor)

        // Backspace at cursor index 0 is a safe no-op
        val deletedAtZero = DialpadTextEditor.deleteBackward("017", selectionStart = 0, selectionEnd = 0)
        assertEquals("017", deletedAtZero.text)
        assertEquals(0, deletedAtZero.cursor)

        // Enforces 24-character limit
        val full = "012345678901234567890123"
        val capped = DialpadTextEditor.insertDigit(full, 12, 12, '9')
        assertEquals(full, capped.text)
    }

    @Test
    fun sipForegroundService_separatesDisplayNameAndProviderNameWithoutTransportOrServer() {
        val officeAmarIp = SipAccountRuntimeState(
            id = "a1",
            slotIndex = 1,
            displayName = "Office",
            username = "09649644260",
            serverDomain = "103.170.231.10",
            serverPort = 5060,
            transport = SipTransportProtocol.UDP,
            state = SipConnectionState.REGISTERED
        )
        assertEquals("Office", SipForegroundService.resolveAccountDisplayLabel(officeAmarIp))
        assertEquals("Bangla Call", SipForegroundService.resolveNotificationProviderName(officeAmarIp))

        val weblink = officeAmarIp.copy(displayName = "Sales", username = "09647112233")
        assertEquals("Sales", SipForegroundService.resolveAccountDisplayLabel(weblink))
        assertEquals("Weblink", SipForegroundService.resolveNotificationProviderName(weblink))

        val ksNet = officeAmarIp.copy(displayName = "Home", username = "09652112233")
        assertEquals("KS Network", SipForegroundService.resolveNotificationProviderName(ksNet))

        val ranksItt = officeAmarIp.copy(displayName = "Work", username = "09617112233")
        assertEquals("Ranks ITT", SipForegroundService.resolveNotificationProviderName(ranksItt))

        // Restricted app-only prefix & non-Bangladesh usernames omit provider name while preserving display name
        val restricted = officeAmarIp.copy(displayName = "456", username = "09696123456")
        assertEquals("456", SipForegroundService.resolveAccountDisplayLabel(restricted))
        assertNull(SipForegroundService.resolveNotificationProviderName(restricted))

        val intl = officeAmarIp.copy(displayName = "MyLine", username = "1001")
        assertEquals("MyLine", SipForegroundService.resolveAccountDisplayLabel(intl))
        assertNull(SipForegroundService.resolveNotificationProviderName(intl))

        // Username masking preserves 5-digit provider prefix and trailing 2 digits for status notifications
        assertEquals("09649****69", BangladeshNumberUtils.formatMaskedSipNotificationUsername("09649644269"))
        assertEquals("09649****69", BangladeshNumberUtils.formatMaskedSipNotificationUsername("+8809649644269"))
        assertEquals("09649****60", SipForegroundService.maskNotificationUsername("09649644260"))
        assertEquals("1**1", SipForegroundService.maskNotificationUsername("1001"))

        // Single-account body: masked username + Off / Provider name / Balance
        assertEquals(
            "09649****60 • Bangla Call",
            SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                displayMode = SipNotificationDisplayMode.PROVIDER_NAME
            )
        )
        assertEquals(
            "09649****60 • ৳24.70",
            SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                displayMode = SipNotificationDisplayMode.BALANCE
            )
        )
        assertEquals(
            "09649****60",
            SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                displayMode = SipNotificationDisplayMode.OFF
            )
        )
        assertEquals(
            "09696****56",
            SipForegroundService.formatSingleAccountNotificationBody(
                username = "09696123456",
                providerName = null,
                balanceText = null,
                displayMode = SipNotificationDisplayMode.PROVIDER_NAME
            )
        )

        // Multi-account expanded row: keeps Display Name, masks username, switches detail by displayMode
        assertEquals(
            "Office (09649****60 • Bangla Call) • Online",
            SipForegroundService.formatMultiAccountExpandedRow(
                displayName = "Office",
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                statusLabel = "Online",
                displayMode = SipNotificationDisplayMode.PROVIDER_NAME
            )
        )
        assertEquals(
            "Office (09649****60 • ৳24.70) • Online",
            SipForegroundService.formatMultiAccountExpandedRow(
                displayName = "Office",
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                statusLabel = "Online",
                displayMode = SipNotificationDisplayMode.BALANCE
            )
        )
        assertEquals(
            "Office (09649****60) • Online",
            SipForegroundService.formatMultiAccountExpandedRow(
                displayName = "Office",
                username = "09649644260",
                providerName = "Bangla Call",
                balanceText = "৳24.70",
                statusLabel = "Online",
                displayMode = SipNotificationDisplayMode.OFF
            )
        )
    }

    @Test
    fun sipServerSuggestions_suggestsAmarIpWeblinkAndKsNetwork() {
        assertEquals(
            listOf("103.170.231.10", "sip.amarip.net"),
            BangladeshNumberUtils.suggestSipServerAddresses("09649644260")
        )
        assertEquals(
            listOf("103.170.231.10", "sip.amarip.net"),
            BangladeshNumberUtils.suggestSipServerAddresses("+8809649")
        )
        assertEquals(
            listOf("103.129.202.202"),
            BangladeshNumberUtils.suggestSipServerAddresses("09647112233")
        )
        assertEquals(
            listOf("103.129.202.202"),
            BangladeshNumberUtils.suggestSipServerAddresses("8809647112233")
        )
        assertEquals(
            listOf("110.76.128.122"),
            BangladeshNumberUtils.suggestSipServerAddresses("09652112233")
        )
        assertEquals(
            listOf("110.76.128.122"),
            BangladeshNumberUtils.suggestSipServerAddresses("09652")
        )
        assertEquals(
            listOf("110.76.128.122"),
            BangladeshNumberUtils.suggestSipServerAddresses("+8809652112233")
        )
        assertEquals(
            listOf("110.76.128.122"),
            BangladeshNumberUtils.suggestSipServerAddresses("8809652112233")
        )
        assertEquals(
            listOf("110.76.128.122"),
            BangladeshNumberUtils.suggestSipServerAddresses("008809652112233")
        )
        assertTrue(BangladeshNumberUtils.suggestSipServerAddresses("09617112233").isEmpty())
        assertTrue(BangladeshNumberUtils.suggestSipServerAddresses("09696112233").isEmpty())

        // buildServerSuggestions surfaces provider servers even with empty history and deduplicates
        val firstAccountWeblink = com.clros.sip.buildServerSuggestions(
            existingAccounts = emptyList(),
            historyServers = emptyList(),
            query = "sip.example.com",
            username = "09647112233"
        )
        assertEquals(listOf("103.129.202.202"), firstAccountWeblink.map { it.serverDomain })

        val firstAccountKsNetwork = com.clros.sip.buildServerSuggestions(
            existingAccounts = emptyList(),
            historyServers = emptyList(),
            query = "",
            username = "09652112233"
        )
        assertEquals(1, firstAccountKsNetwork.size)
        assertEquals("110.76.128.122", firstAccountKsNetwork.first().serverDomain)
        assertEquals(5060, firstAccountKsNetwork.first().serverPort)
        assertEquals(com.clros.sip.SipTransportProtocol.UDP, firstAccountKsNetwork.first().transport)

        val amarIpWithHistory = com.clros.sip.buildServerSuggestions(
            existingAccounts = emptyList(),
            historyServers = listOf(
                com.clros.sip.SipServerSuggestion(serverDomain = "103.170.231.10"),
                com.clros.sip.SipServerSuggestion(serverDomain = "pbx.custom.net")
            ),
            query = "",
            username = "09649644260"
        )
        assertEquals(
            listOf("103.170.231.10", "sip.amarip.net", "pbx.custom.net"),
            amarIpWithHistory.map { it.serverDomain }
        )
    }

    @Test
    fun t9SearchEngine_indexedSearchMatchesUnindexedAndHandlesLargeListFast() {
        val contacts = (1..1000).map { idx ->
            ContactItem(
                id = "c_$idx",
                name = if (idx == 500) "Sarah Rahman" else "Person $idx",
                phoneNumber = "0171${idx.toString().padStart(7, '0')}"
            )
        }
        val index = com.clros.data.T9SearchEngine.buildIndex(contacts)
        val byName = com.clros.data.T9SearchEngine.searchIndexed("72724", index)
        assertTrue(byName.any { it.contact.name == "Sarah Rahman" })

        val byDigits = com.clros.data.T9SearchEngine.searchIndexed("01710000500", index)
        assertEquals(1, byDigits.size)
        assertEquals("Sarah Rahman", byDigits.first().contact.name)
    }

    @Test
    fun clipboardPhoneParser_extractsValidNumbersAndRejectsNonPhoneStrings() {
        assertEquals("01712345678", com.clros.data.ClipboardPhoneParser.extractPhoneNumber("01712345678"))
        assertEquals("+8801712345678", com.clros.data.ClipboardPhoneParser.extractPhoneNumber("+880 1712-345-678"))
        assertEquals("+8809647112233", com.clros.data.ClipboardPhoneParser.extractPhoneNumber("tel:+8809647112233"))
        assertEquals("09649644260", com.clros.data.ClipboardPhoneParser.extractPhoneNumber("  (09649) 644-260  "))

        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber(null))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber(""))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("1234"))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("https://example.com/01712345678"))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("user01712345678@gmail.com"))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("Your OTP code is 123456"))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("2026-11-30"))
        assertNull(com.clros.data.ClipboardPhoneParser.extractPhoneNumber("123456789012345678901"))
    }

    @Test
    fun sipBillingClient_parsesZonelessServerTimestampsInUtc() {
        val zoneless = SipBillingClient.parseIsoTimestampMillis("2026-11-29T03:03:33.828000")
        val explicitUtc = SipBillingClient.parseIsoTimestampMillis("2026-11-29T03:03:33.828Z")
        assertEquals("Zone-less server timestamps must be interpreted as UTC (+0)", explicitUtc, zoneless)

        val spaceSeparated = SipBillingClient.parseIsoTimestampMillis("2026-11-29 03:03:33")
        val explicitNoMs = SipBillingClient.parseIsoTimestampMillis("2026-11-29T03:03:33Z")
        assertEquals(explicitNoMs, spaceSeparated)
    }

    @Test
    fun sipBillingClient_detectsOfflineFailedHangupCausesAndEnforcesSafetyCooldown() {
        val baseEntry = SipCdrEntry(
            id = 1L,
            callUuid = "uuid-1",
            callerNumber = "01712345678",
            calleeNumber = "09649644260",
            status = "failed",
            sipStatusCode = 488,
            hangupCause = "switch_Not Acceptable Here",
            startTimeRaw = "2026-11-29T03:03:33.000000",
            timestampMillis = 1_764_385_413_000L,
            durationSeconds = 0,
            billableDuration = 0,
            callCost = 0.0,
            ratePerMinute = 0.0
        )

        assertTrue(SipBillingClient.isServerMissedCallCdr(baseEntry, "09649644260"))
        assertTrue(
            SipBillingClient.isServerMissedCallCdr(
                baseEntry.copy(hangupCause = "local_offline_announce_cancelled", sipStatusCode = 480),
                "09649644260"
            )
        )
        assertTrue(
            SipBillingClient.isServerMissedCallCdr(
                baseEntry.copy(hangupCause = "local_target_unknown", sipStatusCode = 404),
                "09649644260"
            )
        )
        // Outgoing failed call placed BY this account is NOT an incoming missed call
        assertFalse(
            SipBillingClient.isServerMissedCallCdr(
                baseEntry.copy(callerNumber = "09649644260", calleeNumber = "01712345678"),
                "09649644260"
            )
        )
        // Answered incoming call is NOT a missed call
        assertFalse(
            SipBillingClient.isServerMissedCallCdr(
                baseEntry.copy(status = "completed", sipStatusCode = 200, hangupCause = "switch_bye", durationSeconds = 12),
                "09649644260"
            )
        )

        // Safety timing: >= 30s offline (including reconnects within 10 min) AND at most once per 10-minute window
        val now = 2_000_000_000_000L
        assertFalse(
            "Tiny network flicker (< 30 seconds offline) must not trigger server check",
            SipBillingClient.shouldCheckOfflineMissedCalls(
                wentOfflineAtMillis = now - (29L * 1000L),
                lastCheckAtMillis = 0L,
                nowMillis = now
            )
        )
        assertTrue(
            "Reconnecting within 10-minute window after >= 30s offline must trigger once",
            SipBillingClient.shouldCheckOfflineMissedCalls(
                wentOfflineAtMillis = now - (3L * 60L * 1000L),
                lastCheckAtMillis = 0L,
                nowMillis = now
            )
        )
        assertTrue(
            "Reconnecting right at 30s anti-flicker threshold with no recent check must trigger",
            SipBillingClient.shouldCheckOfflineMissedCalls(
                wentOfflineAtMillis = now - SipBillingClient.OFFLINE_MIN_DURATION_MS,
                lastCheckAtMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            "Second reconnect within 10-minute cooldown must block repeat requests on flapping network",
            SipBillingClient.shouldCheckOfflineMissedCalls(
                wentOfflineAtMillis = now - (2L * 60L * 1000L),
                lastCheckAtMillis = now - (9L * 60L * 1000L),
                nowMillis = now
            )
        )
        assertTrue(
            "After 10-minute cooldown and >= 30s offline must allow next check",
            SipBillingClient.shouldCheckOfflineMissedCalls(
                wentOfflineAtMillis = now - (2L * 60L * 1000L),
                lastCheckAtMillis = now - SipBillingClient.OFFLINE_MISSED_CHECK_COOLDOWN_MS,
                nowMillis = now
            )
        )
    }

    @Test
    fun offlineMissedCallSafety_enforcesDailyCapBackoffAndAuthRateLimitCircuitBreaker() {
        val t0 = 2_000_000_000_000L
        val oneMin = 60L * 1000L
        val tenMin = SipBillingClient.OFFLINE_MISSED_CHECK_COOLDOWN_MS

        // 1. Offline < 30s rejected with OFFLINE_TOO_BRIEF
        assertEquals(
            OfflineMissedCheckDecision.OFFLINE_TOO_BRIEF,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 - 15_000L,
                safetyState = OfflineMissedCheckSafetyState(),
                nowMillis = t0
            )
        )

        // 2. Daily cap: 12 attempts allowed across 10-min intervals, 13th blocked within 24h window
        var state = OfflineMissedCheckSafetyState()
        var current = t0
        repeat(SipBillingClient.OFFLINE_MISSED_MAX_DAILY_CHECKS) { idx ->
            assertEquals(
                "Attempt ${idx + 1} should be allowed",
                OfflineMissedCheckDecision.ALLOWED,
                SipBillingClient.evaluateOfflineMissedCallSafety(
                    wentOfflineAtMillis = current - (2L * oneMin),
                    safetyState = state,
                    nowMillis = current
                )
            )
            state = SipBillingClient.recordOfflineMissedCheckAttempt(state, current)
            // Immediate rapid retry inside same 10-min window is blocked
            assertEquals(
                OfflineMissedCheckDecision.COOLDOWN_ACTIVE,
                SipBillingClient.evaluateOfflineMissedCallSafety(
                    wentOfflineAtMillis = current + oneMin - (45_000L),
                    safetyState = state,
                    nowMillis = current + oneMin
                )
            )
            current += tenMin + oneMin
        }
        assertEquals(
            "13th check inside same 24h window must hit daily cap",
            OfflineMissedCheckDecision.DAILY_CAP_REACHED,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = current - (2L * oneMin),
                safetyState = state,
                nowMillis = current
            )
        )
        // After 24h window elapses, daily cap resets automatically
        val after24h = t0 + SipBillingClient.OFFLINE_MISSED_DAILY_WINDOW_MS + oneMin
        assertEquals(
            OfflineMissedCheckDecision.ALLOWED,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = after24h - (2L * oneMin),
                safetyState = state,
                nowMillis = after24h
            )
        )
        val resetState = SipBillingClient.recordOfflineMissedCheckAttempt(state, after24h)
        assertEquals(1, resetState.dailyCheckCount)

        // 3. Transient failure exponential backoff: 20m -> 40m -> 80m -> 160m -> 4h max
        assertEquals(20L * oneMin, SipBillingClient.computeOfflineMissedCheckBackoffMs(1))
        assertEquals(40L * oneMin, SipBillingClient.computeOfflineMissedCheckBackoffMs(2))
        assertEquals(80L * oneMin, SipBillingClient.computeOfflineMissedCheckBackoffMs(3))
        assertEquals(160L * oneMin, SipBillingClient.computeOfflineMissedCheckBackoffMs(4))
        assertEquals(SipBillingClient.OFFLINE_MISSED_MAX_BACKOFF_MS, SipBillingClient.computeOfflineMissedCheckBackoffMs(5))
        assertEquals(SipBillingClient.OFFLINE_MISSED_MAX_BACKOFF_MS, SipBillingClient.computeOfflineMissedCheckBackoffMs(9))

        val failedOnce = SipBillingClient.recordOfflineMissedCheckFailure(
            state = SipBillingClient.recordOfflineMissedCheckAttempt(OfflineMissedCheckSafetyState(), t0),
            isAuthError = false,
            isRateLimited = false,
            nowMillis = t0
        )
        // Even after 10-min normal cooldown expires, 20-min backoff still blocks
        assertEquals(
            OfflineMissedCheckDecision.BACKOFF_ACTIVE,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + (15L * oneMin) - (2L * oneMin),
                safetyState = failedOnce,
                nowMillis = t0 + (15L * oneMin)
            )
        )
        // After 20-min backoff elapses, allowed again
        assertEquals(
            OfflineMissedCheckDecision.ALLOWED,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + (21L * oneMin) - (2L * oneMin),
                safetyState = failedOnce,
                nowMillis = t0 + (21L * oneMin)
            )
        )
        // Success resets consecutive failures and backoff
        val recoveredAfterSuccess = SipBillingClient.recordOfflineMissedCheckSuccess(failedOnce)
        assertEquals(0, recoveredAfterSuccess.consecutiveFailures)
        assertEquals(0L, recoveredAfterSuccess.backoffUntilMillis)

        // 4. Auth rejection & HTTP 429 rate-limit immediately pause until recovery
        val authPaused = SipBillingClient.recordOfflineMissedCheckFailure(
            state = SipBillingClient.recordOfflineMissedCheckAttempt(OfflineMissedCheckSafetyState(), t0),
            isAuthError = true,
            isRateLimited = false,
            nowMillis = t0
        )
        assertTrue(authPaused.pausedUntilRecovery)
        assertEquals("auth_error", authPaused.pauseReason)
        assertEquals(
            OfflineMissedCheckDecision.PAUSED_FOR_ACCOUNT_SAFETY,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + (60L * oneMin) - (5L * oneMin),
                safetyState = authPaused,
                nowMillis = t0 + (60L * oneMin)
            )
        )

        val rateLimitedPaused = SipBillingClient.recordOfflineMissedCheckFailure(
            state = SipBillingClient.recordOfflineMissedCheckAttempt(OfflineMissedCheckSafetyState(), t0),
            isAuthError = false,
            isRateLimited = true,
            nowMillis = t0
        )
        assertTrue(rateLimitedPaused.pausedUntilRecovery)
        assertEquals("rate_limited", rateLimitedPaused.pauseReason)
        assertEquals(
            OfflineMissedCheckDecision.PAUSED_FOR_ACCOUNT_SAFETY,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + (60L * oneMin) - (5L * oneMin),
                safetyState = rateLimitedPaused,
                nowMillis = t0 + (60L * oneMin)
            )
        )

        // Recovery clears pause/backoff but preserves cooldown timestamp to prevent instant burst
        val unlocked = SipBillingClient.clearOfflineMissedCheckSafetyLock(authPaused)
        assertFalse(unlocked.pausedUntilRecovery)
        assertEquals(0, unlocked.consecutiveFailures)
        assertEquals(t0, unlocked.lastCheckAtMillis)
        assertEquals(
            OfflineMissedCheckDecision.COOLDOWN_ACTIVE,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + (3L * oneMin) - oneMin,
                safetyState = unlocked,
                nowMillis = t0 + (3L * oneMin)
            )
        )
        assertEquals(
            OfflineMissedCheckDecision.ALLOWED,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = t0 + tenMin + oneMin - oneMin,
                safetyState = unlocked,
                nowMillis = t0 + tenMin + oneMin
            )
        )

        // 5. Rate-limit HTTP/body detection
        assertTrue(SipBillingClient.isRateLimitResponse(429, null))
        assertTrue(SipBillingClient.isRateLimitResponse(423, null))
        assertTrue(SipBillingClient.isRateLimitResponse(403, "Too many login attempts, try again later"))
        assertTrue(SipBillingClient.isRateLimitResponse(400, "Account temporarily locked"))
        assertFalse(SipBillingClient.isRateLimitResponse(401, "Invalid password"))
        assertFalse(SipBillingClient.isRateLimitResponse(500, "Internal server error"))
    }

    @Test
    fun sipBillingClient_weblinkLoginCandidatesAndFlexibleBalanceParsingWork() {
        val candidates = SipBillingClient.buildLoginUsernameCandidates("09647123456")
        assertTrue(candidates.contains("09647123456"))
        assertTrue(candidates.contains("8809647123456"))
        assertTrue(candidates.contains("9647123456"))

        val formattedBalanceJson = """{"data":{"account":{"available_balance":"BDT 1,245.50"}}}"""
        val parsed = SipBillingClient.parseClientsMePayload(formattedBalanceJson, includeCdr = false)
        assertEquals(1245.50, parsed?.first ?: -1.0, 0.001)
    }

    @Test
    fun callUsageStatsCalculator_bucketsLast7DaysAndFiltersAllSipSimAccurately() {
        val tz = java.util.TimeZone.getTimeZone("Asia/Dhaka")
        val nowCal = java.util.Calendar.getInstance(tz, java.util.Locale.US).apply {
            set(2026, java.util.Calendar.NOVEMBER, 30, 15, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val oneDayMs = 24L * 60L * 60L * 1000L

        val logs = listOf(
            // Today: SIP outgoing 120s
            com.clros.data.local.CallLogEntity(
                id = 10L,
                number = "09649200610",
                direction = com.clros.data.local.CallDirection.OUTGOING.name,
                durationSeconds = 120,
                timestampMillis = nowMillis - 30_000L
            ),
            // Today: SIM incoming 180s (negative ID = SIM)
            com.clros.data.local.CallLogEntity(
                id = -101L,
                number = "01712345678",
                direction = com.clros.data.local.CallDirection.INCOMING.name,
                durationSeconds = 180,
                timestampMillis = nowMillis - 60_000L
            ),
            // Today: SIP missed 0s
            com.clros.data.local.CallLogEntity(
                id = 11L,
                number = "09647123456",
                direction = com.clros.data.local.CallDirection.MISSED.name,
                durationSeconds = 0,
                timestampMillis = nowMillis - 90_000L
            ),
            // 2 days ago: SIP incoming 420s (peak day)
            com.clros.data.local.CallLogEntity(
                id = 12L,
                number = "09649200610",
                direction = com.clros.data.local.CallDirection.INCOMING.name,
                durationSeconds = 420,
                timestampMillis = nowMillis - (2L * oneDayMs)
            ),
            // 8 days ago: outside 7-day window -> must be excluded
            com.clros.data.local.CallLogEntity(
                id = 13L,
                number = "01811111111",
                direction = com.clros.data.local.CallDirection.OUTGOING.name,
                durationSeconds = 999,
                timestampMillis = nowMillis - (8L * oneDayMs)
            )
        )

        val allSummary = com.clros.data.CallUsageStatsCalculator.computeLast7Days(
            logs = logs,
            filter = com.clros.data.CallUsageFilter.ALL,
            nowMillis = nowMillis,
            timeZone = tz,
            locale = java.util.Locale.US
        )
        assertEquals(7, allSummary.days.size)
        assertTrue(allSummary.days.last().isToday)
        assertEquals(720, allSummary.totalDurationSeconds)
        assertEquals(4, allSummary.totalCalls)
        assertEquals(420, allSummary.peakDay?.totalDurationSeconds)
        assertEquals(300, allSummary.todayBucket?.totalDurationSeconds)
        assertEquals(120, allSummary.todayBucket?.sipDurationSeconds)
        assertEquals(180, allSummary.todayBucket?.simDurationSeconds)
        assertEquals(1, allSummary.todayBucket?.missedCalls)
        assertEquals(600, allSummary.chartCeilingSeconds)

        val sipSummary = com.clros.data.CallUsageStatsCalculator.computeLast7Days(
            logs = logs,
            filter = com.clros.data.CallUsageFilter.SIP,
            nowMillis = nowMillis,
            timeZone = tz,
            locale = java.util.Locale.US
        )
        assertEquals(540, sipSummary.totalDurationSeconds)
        assertEquals(3, sipSummary.totalCalls)

        val simSummary = com.clros.data.CallUsageStatsCalculator.computeLast7Days(
            logs = logs,
            filter = com.clros.data.CallUsageFilter.SIM,
            nowMillis = nowMillis,
            timeZone = tz,
            locale = java.util.Locale.US
        )
        assertEquals(180, simSummary.totalDurationSeconds)
        assertEquals(1, simSummary.totalCalls)
        assertEquals("0m", com.clros.data.CallUsageStatsCalculator.formatDurationForAxis(0))
        assertEquals("1.5h", com.clros.data.CallUsageStatsCalculator.formatDurationForAxis(5400))
        assertEquals("7m", com.clros.data.CallUsageStatsCalculator.formatDurationReadable(420))
    }

    @Test
    fun sipBillingClient_salvagesTruncatedStreamBalanceAndClassifiesNetworkErrors() {
        // Simulate a large Weblink /api/clients/me payload truncated mid-stream inside the CDR array
        val truncatedPrefix = """{"id":42,"username":"09647123456","balance":"125.40","cdr":[{"id":1,"caller"""
        val salvagedBalanceOnly = SipBillingClient.parseClientsMePayload(truncatedPrefix, includeCdr = false)
        assertEquals(125.40, salvagedBalanceOnly?.first ?: -1.0, 0.001)

        val salvagedFromFull = SipBillingClient.parseClientsMePayload(truncatedPrefix, includeCdr = true)
        assertEquals(125.40, salvagedFromFull?.first ?: -1.0, 0.001)

        // Header value sanitization strips CR/LF to prevent HttpURLConnection IllegalArgumentException
        assertEquals("abc.def.ghi", SipBillingClient.sanitizeHeaderValue("  abc.def.ghi\r\n "))

        // Network exception classifier returns clear, actionable diagnostics
        assertEquals(
            "Server timed out" to false,
            SipBillingClient.classifyNetworkException(java.net.SocketTimeoutException("read timed out"))
        )
        assertEquals(
            "No internet or DNS error" to true,
            SipBillingClient.classifyNetworkException(java.net.UnknownHostException("billing.webvoice.net"))
        )
        assertEquals(
            "SSL certificate error" to false,
            SipBillingClient.classifyNetworkException(javax.net.ssl.SSLHandshakeException("handshake"))
        )
        assertEquals(
            "Connection reset by server" to false,
            SipBillingClient.classifyNetworkException(java.io.EOFException("unexpected end of stream"))
        )
    }

    @Test
    fun floatingOverlayStyle_supportsAllEightStylesAndKeepsTerminalCliDarkOnly() {
        assertEquals(8, FloatingOverlayStyle.entries.size)
        assertEquals(FloatingOverlayStyle.CLASSIC_PILL, FloatingOverlayStyle.fromNameOrDefault(null))
        assertEquals(FloatingOverlayStyle.CLASSIC_PILL, FloatingOverlayStyle.fromNameOrDefault("UNKNOWN_STYLE"))
        assertEquals(FloatingOverlayStyle.TICKET_STUB, FloatingOverlayStyle.fromNameOrDefault("ticket_stub"))
        assertEquals(FloatingOverlayStyle.TERMINAL_CLI, FloatingOverlayStyle.fromNameOrDefault("TERMINAL_CLI"))

        assertEquals(FloatingOverlayThemeMode.SYSTEM, FloatingOverlayThemeMode.fromNameOrDefault(null))
        assertEquals(FloatingOverlayThemeMode.SYSTEM, FloatingOverlayThemeMode.fromNameOrDefault("INVALID"))
        assertEquals(FloatingOverlayThemeMode.LIGHT, FloatingOverlayThemeMode.fromNameOrDefault("light"))
        assertEquals(FloatingOverlayThemeMode.DARK, FloatingOverlayThemeMode.fromNameOrDefault("DARK"))

        // All 7 non-terminal styles (including Classic Pill) respect LIGHT, DARK, and SYSTEM modes
        val themeableStyles = FloatingOverlayStyle.entries.filter { it != FloatingOverlayStyle.TERMINAL_CLI }
        assertEquals(7, themeableStyles.size)
        themeableStyles.forEach { style ->
            assertTrue(style.supportsLightDarkMode)
            assertFalse(style.resolveEffectiveDarkMode(FloatingOverlayThemeMode.LIGHT, systemIsDark = true))
            assertTrue(style.resolveEffectiveDarkMode(FloatingOverlayThemeMode.DARK, systemIsDark = false))
            assertFalse(style.resolveEffectiveDarkMode(FloatingOverlayThemeMode.SYSTEM, systemIsDark = false))
            assertTrue(style.resolveEffectiveDarkMode(FloatingOverlayThemeMode.SYSTEM, systemIsDark = true))
        }

        // Terminal CLI stays strictly Dark-only regardless of overlay theme mode or system theme
        assertFalse(FloatingOverlayStyle.TERMINAL_CLI.supportsLightDarkMode)
        assertTrue(FloatingOverlayStyle.TERMINAL_CLI.resolveEffectiveDarkMode(FloatingOverlayThemeMode.LIGHT, systemIsDark = false))
        assertTrue(FloatingOverlayStyle.TERMINAL_CLI.resolveEffectiveDarkMode(FloatingOverlayThemeMode.DARK, systemIsDark = false))
        assertTrue(FloatingOverlayStyle.TERMINAL_CLI.resolveEffectiveDarkMode(FloatingOverlayThemeMode.SYSTEM, systemIsDark = false))
        assertTrue(FloatingOverlayStyle.TERMINAL_CLI.resolveEffectiveDarkMode(FloatingOverlayThemeMode.SYSTEM, systemIsDark = true))

        // Style gallery screen is not treated as the Recent Calls root screen
        val recentsRoot = DialerUiState(activeTab = DialerTab.PHONE)
        assertTrue(DialerViewModel.isViewingRecentCallsScreen(recentsRoot))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showFloatingOverlayStyleScreen = true)))
    }

    @Test
    fun floatingOverlay_showsSavedContactNumberWithoutDuplicatingUnsavedCallers() {
        // Saved contact: both native live overlay helper and Compose preview helper return the phone number
        val savedCall = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            displayName = "Sarah Rahman",
            remoteNumber = "01846-567655",
            isSimCall = true,
            accountSlot = 1
        )
        assertEquals("01846-567655", CallOverlayController.formatMiniNumber(savedCall))
        assertEquals(
            "01846-567655",
            com.clros.ui.components.resolveSavedContactNumber("Sarah Rahman", "01846-567655")
        )
        assertEquals(
            "# 01846-567655 • [SIM1] • Robi • BD",
            CallOverlayController.formatTerminalMetaLine(savedCall)
        )

        // Unsaved caller (blank displayName): returns null so number is shown once as title
        val unsavedCall = CallUiState(
            phase = CallPhase.CONNECTED,
            displayName = "",
            remoteNumber = "01711000123",
            isSimCall = true,
            accountSlot = 2,
            isRecording = true
        )
        assertNull(CallOverlayController.formatMiniNumber(unsavedCall))
        assertNull(com.clros.ui.components.resolveSavedContactNumber("", "01711000123"))
        assertEquals(
            "# [SIM2] • REC • Grameenphone • BD",
            CallOverlayController.formatTerminalMetaLine(unsavedCall)
        )

        // Unsaved international caller where displayName equals remoteNumber: returns null & shows country name
        val sameNameAndNumber = CallUiState(
            phase = CallPhase.CONNECTED,
            displayName = "+44 20 7946 0958",
            remoteNumber = "+44 20 7946 0958",
            isSimCall = false,
            accountSlot = 2
        )
        assertNull(CallOverlayController.formatMiniNumber(sameNameAndNumber))
        assertNull(
            com.clros.ui.components.resolveSavedContactNumber("+44 20 7946 0958", "+44 20 7946 0958")
        )
        assertEquals("SIP2", CallOverlayController.formatSlotBadge(sameNameAndNumber))
        assertEquals(
            "# [SIP2] • United Kingdom",
            CallOverlayController.formatTerminalMetaLine(sameNameAndNumber)
        )
    }

    @Test
    fun floatingOverlayControls_separateTapsFromUpwardSwipesAndDiffButtonRenderState() {
        val touchSlopPx = 30f
        val dismissThresholdPx = 108f

        // Normal taps and slight finger jitter must NOT be intercepted so buttons & tap-expand work
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 0f, dy = 0f, touchSlopPx = touchSlopPx))
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 5f, dy = -12f, touchSlopPx = touchSlopPx))
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 0f, dy = -touchSlopPx, touchSlopPx = touchSlopPx))

        // Downward or mostly horizontal drags must NOT trigger upward swipe dismissal
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 0f, dy = 60f, touchSlopPx = touchSlopPx))
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 80f, dy = -45f, touchSlopPx = touchSlopPx))
        assertFalse(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = -50f, dy = -40f, touchSlopPx = touchSlopPx))

        // Deliberate upward drag past touchSlopPx with vertical dominance IS intercepted
        assertTrue(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = 10f, dy = -42f, touchSlopPx = touchSlopPx))
        assertTrue(OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx = -15f, dy = -35f, touchSlopPx = touchSlopPx))

        // Release dismisses only when actively swiping up and past the dismiss threshold
        assertFalse(OverlaySwipeGestureEvaluator.shouldDismissOnRelease(swipingUp = false, dy = -150f, dismissThresholdPx = dismissThresholdPx))
        assertFalse(OverlaySwipeGestureEvaluator.shouldDismissOnRelease(swipingUp = true, dy = -60f, dismissThresholdPx = dismissThresholdPx))
        assertTrue(OverlaySwipeGestureEvaluator.shouldDismissOnRelease(swipingUp = true, dy = -dismissThresholdPx, dismissThresholdPx = dismissThresholdPx))
        assertTrue(OverlaySwipeGestureEvaluator.shouldDismissOnRelease(swipingUp = true, dy = -160f, dismissThresholdPx = dismissThresholdPx))

        // OverlayButtonRenderState stays equal across 1-second timer ticks, changing only on phase/speaker flips
        val incomingState = OverlayButtonRenderState(incoming = true, speakerOn = false)
        val activeEarpieceTick1 = OverlayButtonRenderState(incoming = false, speakerOn = false)
        val activeEarpieceTick2 = OverlayButtonRenderState(incoming = false, speakerOn = false)
        val activeSpeakerOn = OverlayButtonRenderState(incoming = false, speakerOn = true)

        assertEquals(activeEarpieceTick1, activeEarpieceTick2)
        assertFalse(incomingState == activeEarpieceTick1)
        assertFalse(activeEarpieceTick1 == activeSpeakerOn)

        // Expanded hit-bounds tolerate slight thumb drift off pulsing 44dp overlay buttons
        val slopPx = 60f
        assertTrue(
            com.clros.sip.OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                x = 40f,
                y = 40f,
                width = 132,
                height = 132,
                slopPx = slopPx
            )
        )
        assertTrue(
            com.clros.sip.OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                x = -45f,
                y = 175f,
                width = 132,
                height = 132,
                slopPx = slopPx
            )
        )
        assertFalse(
            com.clros.sip.OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                x = -61f,
                y = 40f,
                width = 132,
                height = 132,
                slopPx = slopPx
            )
        )
        assertFalse(
            com.clros.sip.OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                x = 40f,
                y = 193f,
                width = 132,
                height = 132,
                slopPx = slopPx
            )
        )
        // Zero-size fallback avoids dropping taps before the first layout pass completes
        assertTrue(
            com.clros.sip.OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                x = 500f,
                y = 500f,
                width = 0,
                height = 0,
                slopPx = slopPx
            )
        )

        // Debounce prevents double-firing between direct touch-up and accessibility performClick()
        assertTrue(
            com.clros.sip.OverlayControlTapEvaluator.shouldTriggerDebouncedAction(
                nowMs = 1000L,
                lastTriggerMs = 0L
            )
        )
        assertFalse(
            com.clros.sip.OverlayControlTapEvaluator.shouldTriggerDebouncedAction(
                nowMs = 1279L,
                lastTriggerMs = 1000L
            )
        )
        assertTrue(
            com.clros.sip.OverlayControlTapEvaluator.shouldTriggerDebouncedAction(
                nowMs = 1280L,
                lastTriggerMs = 1000L
            )
        )
    }

    @Test
    fun callOverlayPresentationPolicy_enforcesExactIncomingOutgoingBackMinimizeAndMultiCallRules() {
        // 1. Incoming call with screen ON & unlocked -> starts minimized WITH floating overlay
        val incomingUnlocked = CallOverlayPresentationPolicy.onIncomingCallArrived(isDeviceLockedOrScreenOff = false)
        assertTrue(incomingUnlocked.isMinimized)
        assertTrue(incomingUnlocked.showFloatingOverlay)

        var call = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            remoteNumber = "01711000123",
            isIncoming = true,
            isSimCall = true,
            isMinimized = incomingUnlocked.isMinimized,
            showFloatingOverlay = incomingUnlocked.showFloatingOverlay
        )
        assertTrue(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 2. Answering from floating overlay -> stays on top in floating overlay
        val answeredFlags = CallOverlayPresentationPolicy.onIncomingCallAnswered(call)
        call = call.copy(
            phase = CallPhase.CONNECTED,
            isMinimized = answeredFlags.isMinimized,
            showFloatingOverlay = answeredFlags.showFloatingOverlay
        )
        assertTrue(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 3. Tapping overlay opens full screen -> hides floating overlay
        val expanded = CallOverlayPresentationPolicy.onExpandFullScreen()
        call = call.copy(isMinimized = expanded.isMinimized, showFloatingOverlay = expanded.showFloatingOverlay)
        assertFalse(call.isMinimized)
        assertFalse(call.showFloatingOverlay)
        assertFalse(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 4. Pressing Back from full screen -> returns to previous screen with NO floating overlay
        val backPressed = CallOverlayPresentationPolicy.onNavigateBackFromCallScreen()
        call = call.copy(isMinimized = backPressed.isMinimized, showFloatingOverlay = backPressed.showFloatingOverlay)
        assertTrue(call.isMinimized)
        assertFalse(call.showFloatingOverlay)
        assertFalse(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 5. Clicking top-left Minimize pill on Active Call screen -> explicitly opens floating overlay
        val minimizedViaPill = CallOverlayPresentationPolicy.onMinimizeButtonClicked()
        call = call.copy(isMinimized = minimizedViaPill.isMinimized, showFloatingOverlay = minimizedViaPill.showFloatingOverlay)
        assertTrue(call.isMinimized)
        assertTrue(call.showFloatingOverlay)
        assertTrue(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 6. Swiping up floating overlay -> hides overlay while call remains active
        val swipedUp = CallOverlayPresentationPolicy.onOverlaySwipedUp()
        call = call.copy(isMinimized = swipedUp.isMinimized, showFloatingOverlay = swipedUp.showFloatingOverlay)
        assertTrue(call.isActive)
        assertFalse(call.showFloatingOverlay)
        assertFalse(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 7. Incoming call with screen OFF / locked -> opens full screen, NO floating overlay
        val incomingLocked = CallOverlayPresentationPolicy.onIncomingCallArrived(isDeviceLockedOrScreenOff = true)
        assertFalse(incomingLocked.isMinimized)
        assertFalse(incomingLocked.showFloatingOverlay)

        // 8. Dialed (outgoing) call -> opens full screen, NO floating overlay; Back -> NO floating overlay; Minimize pill -> overlay
        val outgoing = CallOverlayPresentationPolicy.onOutgoingCallStarted()
        assertFalse(outgoing.isMinimized)
        assertFalse(outgoing.showFloatingOverlay)
        var outgoingCall = CallUiState(
            phase = CallPhase.OUTGOING_CALLING,
            remoteNumber = "01812345678",
            isIncoming = false,
            isSimCall = true,
            isMinimized = outgoing.isMinimized,
            showFloatingOverlay = outgoing.showFloatingOverlay
        )
        assertFalse(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = outgoingCall,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )
        val outgoingBack = CallOverlayPresentationPolicy.onNavigateBackFromCallScreen()
        outgoingCall = outgoingCall.copy(isMinimized = outgoingBack.isMinimized, showFloatingOverlay = outgoingBack.showFloatingOverlay)
        assertFalse(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = outgoingCall,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )
        val outgoingMinimizePill = CallOverlayPresentationPolicy.onMinimizeButtonClicked()
        outgoingCall = outgoingCall.copy(isMinimized = outgoingMinimizePill.isMinimized, showFloatingOverlay = outgoingMinimizePill.showFloatingOverlay)
        assertTrue(
            CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = outgoingCall,
                systemOverlayGranted = true,
                userOptedIn = true,
                popupDismissed = false,
                isDeviceLockedOrScreenOff = false
            )
        )

        // 9. Multi-call prevention: blocks dialing whenever either a SIM or SIP call is running
        assertTrue(CallOverlayPresentationPolicy.canPlaceOutgoingCall(hasActiveSimCall = false, hasActiveSipCall = false))
        assertFalse(CallOverlayPresentationPolicy.canPlaceOutgoingCall(hasActiveSimCall = true, hasActiveSipCall = false))
        assertFalse(CallOverlayPresentationPolicy.canPlaceOutgoingCall(hasActiveSimCall = false, hasActiveSipCall = true))
        assertFalse(CallOverlayPresentationPolicy.canPlaceOutgoingCall(hasActiveSimCall = true, hasActiveSipCall = true))

        // 10. Call channels upgraded to v3/v4 with non-silent defaults for heads-up banner & status-bar icons
        assertEquals("clros_call_incoming_banner_v3", CallNotificationBuilder.CHANNEL_INCOMING_BANNER_ID)
        assertEquals("clros_call_ongoing_v4", CallNotificationBuilder.CHANNEL_ONGOING_CALL_ID)

        // 11. Incoming banner mode (floating overlay OFF, screen unlocked) stays non-silent with
        // fullScreenIntent attached so Android 12–16 displays the heads-up Answer/Decline banner preview
        val unlockedBannerSpec = CallNotificationBuilder.resolveIncomingNotificationSpec(
            useBannerChannel = true,
            useFullScreenIntent = false
        )
        assertEquals(CallNotificationBuilder.CHANNEL_INCOMING_BANNER_ID, unlockedBannerSpec.channelId)
        assertFalse(unlockedBannerSpec.silent)
        assertTrue(unlockedBannerSpec.attachFullScreenIntent)
        assertEquals(androidx.core.app.NotificationCompat.PRIORITY_MAX, unlockedBannerSpec.priority)

        // 12. Popup-mode shade channel (floating overlay ON, screen unlocked) stays silent without
        // fullScreenIntent so Android does not drop a duplicate banner over the floating popup
        val popupShadeSpec = CallNotificationBuilder.resolveIncomingNotificationSpec(
            useBannerChannel = false,
            useFullScreenIntent = false
        )
        assertEquals(CallNotificationBuilder.CHANNEL_INCOMING_SHADE_ID, popupShadeSpec.channelId)
        assertTrue(popupShadeSpec.silent)
        assertFalse(popupShadeSpec.attachFullScreenIntent)
        assertEquals(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT, popupShadeSpec.priority)

        // 13. SIP service notification small icon switches between online, partial (1 of 2), and offline
        val acc1Online = com.clros.sip.SipAccountRuntimeState(
            id = "a1", slotIndex = 1, displayName = "Line 1", username = "09649001",
            state = com.clros.sip.SipConnectionState.REGISTERED
        )
        val acc2Online = com.clros.sip.SipAccountRuntimeState(
            id = "a2", slotIndex = 2, displayName = "Line 2", username = "09649002",
            state = com.clros.sip.SipConnectionState.REGISTERED
        )
        val acc2Offline = acc2Online.copy(state = com.clros.sip.SipConnectionState.OFFLINE)

        val allOnlineVisual = CallNotificationBuilder.resolveSipServiceNotificationVisual(
            com.clros.sip.SipAccountStatus(
                state = com.clros.sip.SipConnectionState.REGISTERED,
                configuredCount = 2,
                registeredCount = 2,
                isNetworkAvailable = true,
                accounts = listOf(acc1Online, acc2Online)
            )
        )
        assertEquals(R.drawable.ic_stat_sip_online, allOnlineVisual.smallIconRes)

        val partialVisual = CallNotificationBuilder.resolveSipServiceNotificationVisual(
            com.clros.sip.SipAccountStatus(
                state = com.clros.sip.SipConnectionState.REGISTERED,
                configuredCount = 2,
                registeredCount = 1,
                isNetworkAvailable = true,
                accounts = listOf(acc1Online, acc2Offline)
            )
        )
        assertEquals(R.drawable.ic_stat_sip_partial, partialVisual.smallIconRes)

        val offlineVisual = CallNotificationBuilder.resolveSipServiceNotificationVisual(
            com.clros.sip.SipAccountStatus(
                state = com.clros.sip.SipConnectionState.OFFLINE,
                configuredCount = 2,
                registeredCount = 0,
                isNetworkAvailable = false,
                accounts = listOf(acc1Online, acc2Online)
            )
        )
        assertEquals(R.drawable.ic_stat_sip_offline, offlineVisual.smallIconRes)
    }

    @Test
    fun missedCallNotifier_authenticatesInternalCallbackActionsAndRejectsSpoofedIntents() {
        val secretKey = ByteArray(32) { idx -> (idx * 7 + 13).toByte() }
        val action = com.clros.telecom.MissedCallNotifier.ACTION_CALLBACK_SIM
        val legitNumber = "+8801712345678"
        val legitTag = com.clros.telecom.MissedCallNotifier.computeActionAuthTag(
            secretKey = secretKey,
            action = action,
            number = legitNumber,
            sipSlot = 1
        )

        // Legitimate notification PendingIntent tag verifies cleanly
        assertTrue(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = action,
                number = legitNumber,
                sipSlot = 1,
                providedTag = legitTag
            )
        )

        // External app sending EXTRA_MISSED_ACTION without a valid tag is rejected
        assertFalse(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = action,
                number = legitNumber,
                sipSlot = 1,
                providedTag = null
            )
        )
        assertFalse(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = action,
                number = legitNumber,
                sipSlot = 1,
                providedTag = "0".repeat(64)
            )
        )

        // Tampering with the phone number, action, or SIP slot invalidates the tag
        assertFalse(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = action,
                number = "+19005551234",
                sipSlot = 1,
                providedTag = legitTag
            )
        )
        assertFalse(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = com.clros.telecom.MissedCallNotifier.ACTION_CALLBACK_SIP,
                number = legitNumber,
                sipSlot = 1,
                providedTag = legitTag
            )
        )
        assertFalse(
            com.clros.telecom.MissedCallNotifier.verifyActionAuthTag(
                secretKey = secretKey,
                action = action,
                number = legitNumber,
                sipSlot = 2,
                providedTag = legitTag
            )
        )
    }

    @Test
    fun splitCallPillLayout_keepsCenterDividerAtExactHalfwayWithAndWithoutEdgeDots() {
        val withDots = com.clros.ui.components.SplitCallPillLayout.resolveInsets(hasEdgeDots = true)
        val withoutDots = com.clros.ui.components.SplitCallPillLayout.resolveInsets(hasEdgeDots = false)

        // Outer horizontal padding must always be 0dp on both edges so two weight(1f) halves
        // divide the full pill width strictly 50/50 around the center divider.
        assertEquals(0f, withDots.outerStartDp, 0.001f)
        assertEquals(0f, withDots.outerEndDp, 0.001f)
        assertEquals(0f, withoutDots.outerStartDp, 0.001f)
        assertEquals(0f, withoutDots.outerEndDp, 0.001f)

        // Without edge dots, left and right halves are strictly mirror-symmetric
        assertEquals(withoutDots.leftStartDp, withoutDots.rightEndDp, 0.001f)
        assertEquals(withoutDots.leftEndDp, withoutDots.rightStartDp, 0.001f)

        // With overlaid edge dots, inner divider-side padding stays symmetric while right text clears the dot rail
        assertEquals(withDots.leftEndDp, withDots.rightStartDp, 0.001f)
        assertEquals(
            com.clros.ui.components.SplitCallPillLayout.EDGE_DOT_RAIL_WIDTH_DP,
            withDots.rightEndDp,
            0.001f
        )
    }

    @Test
    fun sipManager_callLifecycleGuard_blocksGhostOnHoldAfterEndAndReconnect() {
        // 1. Regression: after a SIP call is held, resumed, and ended, UI is IDLE (hasActiveUiCall=false)
        //    and activeCall is null. Any late Paused/Pausing/PausedByRemote event on internet reconnect
        //    MUST be ignored and force-terminated so an empty "Unknown • On Hold" call can never appear.
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.IGNORE_AND_TERMINATE,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = false,
                isHoldEvent = true,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = false,
                hasActiveUiCall = false,
                isAlreadyTerminatedCall = false
            )
        )

        // 2. Late Paused/StreamsRunning callback from a call already marked terminated is always rejected
        //    even if another UI call happens to be active.
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.IGNORE_AND_TERMINATE,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = false,
                isHoldEvent = true,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = true,
                hasActiveUiCall = true,
                isAlreadyTerminatedCall = true
            )
        )
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.IGNORE_AND_TERMINATE,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = false,
                isHoldEvent = false,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = false,
                hasActiveUiCall = false,
                isAlreadyTerminatedCall = true
            )
        )

        // 3. Legitimate hold on a tracked active call continues to apply cleanly.
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.APPLY,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = false,
                isHoldEvent = true,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = true,
                hasActiveUiCall = true,
                isAlreadyTerminatedCall = false
            )
        )

        // 4. Legitimate incoming ringing, outgoing initiation, and terminal cleanup events apply cleanly.
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.APPLY,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = true,
                isTerminalEvent = false,
                isHoldEvent = false,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = false,
                hasActiveUiCall = false,
                isAlreadyTerminatedCall = false
            )
        )
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.APPLY,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = false,
                isHoldEvent = false,
                isOutgoingInitiationEvent = true,
                isTrackedActiveCall = false,
                hasActiveUiCall = false,
                isAlreadyTerminatedCall = false
            )
        )
        assertEquals(
            com.clros.sip.SipCallStateTransitionDecision.APPLY,
            SipManager.evaluateCallStateTransition(
                isIncomingEvent = false,
                isTerminalEvent = true,
                isHoldEvent = false,
                isOutgoingInitiationEvent = false,
                isTrackedActiveCall = false,
                hasActiveUiCall = false,
                isAlreadyTerminatedCall = true
            )
        )

        // 5. Network drop/reconnect sweeps lingering calls whenever there is no verified live call.
        assertTrue(
            SipManager.shouldSweepLingeringCallsOnNetworkChange(
                hasTrackedActiveCall = false,
                hasActiveUiCall = false
            )
        )
        assertTrue(
            SipManager.shouldSweepLingeringCallsOnNetworkChange(
                hasTrackedActiveCall = false,
                hasActiveUiCall = true
            )
        )
        assertTrue(
            SipManager.shouldSweepLingeringCallsOnNetworkChange(
                hasTrackedActiveCall = true,
                hasActiveUiCall = false
            )
        )
        assertFalse(
            SipManager.shouldSweepLingeringCallsOnNetworkChange(
                hasTrackedActiveCall = true,
                hasActiveUiCall = true
            )
        )
    }

    @Test
    fun mizuBalanceEngine_isolatesProvidersValidatesUrlsExpandsPlaceholdersAndParsesPayloads() {
        // 1. Strict isolation: BanglaCall / AmarIP and Weblink stay on SipBillingClient and are excluded
        val banglaCall = SipAccountConfig(
            id = "bc1",
            displayName = "BanglaCall",
            username = "09649200610",
            password = "secret",
            serverDomain = "sip.amarip.com"
        )
        val weblink = SipAccountConfig(
            id = "wl1",
            displayName = "Weblink",
            username = "09647123456",
            password = "secret",
            serverDomain = "sip.weblink.com.bd"
        )
        val thirdParty = SipAccountConfig(
            id = "tp1",
            displayName = "VoipProvider",
            username = "alice+1",
            authUsername = "auth_alice",
            password = "p@ss word",
            serverDomain = "sip.voipprovider.net"
        )
        assertFalse(MizuBalanceEngine.isEligibleAccount(banglaCall))
        assertFalse(MizuBalanceEngine.isEligibleAccount(weblink))
        assertTrue(MizuBalanceEngine.isEligibleAccount(thirdParty))

        // 2. URL validation: supports optional MizuDroid leading '*', enforces https://, blocks local/private hosts
        val validWithStar = MizuBalanceEngine.validateAndNormalizeUrl(
            "*https://api.voipprovider.net/balance?user=USERNAME&pass=PASSWORD"
        )
        assertTrue(validWithStar.isValid)
        assertEquals(
            "https://api.voipprovider.net/balance?user=USERNAME&pass=PASSWORD",
            validWithStar.normalizedUrl
        )

        val cleartextHttp = MizuBalanceEngine.validateAndNormalizeUrl(
            "http://api.voipprovider.net/balance?user=USERNAME"
        )
        assertFalse(cleartextHttp.isValid)
        assertTrue(cleartextHttp.isCleartextHttp)

        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("file:///etc/passwd").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://localhost/balance").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://127.0.0.1/balance").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://192.168.1.5/balance").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://10.0.0.2/balance").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://169.254.169.254/latest/meta-data").isValid)
        assertFalse(MizuBalanceEngine.validateAndNormalizeUrl("https://[::1]/balance").isValid)

        // 3. Placeholder expansion URL-encodes credentials safely and preserves domain
        val expanded = MizuBalanceEngine.expandUrlTemplate(
            "https://api.voipprovider.net/bal?u=USERNAME&a=AUTHUSER&p=PASSWORD&d=DOMAIN",
            thirdParty
        )
        assertTrue(expanded.contains("u=alice%2B1"))
        assertTrue(expanded.contains("a=auth_alice"))
        assertTrue(expanded.contains("p=p%40ss+word") || expanded.contains("p=p%40ss%20word"))
        assertTrue(expanded.contains("d=sip.voipprovider.net"))

        // 4. Passive SIP header extraction
        val headerMap = mapOf(
            "X-Balance" to "14.75",
            "X-Currency" to "USD"
        )
        val fromHeader = MizuBalanceEngine.extractFromHeaders(
            headerLookup = { headerMap[it] },
            source = MizuBalanceSource.SIP_HEADER
        )
        assertEquals(14.75, fromHeader?.amount ?: 0.0, 0.001)
        assertEquals("$", fromHeader?.currency)
        assertEquals("$14.75", fromHeader?.displayText)

        // 5. XML, JSON, and plain-text payload parsing + currency formatting
        val fromXml = MizuBalanceEngine.parseRawBalancePayload(
            raw = "<response><balance>23.40</balance><currency>EUR</currency></response>",
            source = MizuBalanceSource.HTTP_API
        )
        assertEquals(23.40, fromXml?.amount ?: 0.0, 0.001)
        assertEquals("€23.40", fromXml?.displayText)

        val fromJson = MizuBalanceEngine.parseRawBalancePayload(
            raw = """{"balance": 8.5, "currency": "USD"}""",
            source = MizuBalanceSource.HTTP_API
        )
        assertEquals(8.5, fromJson?.amount ?: 0.0, 0.001)
        assertEquals("$8.50", fromJson?.displayText)

        val fromPlain = MizuBalanceEngine.parseRawBalancePayload(
            raw = "Balance: 120.00 BDT",
            source = MizuBalanceSource.SIP_NOTIFY
        )
        assertEquals(120.0, fromPlain?.amount ?: 0.0, 0.001)
        assertEquals("৳120.00", fromPlain?.displayText)

        // Reject HTML error pages
        assertNull(
            MizuBalanceEngine.parseRawBalancePayload(
                raw = "<!DOCTYPE html><html><body>404 Not Found</body></html>",
                source = MizuBalanceSource.HTTP_API
            )
        )
    }

    @Test
    fun callOverlayController_uses55PercentWidthInLandscapeAndFullWidthInPortrait() {
        assertEquals(0.55f, CallOverlayController.LANDSCAPE_WIDTH_FRACTION, 0.0001f)

        // Portrait phone -> full width (MATCH_PARENT)
        assertEquals(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            CallOverlayController.resolveOverlayWindowWidthPx(
                displayWidthPx = 1080,
                displayHeightPx = 2400,
                isLandscapeConfig = false
            )
        )

        // Landscape phone (2400x1080) -> exactly 55% of width = 1320px
        assertEquals(
            1320,
            CallOverlayController.resolveOverlayWindowWidthPx(
                displayWidthPx = 2400,
                displayHeightPx = 1080,
                isLandscapeConfig = true
            )
        )

        // Landscape tablet (2560x1600) -> 55% = 1408px
        assertEquals(
            1408,
            CallOverlayController.resolveOverlayWindowWidthPx(
                displayWidthPx = 2560,
                displayHeightPx = 1600,
                isLandscapeConfig = true
            )
        )

        // Invalid dimensions fall back safely to MATCH_PARENT
        assertEquals(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            CallOverlayController.resolveOverlayWindowWidthPx(
                displayWidthPx = 0,
                displayHeightPx = 0,
                isLandscapeConfig = true
            )
        )
    }

    @Test
    fun mizuBalanceEngine_extractsFromRawSipPacketsAndRejectsOutgoingOrNonBalancePayloads() {
        // 1. REGISTER 200 OK with proprietary KS Network header + currency header
        val register200CustomHeader = """
            channel [0x7b8c1234]: received [418] new bytes from [UDP://110.76.128.122:5060]:
            SIP/2.0 200 OK
            Via: SIP/2.0/UDP 10.0.0.5:5060;branch=z9hG4bK.abc
            From: <sip:09652123456@110.76.128.122>;tag=123
            To: <sip:09652123456@110.76.128.122>;tag=456
            Call-ID: reg-1
            CSeq: 2 REGISTER
            X-KSNet-Balance: 85.40
            X-Currency: BDT
            Content-Length: 0
        """.trimIndent()
        val det1 = MizuBalanceEngine.extractFromRawSipLogMessage(register200CustomHeader)
        assertEquals("09652123456", det1?.username)
        assertEquals("110.76.128.122", det1?.serverHost)
        assertEquals(85.40, det1?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳85.40", det1?.parsed?.displayText)
        assertEquals(MizuBalanceSource.SIP_HEADER, det1?.parsed?.source)

        // 2. Alternate Belle-SIP log format (message received from [TLS://...]) with P-Account-Balance
        val tlsRegister200 = """
            channel [0x7b8c9999]: message received from [TLS://110.76.128.122:5061]:
            SIP/2.0 200 OK
            To: <sip:09652123456@110.76.128.122>;tag=999
            P-Account-Balance: 45.20
            Content-Length: 0
        """.trimIndent()
        val det2 = MizuBalanceEngine.extractFromRawSipLogMessage(tlsRegister200)
        assertEquals(45.20, det2?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("45.20", det2?.parsed?.displayText)

        // 3. SIP/2.0 200 OK reason phrase carrying balance
        val reasonPhrase200 = """
            channel [0x7b8c1234]: received [220] new bytes from [UDP://110.76.128.122:5060]:
            SIP/2.0 200 OK Balance: 32.50 BDT
            To: <sip:09652123456@110.76.128.122>;tag=77
            Content-Length: 0
        """.trimIndent()
        val det3 = MizuBalanceEngine.extractFromRawSipLogMessage(reasonPhrase200)
        assertEquals(32.50, det3?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳32.50", det3?.parsed?.displayText)

        // 4. Server-pushed SIP MESSAGE with text body and MizuDroid CREDIT format
        val sipMessageBdt = """
            channel [0x7b8c1234]: received [310] new bytes from [UDP://110.76.128.122:5060]:
            MESSAGE sip:09652123456@110.76.128.122 SIP/2.0
            From: <sip:110.76.128.122>;tag=srv1
            To: <sip:09652123456@110.76.128.122>
            Content-Type: text/plain
            Content-Length: 19

            Balance: 120.50 BDT
        """.trimIndent()
        val det4 = MizuBalanceEngine.extractFromRawSipLogMessage(sipMessageBdt)
        assertEquals("09652123456", det4?.username)
        assertEquals(120.50, det4?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳120.50", det4?.parsed?.displayText)
        assertEquals(MizuBalanceSource.SIP_MESSAGE, det4?.parsed?.source)

        val sipMessageMizuCredit = """
            channel [0x7b8c1234]: received [300] new bytes from [UDP://110.76.128.122:5060]:
            MESSAGE sip:09652123456@110.76.128.122 SIP/2.0
            From: <sip:balance@110.76.128.122>;tag=srv2
            To: <sip:09652123456@110.76.128.122>
            Content-Type: text/plain

            CREDIT,Credit: 2 USD
        """.trimIndent()
        val det5 = MizuBalanceEngine.extractFromRawSipLogMessage(sipMessageMizuCredit)
        assertEquals(2.0, det5?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("$2.00", det5?.parsed?.displayText)
        assertEquals(MizuBalanceSource.SIP_MESSAGE, det5?.parsed?.source)

        // 5. Server-pushed SIP MESSAGE with standalone numeric amount from server URI
        val sipMessageNumericServer = """
            channel [0x7b8c1234]: received [260] new bytes from [UDP://110.76.128.122:5060]:
            MESSAGE sip:09652123456@110.76.128.122 SIP/2.0
            From: <sip:110.76.128.122>;tag=srv3
            To: <sip:09652123456@110.76.128.122>
            Content-Type: text/plain

            45.20
        """.trimIndent()
        val det6 = MizuBalanceEngine.extractFromRawSipLogMessage(sipMessageNumericServer)
        assertEquals(45.20, det6?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("45.20", det6?.parsed?.displayText)

        // 6. NOTIFY with Event: message-summary containing balance vs voicemail-only MWI
        val notifyWithBalance = """
            channel [0x7b8c1234]: received [310] new bytes from [UDP://110.76.128.122:5060]:
            NOTIFY sip:09652123456@110.76.128.122 SIP/2.0
            Event: message-summary
            Content-Type: application/simple-message-summary

            Messages-Waiting: no
            Account-Balance: 64.75 BDT
        """.trimIndent()
        val det7 = MizuBalanceEngine.extractFromRawSipLogMessage(notifyWithBalance)
        assertEquals(64.75, det7?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳64.75", det7?.parsed?.displayText)
        assertEquals(MizuBalanceSource.SIP_NOTIFY, det7?.parsed?.source)

        val notifyVoicemailOnly = """
            channel [0x7b8c1234]: received [280] new bytes from [UDP://110.76.128.122:5060]:
            NOTIFY sip:09652123456@110.76.128.122 SIP/2.0
            Event: message-summary
            Content-Type: application/simple-message-summary

            Messages-Waiting: yes
            Voice-Message: 2/0 (0/0)
        """.trimIndent()
        assertNull(MizuBalanceEngine.extractFromRawSipLogMessage(notifyVoicemailOnly))

        // 7. Outgoing packets must ALWAYS be ignored
        val outgoingPacket = """
            channel [0x7b8c1234]: message sent to [UDP://110.76.128.122:5060]:
            REGISTER sip:110.76.128.122 SIP/2.0
            X-Balance: 999.00
            Content-Length: 0
        """.trimIndent()
        assertNull(MizuBalanceEngine.extractFromRawSipLogMessage(outgoingPacket))

        // 8. 200 OK with SDP body must NOT misread SDP ports/numbers as balance
        val invite200Sdp = """
            channel [0x7b8c1234]: received [450] new bytes from [UDP://110.76.128.122:5060]:
            SIP/2.0 200 OK
            To: <sip:09652123456@110.76.128.122>;tag=sdp1
            Content-Type: application/sdp

            v=0
            o=- 12345 12345 IN IP4 110.76.128.122
            s=Session
            c=IN IP4 110.76.128.122
            t=0 0
            m=audio 16384 RTP/AVP 0 8 18
        """.trimIndent()
        assertNull(MizuBalanceEngine.extractFromRawSipLogMessage(invite200Sdp))

        // 9. Currency code BEFORE amount in multi-number message (must NOT grab phone number!)
        val msgCurrencyBeforeNumber = """
            channel [0x7b8c1234]: received [320] new bytes from [UDP://110.76.128.122:5060]:
            MESSAGE sip:09652123456@110.76.128.122 SIP/2.0
            From: <sip:110.76.128.122>;tag=srv9
            To: <sip:09652123456@110.76.128.122>
            Content-Type: text/plain

            Account 09652123456 Your balance is BDT 45.20
        """.trimIndent()
        val det9 = MizuBalanceEngine.extractFromRawSipLogMessage(msgCurrencyBeforeNumber)
        assertEquals(45.20, det9?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳45.20", det9?.parsed?.displayText)

        // 10. Quoted From display name carrying balance
        val fromDisplayBalance = """
            channel [0x7b8c1234]: received [290] new bytes from [UDP://110.76.128.122:5060]:
            SIP/2.0 200 OK
            From: "Balance: Tk. 120.50" <sip:09652123456@110.76.128.122>;tag=d1
            To: <sip:09652123456@110.76.128.122>;tag=d2
            Content-Length: 0
        """.trimIndent()
        val det10 = MizuBalanceEngine.extractFromRawSipLogMessage(fromDisplayBalance)
        assertEquals(120.50, det10?.parsed?.amount ?: 0.0, 0.001)
        assertEquals("৳120.50", det10?.parsed?.displayText)

        // 11. iTelSwitchPlus REGISTER 200 OK custom header with Credit-Limit & Total-Limit & Currency
        val itelSwitchHeader = """
            channel [0x7b8c1234]: received [430] new bytes from [UDP://110.76.128.122:5060]:
            SIP/2.0 200 OK
            From: <sip:09652123456@110.76.128.122>;tag=it1
            To: <sip:09652123456@110.76.128.122>;tag=it2
            Server: iTelSwitchPlus
            iTelSwitchPlus: Balance=14.2416 Credit-Limit=0.0 Total-Limit=14.2416 Currency=BDT
            Content-Length: 0
        """.trimIndent()
        val det11 = MizuBalanceEngine.extractFromRawSipLogMessage(itelSwitchHeader)
        assertEquals("09652123456", det11?.username)
        assertEquals("110.76.128.122", det11?.serverHost)
        assertEquals(14.2416, det11?.parsed?.amount ?: 0.0, 0.0001)
        assertEquals("৳14.24", det11?.parsed?.displayText)

        // 12. MizuDroid-style Credit-Limit / Total-Limit without "Balance=" prefix (even if Currency=NONE)
        val creditLimitLine = MizuBalanceEngine.parseBalanceFromMessageText(
            raw = "Registered. 14.2416 Credit-Limit=0.0 Total-Limit=14.2416 Currency=NONE",
            source = MizuBalanceSource.SIP_HEADER
        )
        assertEquals(14.2416, creditLimitLine?.amount ?: 0.0, 0.0001)
        assertEquals("14.24", creditLimitLine?.displayText)
    }

    @Test
    fun sipManager_ringbackGuardPreventsOverlapWithEarlyMedia() {
        assertTrue(SipManager.shouldPlayLocalRingbackTone(hasEarlyMedia = false, hasRemoteAudio = false))
        assertFalse(SipManager.shouldPlayLocalRingbackTone(hasEarlyMedia = true, hasRemoteAudio = false))
        assertFalse(SipManager.shouldPlayLocalRingbackTone(hasEarlyMedia = false, hasRemoteAudio = true))
        assertFalse(SipManager.shouldPlayLocalRingbackTone(hasEarlyMedia = true, hasRemoteAudio = true))
    }

    @Test
    fun bdSimOperator_detectsAllBangladeshiCarriersAndSeparatesAirtelFromRobi() {
        // Airtel must NEVER be misclassified as Robi even if carrier string mentions Robi-Airtel
        assertEquals(BdSimOperator.AIRTEL, BdSimOperator.detect("Airtel", "SIM 1"))
        assertEquals(BdSimOperator.AIRTEL, BdSimOperator.detect("Robi-Airtel", "Airtel BD"))
        if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            assertFalse(BdSimOperator.AIRTEL.isUnderDevelopment)
            assertTrue(BdSimOperator.AIRTEL.isSupportedForCheck)
            assertTrue(BdSimOperator.AIRTEL.isOnlineLoginAvailable)
            assertFalse(BdSimOperator.AIRTEL.usesApiOtpLogin)
            assertEquals("*1#", BdSimOperator.AIRTEL.balanceUssd)
            assertTrue(BdSimOperator.AIRTEL.requiresInteractiveUssdAccessibility)
            assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.AIRTEL.checkMethod)
            assertEquals(SimBalanceMode.OFFLINE_USSD, BdSimOperator.AIRTEL.defaultBalanceMode)
            assertEquals(SimBalanceCheckMethod.CIRKLE_API, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.ONLINE_API))
            assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
        } else {
            assertFalse(BdSimOperator.AIRTEL.isUnderDevelopment)
            assertTrue(BdSimOperator.AIRTEL.isSupportedForCheck)
            assertTrue(BdSimOperator.AIRTEL.isOnlineLoginAvailable)
            assertTrue(BdSimOperator.AIRTEL.usesApiOtpLogin)
            assertEquals("*1#", BdSimOperator.AIRTEL.balanceUssd)
            assertFalse(BdSimOperator.AIRTEL.requiresInteractiveUssdAccessibility)
            assertEquals(SimBalanceCheckMethod.CIRKLE_API, BdSimOperator.AIRTEL.checkMethod)
            assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.AIRTEL.defaultBalanceMode)
            assertEquals(SimBalanceCheckMethod.CIRKLE_API, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.ONLINE_API))
            assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
        }

        val robi = BdSimOperator.detect("Robi", "Robi Axiata")
        assertEquals(BdSimOperator.ROBI, robi)
        assertEquals("*222#", robi.balanceUssd)
        assertFalse(robi.isUnderDevelopment)
        assertTrue(robi.isSupportedForCheck)
        assertTrue(robi.usesUssd)

        assertEquals(BdSimOperator.GRAMEENPHONE, BdSimOperator.detect("Grameenphone", "GP"))
        assertEquals(BdSimOperator.SKITTO, BdSimOperator.detect("Skitto", "SIM 2"))
        assertEquals(BdSimOperator.RYZE, BdSimOperator.detect("RYZE", "SIM 2"))
        assertEquals("*121*1*1*1#", BdSimOperator.GRAMEENPHONE.balanceUssd)
        assertTrue(BdSimOperator.GRAMEENPHONE.usesUssd)

        val bl = BdSimOperator.detect("Banglalink", "BL 4G")
        assertEquals(BdSimOperator.BANGLALINK, bl)
        assertEquals(if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) "*124#" else "", bl.balanceUssd)
        assertFalse(bl.isUnderDevelopment)
        assertTrue(bl.isSupportedForCheck)
        assertTrue(bl.usesApiOtpLogin)
        assertEquals(SimBalanceCheckMethod.MYBL_API, bl.checkMethod)

        val teletalk = BdSimOperator.detect("Teletalk", "Teletalk 4G")
        assertEquals(BdSimOperator.TELETALK, teletalk)
        assertEquals("*152#", teletalk.balanceUssd)
        assertTrue(teletalk.usesUssd)

        assertEquals(BdSimOperator.UNSUPPORTED, BdSimOperator.detect("AT&T", "Unknown"))
        assertEquals("Unsupported", BdSimOperator.UNSUPPORTED.displayName)
        assertEquals("Unsupported", BdSimOperator.UNSUPPORTED.shortLabel)
    }

    @Test
    fun bdSimOperator_detectsViaHardwareMccMncAcrossAndroid8ToLatestAndBlocksSpoofing() {
        // Android 10+ mccString/mncString and Android 8-9 unpadded numeric mnc
        assertEquals(
            BdSimOperator.GRAMEENPHONE,
            BdSimOperator.detect(
                TelecomSimInfo(
                    slotIndex = 1,
                    subscriptionId = 10,
                    displayName = "Robi", // user-renamed label cannot spoof MCC/MNC
                    carrierName = "SIM 1",
                    mcc = "470",
                    mnc = "1"
                )
            )
        )
        assertEquals(
            BdSimOperator.GRAMEENPHONE,
            BdSimOperator.detect(carrierName = "", displayName = "SIM 1", simOperatorCode = "47001")
        )

        // 470-02 disambiguates merged Airtel vs Robi using authentic SIM/carrier name
        assertEquals(
            BdSimOperator.ROBI,
            BdSimOperator.detect(carrierName = "Robi", displayName = "SIM 1", mcc = "470", mnc = "02")
        )
        assertEquals(
            BdSimOperator.ROBI,
            BdSimOperator.detect(carrierName = "", displayName = "SIM 1", simOperatorCode = "47002")
        )
        assertEquals(
            BdSimOperator.AIRTEL,
            BdSimOperator.detect(
                carrierName = "Airtel",
                displayName = "SIM 2",
                mcc = "470",
                mnc = "02"
            )
        )
        assertEquals(
            BdSimOperator.AIRTEL,
            BdSimOperator.detect(
                carrierName = "",
                displayName = "SIM 2",
                simOperatorCode = "47002",
                simOperatorName = "airtel"
            )
        )

        // Banglalink (470-03), Teletalk (470-04), legacy Airtel (470-07)
        assertEquals(
            BdSimOperator.BANGLALINK,
            BdSimOperator.detect(carrierName = "", displayName = "SIM 1", mcc = "470", mnc = "3")
        )
        assertEquals(
            BdSimOperator.TELETALK,
            BdSimOperator.detect(carrierName = "", displayName = "SIM 1", mcc = "470", mnc = "04")
        )
        assertEquals(
            BdSimOperator.AIRTEL,
            BdSimOperator.detect(carrierName = "", displayName = "SIM 1", mcc = "470", mnc = "7")
        )

        // Foreign SIMs cannot spoof a Bangladeshi operator even with a renamed display/carrier label
        assertEquals(
            BdSimOperator.UNSUPPORTED,
            BdSimOperator.detect(
                TelecomSimInfo(
                    slotIndex = 1,
                    subscriptionId = 22,
                    displayName = "Grameenphone",
                    carrierName = "GP",
                    mcc = "310",
                    mnc = "410"
                )
            )
        )
        assertEquals(
            BdSimOperator.UNSUPPORTED,
            BdSimOperator.detect(
                carrierName = "Airtel",
                displayName = "Airtel",
                simOperatorCode = "40445" // India Airtel MCC 404 -> unsupported for BD balance
            )
        )
        // Skitto (GP sub-brand on 470-01) and Ryze (BL sub-brand on 470-03) resolve distinctly
        assertEquals(
            BdSimOperator.SKITTO,
            BdSimOperator.detect(carrierName = "skitto", displayName = "Skitto", mcc = "470", mnc = "01")
        )
        assertEquals(
            BdSimOperator.SKITTO,
            BdSimOperator.detect(carrierName = "Grameenphone", displayName = "skitto", simOperatorCode = "47001")
        )
        assertEquals(
            BdSimOperator.RYZE,
            BdSimOperator.detect(carrierName = "RYZE", displayName = "Ryze", mcc = "470", mnc = "03")
        )
        assertEquals(
            BdSimOperator.RYZE,
            BdSimOperator.detect(carrierName = "Banglalink", displayName = "Ryze", simOperatorCode = "47003")
        )

        // Unknown local MNC under 470 -> Unsupported
        assertEquals(
            BdSimOperator.UNSUPPORTED,
            BdSimOperator.detect(carrierName = "Unknown", displayName = "SIM 1", mcc = "470", mnc = "09")
        )
    }

    @Test
    fun simBalanceParser_parsesBangladeshiCarriersAndIgnoresPromoOffers() {
        val gp = SimBalanceParser.parse("Main Balance 0.15 tk. Valid till 28/07/2026. Recharge 54TK for 2GB.")
        assertEquals("0.15", gp.balance)
        assertEquals("28/07/2026", gp.expiry)
        assertNull(gp.minutes)
        assertNull(gp.dataPack)

        val robi = SimBalanceParser.parse("Bal:TK 50.14 Val:27/12/2026")
        assertEquals("50.14", robi.balance)
        assertEquals("27/12/2026", robi.expiry)

        val teletalkBn = SimBalanceParser.parse("মূল ব্যালান্স ৭১.৯৫ টাকা। মেয়াদ 02/11/2036 06:00:00")
        assertEquals("71.95", teletalkBn.balance)
        assertEquals("02/11/2036 06:00:00", teletalkBn.expiry)

        val blUssd = SimBalanceParser.parse("Your main account balance is Tk 12.34 valid till 02-11-2026.")
        assertEquals("12.34", blUssd.balance)
        assertEquals("02-11-2026", blUssd.expiry)

        val blStatement = SimBalanceParser.parse(
            "Balance: 10.27 TK EXP:02-11-2026, Bonus: 45 mins & 1.5 GB Internet.",
            parsePacks = true
        )
        assertEquals("10.27", blStatement.balance)
        assertEquals("02-11-2026", blStatement.expiry)
        assertEquals("45", blStatement.minutes)
        assertEquals("1.5 GB", blStatement.dataPack)

        // Promo text without balance keyword must not spoof balance
        val promoOnly = SimBalanceParser.parse("Special Offer! Recharge 54TK to enjoy 2GB bonus")
        assertNull(promoOnly.balance)

        // Non-destructive merge preserves existing balance when partial statement arrives
        val existing = ParsedSimBalanceInfo(balance = "25.00", expiry = "15/10/2026", rawText = "Bal:TK 25.00")
        val partialStatement = SimBalanceParser.parse("Remaining 30 mins and 500 MB", parsePacks = true)
        val merged = SimBalanceParser.merge(existing, partialStatement, isSmsUpdate = true)
        assertEquals("25.00", merged.balance)
        assertEquals("15/10/2026", merged.expiry)
        assertEquals("30", merged.minutes)
        assertEquals("500 MB", merged.dataPack)
    }

    @Test
    fun simBalancePolicy_respectsApiSignInActiveCallsAndCooldown() {
        val now = 1_000_000L
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.BANGLALINK,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = false
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.BANGLALINK,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true
            )
        )
        // Airtel offline USSD (*1#) is always manual-only and never auto-refreshes post-call;
        // Airtel online Cirkle auto-refreshes when signed in (default in Standard, opt-in in Beta).
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.AIRTEL,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true,
                balanceMode = SimBalanceMode.OFFLINE_USSD
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.AIRTEL,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true,
                balanceMode = SimBalanceMode.ONLINE_API
            )
        )
        assertEquals(
            !BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.AIRTEL,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true
            )
        )
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = false,
                operator = BdSimOperator.GRAMEENPHONE,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false
            )
        )
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.ROBI,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = true
            )
        )
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.BANGLALINK,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = false
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.BANGLALINK,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true
            )
        )
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.GRAMEENPHONE,
                lastAutoRefreshMillis = now - 30_000L,
                nowMillis = now,
                hasActiveCall = false
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.TELETALK,
                lastAutoRefreshMillis = now - SimBalancePolicy.AUTO_REFRESH_COOLDOWN_MS,
                nowMillis = now,
                hasActiveCall = false
            )
        )
    }

    @Test
    fun myBlModule_normalizesMsisdnFormatsAmountAndEnforcesHttpsAllowlist() {
        assertEquals("01911223344", MyBlBalanceParser.normalizeBanglalinkMsisdn("+8801911223344"))
        assertEquals("01711223344", MyBlBalanceParser.normalizeBanglalinkMsisdn("1711223344")) // MNP support
        assertEquals("8801911223344", MyBlBalanceParser.toInternationalMsisdn("01911223344"))
        assertEquals("01911-223344", MyBlBalanceParser.formatMsisdnDisplay("01911223344"))
        assertNull(MyBlBalanceParser.normalizeBanglalinkMsisdn("12345"))
        assertEquals("42.50", MyBlBalanceParser.extractPlainAmount("৳ 42.50"))
        assertNull(MyBlBalanceParser.extractPlainAmount("—"))

        assertTrue(MyBlApiClient.isAllowedMyBlUrl("https://myblapi.banglalink.net/api/v1/balance/details/all"))
        assertTrue(MyBlApiClient.isAllowedMyBlUrl("https://web-api.banglalink.net/api/v1/user/otp-login/request"))
        assertFalse(MyBlApiClient.isAllowedMyBlUrl("http://myblapi.banglalink.net/api/v1/balance/details/all"))
        assertFalse(MyBlApiClient.isAllowedMyBlUrl("https://evil.example.com/api/v1/balance"))
    }

    @Test
    fun cirkleModule_normalizesMsisdnValidatesOtpEnforcesAllowlistAndParsesCookies() {
        assertEquals("01611223344", CirkleBalanceParser.normalizeMsisdn("+8801611223344"))
        assertEquals("01611-223344", CirkleBalanceParser.formatMsisdnDisplay("01611223344"))
        assertTrue(CirkleBalanceParser.isValidSixDigitOtp("482910"))
        assertFalse(CirkleBalanceParser.isValidSixDigitOtp("4829"))
        assertFalse(CirkleBalanceParser.isValidSixDigitOtp("48291a"))

        assertTrue(CirkleApiClient.isAllowedCirkleUrl("https://cirkle.digital/en/dashboard"))
        assertFalse(CirkleApiClient.isAllowedCirkleUrl("http://cirkle.digital/en/dashboard"))
        assertFalse(CirkleApiClient.isAllowedCirkleUrl("https://untrusted.example.org/en"))

        val cookieMap = LinkedHashMap<String, String>()
        val now = 1_700_000_000_000L
        val applied = CirkleHttpHelper.applySetCookieHeaders(
            rawCookies = listOf(
                "session_id=abc123; Path=/; Max-Age=3600; HttpOnly",
                "stale_cookie=deleted; Max-Age=0"
            ),
            target = cookieMap,
            nowMs = now
        )
        assertEquals("abc123", cookieMap["session_id"])
        assertNull(cookieMap["stale_cookie"])
        assertEquals(now + 3_600_000L, applied.earliestExpiryMs)

        val discovered = CirkleHttpHelper.discoverActionIdFromHtml(
            html = """{"dashboardBalance":"7faaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}""",
            fallbackActionId = "7fc528431644cd94a8263237f6040a1bdcca3423e9"
        )
        assertEquals("7faaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", discovered)
    }

    @Test
    fun callProximityPolicy_enablesForSipAndSimEarpieceCallsOnly() {
        val outgoingSip = CallUiState(phase = CallPhase.OUTGOING_CALLING, isSimCall = false)
        val connectedSim = CallUiState(phase = CallPhase.CONNECTED, isSimCall = true)
        val heldSim = CallUiState(phase = CallPhase.ON_HOLD, isSimCall = true)
        val ringingSim = CallUiState(phase = CallPhase.INCOMING_RINGING, isSimCall = true)
        val idle = CallUiState(phase = CallPhase.IDLE)

        assertTrue(CallProximityPolicy.shouldEnableProximity(true, outgoingSip, false))
        assertTrue(CallProximityPolicy.shouldEnableProximity(true, connectedSim, false))
        assertTrue(CallProximityPolicy.shouldEnableProximity(true, heldSim, false))

        assertFalse(CallProximityPolicy.shouldEnableProximity(true, ringingSim, false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(true, idle, false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(false, connectedSim, false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(true, connectedSim.copy(isMinimized = true), false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(true, connectedSim.copy(isSpeakerOn = true), false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(true, connectedSim.copy(isExternalAudioRoute = true), false))
        assertFalse(CallProximityPolicy.shouldEnableProximity(true, outgoingSip, true))
    }

    @Test
    fun callProximityPolicy_thresholdClampsAndHandlesFarDistance() {
        assertTrue(CallProximityPolicy.isNearDistance(distanceCm = 0f, maximumRangeCm = 8f))
        assertTrue(CallProximityPolicy.isNearDistance(distanceCm = 4.9f, maximumRangeCm = 10f))
        assertFalse(CallProximityPolicy.isNearDistance(distanceCm = 5f, maximumRangeCm = 10f))
        assertFalse(CallProximityPolicy.isNearDistance(distanceCm = 8f, maximumRangeCm = 8f))
        assertTrue(CallProximityPolicy.isNearDistance(distanceCm = 0f, maximumRangeCm = 1f))
        assertFalse(CallProximityPolicy.isNearDistance(distanceCm = 1f, maximumRangeCm = 1f))
    }

    @Test
    fun mergeSipAndDeviceCallLogs_deduplicatesTaggedDeviceSipLogsAndPreservesSimLogs() {
        val baseTime = 1_750_000_000_000L
        val roomSip = CallLogEntity(
            id = 42L,
            number = "01712345678",
            displayName = "Alice",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 95,
            statusLabel = "Outgoing",
            timestampMillis = baseTime,
            accountSlot = 1
        )
        val mirroredDeviceSip = CallLogEntity(
            id = -1_000_101L,
            number = "+8801712345678",
            displayName = "Alice",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 95,
            statusLabel = "Outgoing",
            timestampMillis = baseTime + 2_000L,
            accountSlot = 1,
            cdrUuid = "${TelecomHelper.DEVICE_SIP_LOG_MARKER_PREFIX}1"
        )
        val untrackedDeviceSip = CallLogEntity(
            id = -1_000_102L,
            number = "01811112222",
            displayName = "Bob",
            direction = CallDirection.INCOMING.name,
            durationSeconds = 40,
            statusLabel = "Incoming",
            timestampMillis = baseTime - 60_000L,
            accountSlot = 2,
            cdrUuid = "${TelecomHelper.DEVICE_SIP_LOG_MARKER_PREFIX}2"
        )
        val realSimLog = CallLogEntity(
            id = -1_000_103L,
            number = "01933334444",
            displayName = "Carrier",
            direction = CallDirection.INCOMING.name,
            durationSeconds = 120,
            statusLabel = "Incoming",
            timestampMillis = baseTime + 30_000L,
            accountSlot = 1,
            cdrUuid = null
        )

        val merged = DialerRepository.mergeSipAndDeviceCallLogs(
            sipLogs = listOf(roomSip),
            deviceLogs = listOf(mirroredDeviceSip, untrackedDeviceSip, realSimLog)
        )
        assertEquals(listOf(-1_000_103L, 42L, -1_000_102L), merged.map { it.id })

        // Usage stats classifier treats tagged device SIP copies as SIP, not SIM
        assertFalse(CallUsageStatsCalculator.isSimCallLog(roomSip))
        assertFalse(CallUsageStatsCalculator.isSimCallLog(mirroredDeviceSip))
        assertFalse(CallUsageStatsCalculator.isSimCallLog(untrackedDeviceSip))
        assertTrue(CallUsageStatsCalculator.isSimCallLog(realSimLog))
        assertEquals(2, TelecomHelper.parseTaggedDeviceSipSlot("${TelecomHelper.CLROS_SIP_ACCOUNT_ID_PREFIX}2"))
        assertNull(TelecomHelper.parseTaggedDeviceSipSlot("sim_slot_1"))
    }

    @Test
    fun pairNotesWithLogs_matchesExactIdFirstAndFallsBackWithoutDoublePairing() {
        val baseTime = 1_750_000_000_000L
        val sipLog = CallLogEntity(
            id = 10L,
            number = "01712345678",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 60,
            statusLabel = "Outgoing",
            timestampMillis = baseTime
        )
        val simLogSameNumberLater = CallLogEntity(
            id = -1_000_500L,
            number = "+8801712345678",
            direction = CallDirection.INCOMING.name,
            durationSeconds = 300,
            statusLabel = "Incoming",
            timestampMillis = baseTime + 600_000L
        )
        val exactNote = CallNoteEntity(
            id = 1L,
            callLogId = 10L,
            number = "01712345678",
            noteText = "Exact SIP note",
            callTimestampMillis = baseTime
        )
        val simNoteWrittenMidCall = CallNoteEntity(
            id = 2L,
            callLogId = null,
            number = "01712345678",
            noteText = "During SIM call",
            callTimestampMillis = baseTime + 720_000L
        )
        val blankNote = CallNoteEntity(
            id = 3L,
            callLogId = -1_000_500L,
            number = "01712345678",
            noteText = "   ",
            callTimestampMillis = baseTime + 600_000L
        )

        val paired = DialerRepository.pairNotesWithLogs(
            logs = listOf(simLogSameNumberLater, sipLog),
            notes = listOf(exactNote, simNoteWrittenMidCall, blankNote)
        )
        assertEquals(2, paired.size)
        assertEquals(1L, paired[10L]?.id)
        assertEquals(2L, paired[-1_000_500L]?.id)
    }

    @Test
    fun scheduledCallReminderManager_computesChosenOffsetsPlusExactTimeAndSkipsPast() {
        val now = 1_800_000_000_000L
        val futureCall = ScheduledCallEntity(
            id = 5L,
            number = "01712345678",
            displayName = "Client",
            note = "Project follow-up",
            scheduledAtMillis = now + 20 * 60_000L, // 20 min from now
            reminderOffsetsCsv = "60,30,10,5"
        )
        val triggers = ScheduledCallReminderManager.computeTriggerTimestamps(futureCall, nowMillis = now)
        // 60m and 30m are in the past; 10m, 5m, and 0m (exact time) remain in descending offset order
        assertEquals(listOf(10, 5, 0), triggers.map { it.first })
        assertEquals(now + 10 * 60_000L, triggers[0].second)
        assertEquals(now + 15 * 60_000L, triggers[1].second)
        assertEquals(now + 20 * 60_000L, triggers[2].second)

        val completedCall = futureCall.copy(isCompleted = true)
        assertTrue(ScheduledCallReminderManager.computeTriggerTimestamps(completedCall, nowMillis = now).isEmpty())
    }

    @Test
    fun pairNotesWithLogs_backToBackCalls_pairsStrictlyWithExactCallAndNeverStealsFromEarlierCall() {
        val baseTime = 1_750_000_000_000L // e.g., 9:33:00
        val firstCall = CallLogEntity(
            id = -1_000_001L,
            number = "542544243",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 17,
            statusLabel = "Outgoing",
            timestampMillis = baseTime
        )
        val secondCall = CallLogEntity(
            id = -1_000_002L,
            number = "542544243",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 2,
            statusLabel = "Outgoing",
            timestampMillis = baseTime + 25_000L
        )
        val thirdCall = CallLogEntity(
            id = -1_000_003L,
            number = "542544243",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 3,
            statusLabel = "Outgoing",
            timestampMillis = baseTime + 45_000L
        )
        val fourthCallTwoMinLater = CallLogEntity(
            id = -1_000_004L,
            number = "542544243",
            direction = CallDirection.OUTGOING.name,
            durationSeconds = 9,
            statusLabel = "Outgoing",
            timestampMillis = baseTime + 120_000L // 9:35:00
        )

        // Single note recorded during the first call (9:33:00)
        val noteOnFirstCall = CallNoteEntity(
            id = 99L,
            callLogId = null,
            number = "542544243",
            noteText = "Note on first call",
            callTimestampMillis = baseTime + 1_000L
        )

        val pairedFirst = DialerRepository.pairNotesWithLogs(
            logs = listOf(fourthCallTwoMinLater, thirdCall, secondCall, firstCall),
            notes = listOf(noteOnFirstCall)
        )
        assertEquals(1, pairedFirst.size)
        assertEquals(99L, pairedFirst[firstCall.id]?.id)
        assertNull(pairedFirst[secondCall.id])
        assertNull(pairedFirst[thirdCall.id])
        assertNull(pairedFirst[fourthCallTwoMinLater.id])

        // Single note recorded during the 3rd call (9:33:45) must NEVER jump to 9:35:00 call
        val noteOnThirdCall = CallNoteEntity(
            id = 100L,
            callLogId = null,
            number = "542544243",
            noteText = "Note on third call",
            callTimestampMillis = baseTime + 45_200L
        )
        val pairedThird = DialerRepository.pairNotesWithLogs(
            logs = listOf(fourthCallTwoMinLater, thirdCall, secondCall, firstCall),
            notes = listOf(noteOnThirdCall)
        )
        assertEquals(1, pairedThird.size)
        assertEquals(100L, pairedThird[thirdCall.id]?.id)
        assertNull(pairedThird[fourthCallTwoMinLater.id])
    }

    @Test
    fun appUpdatePolicy_filtersStableTagsComparesVersionsAndValidatesGitHubHosts() {
        // Stable tags only; beta & WithAccessability remain undetectable
        assertTrue(AppUpdatePolicy.isStableVersionTag("v1.2.0"))
        assertTrue(AppUpdatePolicy.isStableVersionTag("1.2.9"))
        assertTrue(AppUpdatePolicy.isStableVersionTag("1.2.9.3"))
        assertTrue(AppUpdatePolicy.isStableVersionTag("1.1.9.2"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.0-beta1"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.0beta"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("1.2.9beta"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("1.2.9WithAccessability"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.9WithAccessability"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("1.2.9.3WithAccessability"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.9.3WithAccessability"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("1.1.8.8a8"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.1-rc1"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("v1.2.3beta"))
        assertFalse(AppUpdatePolicy.isStableVersionTag("1.2.3beta"))
        assertFalse(AppUpdatePolicy.isStableVersionTag(""))

        // Multi-segment version comparisons
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.2.0", "1.1.9.2"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.0.1", "1.2.0"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.0", "1.2.0beta"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.3", "1.2.3beta"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.9.3", "1.2.9beta"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.9.3", "1.2.9.3WithAccessability"))
        assertFalse(AppUpdatePolicy.isNewerVersion("1.2.1", "1.2.3beta"))
        assertFalse(AppUpdatePolicy.isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(AppUpdatePolicy.isNewerVersion("1.1.9.2", "1.2.0"))

        // Strict HTTPS GitHub host allowlist
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl("https://api.github.com/repos/mdsfahim/clros-sip/releases/latest"))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl("https://github.com/mdsfahim/clros-sip/releases/download/v1.2.0/app.apk"))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl("https://release-assets.githubusercontent.com/foo.apk"))
        assertFalse(AppUpdatePolicy.isAllowedGitHubUrl("http://github.com/mdsfahim/clros-sip/releases/download/v1.2.0/app.apk"))
        assertFalse(AppUpdatePolicy.isAllowedGitHubUrl("https://evil.example.com/github.com/app.apk"))
        assertFalse(AppUpdatePolicy.isAllowedGitHubUrl("https://github.com.evil.com/app.apk"))

        // Filename sanitization against path traversal
        assertEquals(
            "CLros-Phone-v1.2.0-arm64-v8a-release.apk",
            AppUpdatePolicy.sanitizeApkFileName(
                rawName = "../../CLros-Phone-v1.2.0-arm64-v8a-release.apk",
                fallbackVersion = "1.2.0",
                variant = InstalledApkVariant.ARM64_V8A
            )
        )
        assertEquals(
            "CLros-Phone-v1.2.0-universal-release.apk",
            AppUpdatePolicy.sanitizeApkFileName(
                rawName = "not_an_apk.txt",
                fallbackVersion = "1.2.0",
                variant = InstalledApkVariant.UNIVERSAL
            )
        )

        // SHA-256 parsing
        val expectedHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
        assertEquals(
            expectedHash,
            AppUpdatePolicy.parseSha256Text("$expectedHash  CLros-Phone-v1.2.0-arm64-v8a-release.apk\n")
        )
        assertNull(AppUpdatePolicy.parseSha256Text("invalid checksum"))

        // Release highlights extraction keeps concise headlines only and trims download tables
        val notes = AppUpdatePolicy.formatReleaseHighlights(
            """
            ### Highlights
            - **In-App Updater:** Automatic GitHub release checks.
            - **Verified Downloads:** SHA-256 verification.

            ### Downloads
            | Variant | APK |
            | --- | --- |
            """.trimIndent()
        )
        assertEquals("• In-App Updater\n• Verified Downloads", notes)
        assertFalse(notes.contains("Automatic GitHub release checks"))
        assertFalse(notes.contains("| Variant"))
    }

    @Test
    fun installedApkVariantDetector_classifies64Bit32BitAndUniversalApksAccurately() {
        assertEquals(
            InstalledApkVariant.ARM64_V8A,
            InstalledApkVariantDetector.classifyFromZipEntries(
                libEntryNames = listOf("lib/arm64-v8a/liblinphone.so", "lib/arm64-v8a/libmsbcg729.so"),
                fallbackSupportedAbis = arrayOf("arm64-v8a", "armeabi-v7a"),
                is64BitProcess = true
            )
        )
        assertEquals(
            InstalledApkVariant.ARMEABI_V7A,
            InstalledApkVariantDetector.classifyFromZipEntries(
                libEntryNames = listOf("lib/armeabi-v7a/liblinphone.so"),
                fallbackSupportedAbis = arrayOf("arm64-v8a", "armeabi-v7a"),
                is64BitProcess = false
            )
        )
        assertEquals(
            InstalledApkVariant.UNIVERSAL,
            InstalledApkVariantDetector.classifyFromZipEntries(
                libEntryNames = listOf("lib/arm64-v8a/liblinphone.so", "lib/armeabi-v7a/liblinphone.so"),
                fallbackSupportedAbis = arrayOf("arm64-v8a", "armeabi-v7a"),
                is64BitProcess = true
            )
        )
        // Fallback when no native libs are present
        assertEquals(
            InstalledApkVariant.ARMEABI_V7A,
            InstalledApkVariantDetector.classifyFromZipEntries(
                libEntryNames = emptyList(),
                fallbackSupportedAbis = arrayOf("armeabi-v7a"),
                is64BitProcess = false
            )
        )
    }

    @Test
    fun callOverlayController_showsDynamicCallingAndRingingStatusInsteadOfZeroTimerOnUnansweredCalls() {
        val dialingCall = CallUiState(
            phase = CallPhase.OUTGOING_CALLING,
            displayName = "Alice",
            remoteNumber = "01712345678",
            isIncoming = false,
            isSimCall = false,
            accountSlot = 1,
            durationSeconds = 0,
            statusDetail = "Calling…"
        )
        val ringingCall = dialingCall.copy(statusDetail = "Ringing…")
        val connectedCall = dialingCall.copy(phase = CallPhase.CONNECTED, durationSeconds = 5, isRecording = true)
        val heldCall = dialingCall.copy(phase = CallPhase.ON_HOLD, durationSeconds = 42, isOnHold = true)

        // Avatar Pill primary status (never shows 00:00 while unanswered)
        assertEquals("Calling…", CallOverlayController.formatOverlayPrimaryStatus(dialingCall, includeRecordingSuffix = true))
        assertEquals("Ringing…", CallOverlayController.formatOverlayPrimaryStatus(ringingCall, includeRecordingSuffix = true))
        assertEquals("00:05 • REC", CallOverlayController.formatOverlayPrimaryStatus(connectedCall, includeRecordingSuffix = true))
        assertEquals("Hold 00:42", CallOverlayController.formatOverlayPrimaryStatus(heldCall, includeRecordingSuffix = true))

        // Neo Brutalist subtitle
        assertEquals("CALLING · SIP1", CallOverlayController.formatNeoBrutalistSubtitle(dialingCall))
        assertEquals("RINGING · SIP1", CallOverlayController.formatNeoBrutalistSubtitle(ringingCall))
        assertEquals("00:05 · SIP1", CallOverlayController.formatNeoBrutalistSubtitle(connectedCall))
        assertEquals("HOLD 00:42 · SIP1", CallOverlayController.formatNeoBrutalistSubtitle(heldCall))

        // Terminal CLI prompt
        assertEquals("outgoing_call.sh • SIP1" to "calling ", CallOverlayController.formatTerminalPromptAction(dialingCall))
        assertEquals("outgoing_call.sh • SIP1" to "ringing ", CallOverlayController.formatTerminalPromptAction(ringingCall))
        assertEquals("active_call.sh • SIP1" to "active 00:05 ", CallOverlayController.formatTerminalPromptAction(connectedCall))
        assertEquals("active_call.sh • SIP1" to "hold 00:42 ", CallOverlayController.formatTerminalPromptAction(heldCall))

        // Shared 5 styles (Classic Pill, Clean Card, Ticket Stub, Bento Grid, Split Bar)
        assertEquals("Calling… • Grameenphone • BD", CallOverlayController.formatMetaSubtitle(dialingCall))
        assertEquals("Ringing… • Grameenphone • BD", CallOverlayController.formatMetaSubtitle(ringingCall))
    }

    @Test
    fun bdSimOperator_dualModeCapabilitiesAndCheckMethodResolution() {
        // Active dual-mode carriers default to Offline USSD and resolve Online APIs cleanly
        listOf(
            Triple(BdSimOperator.GRAMEENPHONE, SimBalanceCheckMethod.GP_API, "MyGP"),
            Triple(BdSimOperator.TELETALK, SimBalanceCheckMethod.TELETALK_API, "MyTeletalk")
        ).forEach { (op, expectedOnline, expectedLabel) ->
            assertTrue("${op.name} must support dual mode", op.supportsDualMode)
            assertTrue("${op.name} must show mode toggle row", op.showsModeToggleRow)
            assertTrue("${op.name} must support offline USSD", op.supportsOfflineUssd)
            assertTrue("${op.name} must support online API", op.supportsOnlineApi)
            assertEquals(SimBalanceMode.OFFLINE_USSD, op.defaultBalanceMode)
            assertEquals(expectedLabel, op.onlineProviderLabel)
            assertEquals(SimBalanceCheckMethod.USSD, op.resolveCheckMethod(null))
            assertEquals(SimBalanceCheckMethod.USSD, op.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
            assertEquals(expectedOnline, op.resolveCheckMethod(SimBalanceMode.ONLINE_API))
        }

        // Robi keeps USSD (*222#) active while MyRobi online login is parked/unavailable
        assertTrue(BdSimOperator.ROBI.supportsOfflineUssd)
        assertTrue(BdSimOperator.ROBI.showsModeToggleRow)
        assertFalse(BdSimOperator.ROBI.isOnlineLoginAvailable)
        assertFalse(BdSimOperator.ROBI.supportsOnlineApi)
        assertFalse(BdSimOperator.ROBI.supportsDualMode)
        assertEquals("MyRobi", BdSimOperator.ROBI.onlineProviderLabel)
        assertEquals(SimBalanceMode.OFFLINE_USSD, BdSimOperator.ROBI.effectiveMode(SimBalanceMode.ONLINE_API))
        assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.ROBI.resolveCheckMethod(SimBalanceMode.ONLINE_API))

        // Banglalink supports dual-mode (*124# Accessibility + MyBL Online, defaulting to Online) in Beta,
        // and stays Online-only (MyBL) in Standard builds.
        if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            assertTrue(BdSimOperator.BANGLALINK.supportsDualMode)
            assertTrue(BdSimOperator.BANGLALINK.showsModeToggleRow)
            assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.BANGLALINK.defaultBalanceMode)
            assertEquals(SimBalanceMode.OFFLINE_USSD, BdSimOperator.BANGLALINK.effectiveMode(SimBalanceMode.OFFLINE_USSD))
            assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.BANGLALINK.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
            assertEquals(SimBalanceCheckMethod.MYBL_API, BdSimOperator.BANGLALINK.resolveCheckMethod(null))
        } else {
            assertFalse(BdSimOperator.BANGLALINK.supportsDualMode)
            assertFalse(BdSimOperator.BANGLALINK.showsModeToggleRow)
            assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.BANGLALINK.effectiveMode(SimBalanceMode.OFFLINE_USSD))
            assertEquals(SimBalanceCheckMethod.MYBL_API, BdSimOperator.BANGLALINK.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
        }

        // Airtel supports dual-mode (Cirkle Online + manual *1# USSD) in both builds:
        // Accessibility defaults to Offline USSD; Standard defaults to Online Cirkle with zero Accessibility.
        assertFalse(BdSimOperator.AIRTEL.isUnderDevelopment)
        assertTrue(BdSimOperator.AIRTEL.supportsOfflineUssd)
        assertTrue(BdSimOperator.AIRTEL.isOnlineLoginAvailable)
        assertTrue(BdSimOperator.AIRTEL.supportsOnlineApi)
        assertTrue(BdSimOperator.AIRTEL.supportsDualMode)
        assertTrue(BdSimOperator.AIRTEL.showsModeToggleRow)
        assertEquals("*1#", BdSimOperator.AIRTEL.balanceUssd)
        assertEquals(SimBalanceCheckMethod.USSD, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD))
        assertEquals(SimBalanceCheckMethod.CIRKLE_API, BdSimOperator.AIRTEL.resolveCheckMethod(SimBalanceMode.ONLINE_API))
        assertFalse(SimBalancePolicy.canBatchAutoRefresh(BdSimOperator.AIRTEL, SimBalanceMode.OFFLINE_USSD))
        if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            assertTrue(BdSimOperator.AIRTEL.requiresInteractiveUssdAccessibility)
            assertEquals(SimBalanceMode.OFFLINE_USSD, BdSimOperator.AIRTEL.defaultBalanceMode)
            assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.AIRTEL.effectiveMode(SimBalanceMode.ONLINE_API))
            assertEquals(
                "Offline (USSD *1#)",
                SimBalanceUiState(
                    storageKey = "sub_1",
                    slotIndex = 2,
                    subscriptionId = 1,
                    carrierLabel = "Airtel",
                    operator = BdSimOperator.AIRTEL
                ).activeModeLabel
            )
        } else {
            assertFalse(BdSimOperator.AIRTEL.requiresInteractiveUssdAccessibility)
            assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.AIRTEL.defaultBalanceMode)
            assertEquals(SimBalanceMode.OFFLINE_USSD, BdSimOperator.AIRTEL.effectiveMode(SimBalanceMode.OFFLINE_USSD))
            assertEquals(
                "Online (Cirkle)",
                SimBalanceUiState(
                    storageKey = "sub_1",
                    slotIndex = 2,
                    subscriptionId = 1,
                    carrierLabel = "Airtel",
                    operator = BdSimOperator.AIRTEL
                ).activeModeLabel
            )
        }

        assertFalse(BdSimOperator.UNSUPPORTED.supportsDualMode)
        assertEquals(SimBalanceCheckMethod.NONE, BdSimOperator.UNSUPPORTED.resolveCheckMethod(SimBalanceMode.ONLINE_API))
    }

    @Test
    fun simBalancePolicy_respectsDualModeOnlineSignInForPostCallRefresh() {
        val now = 1_000_000L
        // Offline USSD does not require online sign-in (including Robi USSD-only)
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.ROBI,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = false,
                balanceMode = SimBalanceMode.OFFLINE_USSD
            )
        )
        // Even if a legacy ONLINE_API preference was stored for Robi, it resolves to USSD cleanly
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.ROBI,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = false,
                balanceMode = SimBalanceMode.ONLINE_API
            )
        )
        // Active online mode (e.g. MyGP) requires sign-in
        assertFalse(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.GRAMEENPHONE,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = false,
                balanceMode = SimBalanceMode.ONLINE_API
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.GRAMEENPHONE,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true,
                balanceMode = SimBalanceMode.ONLINE_API
            )
        )
        assertTrue(
            SimBalancePolicy.canAutoRefreshPostCall(
                enabled = true,
                operator = BdSimOperator.TELETALK,
                lastAutoRefreshMillis = 0L,
                nowMillis = now,
                hasActiveCall = false,
                isSignedInForApi = true,
                balanceMode = SimBalanceMode.ONLINE_API
            )
        )
    }

    @Test
    fun carrierApiClients_enforceStrictHttpsDomainAllowlists() {
        // Robi
        assertTrue(RobiApiClient.isTrustedRobiUrl("https://www.robi.com.bd/en/dashboard"))
        assertTrue(RobiApiClient.isTrustedRobiUrl("https://robi.com.bd/en"))
        assertFalse(RobiApiClient.isTrustedRobiUrl("http://www.robi.com.bd/en"))
        assertFalse(RobiApiClient.isTrustedRobiUrl("https://robi.com.bd.evil.example/en"))

        // Grameenphone
        assertTrue(GpApiClient.isTrustedGpUrl("https://webloginda.grameenphone.com/backend/api/v1/otp"))
        assertTrue(GpApiClient.isTrustedGpUrl("https://bkshopthc.grameenphone.com/api/v1/customer/account"))
        assertTrue(GpApiClient.isTrustedGpUrl("https://www.grameenphone.com/dashboard"))
        assertFalse(GpApiClient.isTrustedGpUrl("http://www.grameenphone.com/dashboard"))
        assertFalse(GpApiClient.isTrustedGpUrl("https://grameenphone.com.evil.example/dashboard"))

        // Teletalk
        assertTrue(TeletalkApiClient.isTrustedTeletalkUrl("https://teletalk.com.bd/en/e-selfcare"))
        assertTrue(TeletalkApiClient.isTrustedTeletalkUrl("https://www.teletalk.com.bd/en/login"))
        assertFalse(TeletalkApiClient.isTrustedTeletalkUrl("http://teletalk.com.bd/en/login"))
        assertFalse(TeletalkApiClient.isTrustedTeletalkUrl("https://teletalk.com.bd.attacker.example/en/login"))
    }

    @Test
    fun teletalkHtmlParser_extractsFormAndParsesDashboard() {
        assertEquals("01511223344", TeletalkHtmlParser.normalizeMsisdn("+8801511223344"))
        assertEquals("01511-223344", TeletalkHtmlParser.formatMsisdnDisplay("01511223344"))
        assertEquals("1.50 GB", TeletalkHtmlParser.toGigabytes("1536 MB"))
        assertEquals("31 Dec 2026, 23:59:00", TeletalkHtmlParser.formatValidity("20261231235900"))

        val loginHtml = """
            <html><body>
              <form id="login-form" action="/en/login" method="post">
                <input type="hidden" name="_token" value="csrf_abc123" />
                <input type="hidden" name="_handler" value="onHandleLogin" />
              </form>
            </body></html>
        """.trimIndent()
        val form = TeletalkHtmlParser.extractLoginForm(loginHtml, "https://teletalk.com.bd/en/login")
        assertNotNull(form)
        assertEquals("https://teletalk.com.bd/en/login", form!!.actionUrl)
        assertEquals("csrf_abc123", form.inputs["_token"])

        val dashHtml = """
            <html><body>
              <div class="topusersecton"><h3 class="m-b-0">Fahim Rahman</h3></div>
              <div id="balance-main">
                <h3 id="user-balance" class="m-b-0 font-light">84.50 TK</h3>
                <h3 class="m-b-0 font-light">20261231235900</h3>
              </div>
              <div id="balance-internet">
                <h5 class="m-b-0 font-light">10 GB Monthly</h5>
                <h5 class="m-b-0 font-light">2048 MB</h5>
                <h5 class="m-b-0 font-light">20261215120000</h5>
              </div>
            </body></html>
        """.trimIndent()
        val summary = TeletalkHtmlParser.parseDashboard(dashHtml, fetchedAtMs = 1234L)
        assertEquals("Fahim Rahman", summary.subscriberName)
        assertEquals("84.50 TK", summary.mainBalance)
        assertEquals("84.50", summary.plainMainBalanceAmount)
        assertEquals("31 Dec 2026, 23:59:00", summary.mainValidTill)
        assertEquals("10 GB Monthly", summary.dataPackage)
        assertEquals("2.00 GB", summary.remainingData)
        assertEquals("15 Dec 2026, 12:00:00", summary.dataValidTill)
    }

    @Test
    fun callConferencePolicy_enforcesSimSipSeparationDuplicateAndLimitGuardrails() {
        // 1. Strictly blocks SIM + SIP mixed conference
        val mixBlocked = CallConferencePolicy.validateAddCall(
            isSimCall = true,
            hasOtherTransportActive = true,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("01711000001"),
            targetNumber = "01711000002"
        )
        assertTrue(mixBlocked is ConferenceActionCheck.Blocked)
        assertTrue((mixBlocked as ConferenceActionCheck.Blocked).reason.contains("SIM and SIP"))

        // 2. Blocks blank/invalid numbers
        assertTrue(
            CallConferencePolicy.validateAddCall(
                isSimCall = false,
                hasOtherTransportActive = false,
                currentPhase = CallPhase.CONNECTED,
                hasIncomingWaitingCall = false,
                existingParticipantNumbers = listOf("09647111111"),
                targetNumber = "   "
            ) is ConferenceActionCheck.Blocked
        )

        // 3. Blocks while dialing or incoming waiting
        assertTrue(
            CallConferencePolicy.validateAddCall(
                isSimCall = true,
                hasOtherTransportActive = false,
                currentPhase = CallPhase.OUTGOING_CALLING,
                hasIncomingWaitingCall = false,
                existingParticipantNumbers = listOf("01711000001"),
                targetNumber = "01711000002"
            ) is ConferenceActionCheck.Blocked
        )
        assertTrue(
            CallConferencePolicy.validateAddCall(
                isSimCall = false,
                hasOtherTransportActive = false,
                currentPhase = CallPhase.CONNECTED,
                hasIncomingWaitingCall = true,
                existingParticipantNumbers = listOf("01711000001"),
                targetNumber = "01711000002"
            ) is ConferenceActionCheck.Blocked
        )

        // 4. Blocks duplicate caller even with +880 vs 017 formatting or sip: URI prefix
        val dupSim = CallConferencePolicy.validateAddCall(
            isSimCall = true,
            hasOtherTransportActive = false,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("+8801711223344"),
            targetNumber = "01711223344"
        )
        assertTrue(dupSim is ConferenceActionCheck.Blocked)
        val dupSip = CallConferencePolicy.validateAddCall(
            isSimCall = false,
            hasOtherTransportActive = false,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("09647000111"),
            targetNumber = "sip:09647000111@sip.example.com"
        )
        assertTrue(dupSip is ConferenceActionCheck.Blocked)

        // 5. Enforces max 5 SIM participants and max 6 SIP participants
        val simFull = CallConferencePolicy.validateAddCall(
            isSimCall = true,
            hasOtherTransportActive = false,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("01711000001", "01711000002", "01711000003", "01711000004", "01711000005"),
            targetNumber = "01711000006"
        )
        assertTrue(simFull is ConferenceActionCheck.Blocked)

        val sipAtFiveStillAllowed = CallConferencePolicy.validateAddCall(
            isSimCall = false,
            hasOtherTransportActive = false,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("01711000001", "01711000002", "01711000003", "01711000004", "01711000005"),
            targetNumber = "01711000006"
        )
        assertEquals(ConferenceActionCheck.Allowed, sipAtFiveStillAllowed)

        val sipFull = CallConferencePolicy.validateAddCall(
            isSimCall = false,
            hasOtherTransportActive = false,
            currentPhase = CallPhase.CONNECTED,
            hasIncomingWaitingCall = false,
            existingParticipantNumbers = listOf("01711000001", "01711000002", "01711000003", "01711000004", "01711000005", "01711000006"),
            targetNumber = "01711000007"
        )
        assertTrue(sipFull is ConferenceActionCheck.Blocked)
    }

    @Test
    fun callConferencePolicy_validatesMergeSwapSeparateAndBuildsSummary() {
        // Merge needs >=2 answered legs and carrier support on SIM
        assertTrue(
            CallConferencePolicy.validateMergeCalls(
                isSimCall = true,
                totalCallLegs = 1,
                hasUnansweredSecondaryCall = false,
                carrierSupportsMerge = true
            ) is ConferenceActionCheck.Blocked
        )
        assertTrue(
            CallConferencePolicy.validateMergeCalls(
                isSimCall = false,
                totalCallLegs = 2,
                hasUnansweredSecondaryCall = true,
                carrierSupportsMerge = true
            ) is ConferenceActionCheck.Blocked
        )
        val carrierUnsupported = CallConferencePolicy.validateMergeCalls(
            isSimCall = true,
            totalCallLegs = 2,
            hasUnansweredSecondaryCall = false,
            carrierSupportsMerge = false
        )
        assertTrue(carrierUnsupported is ConferenceActionCheck.Blocked)
        assertTrue((carrierUnsupported as ConferenceActionCheck.Blocked).reason.contains("carrier"))

        // SIP local conference succeeds even if carrierSupportsMerge is false
        assertEquals(
            ConferenceActionCheck.Allowed,
            CallConferencePolicy.validateMergeCalls(
                isSimCall = false,
                totalCallLegs = 2,
                hasUnansweredSecondaryCall = false,
                carrierSupportsMerge = false
            )
        )

        // Swap validation
        assertTrue(CallConferencePolicy.validateSwapCalls(hasSecondaryCall = false, isSecondaryRingingOrDialing = false) is ConferenceActionCheck.Blocked)
        assertTrue(CallConferencePolicy.validateSwapCalls(hasSecondaryCall = true, isSecondaryRingingOrDialing = true) is ConferenceActionCheck.Blocked)
        assertEquals(ConferenceActionCheck.Allowed, CallConferencePolicy.validateSwapCalls(hasSecondaryCall = true, isSecondaryRingingOrDialing = false))

        // Separate validation
        assertTrue(CallConferencePolicy.validateSeparateParticipant(isSimCall = true, participantFound = false, canSeparate = false) is ConferenceActionCheck.Blocked)
        assertTrue(CallConferencePolicy.validateSeparateParticipant(isSimCall = true, participantFound = true, canSeparate = false) is ConferenceActionCheck.Blocked)
        assertEquals(ConferenceActionCheck.Allowed, CallConferencePolicy.validateSeparateParticipant(isSimCall = false, participantFound = true, canSeparate = true))

        // CallConferenceState summary names
        val confState = CallConferenceState(
            isConferenceActive = true,
            participants = listOf(
                ConferenceParticipant(id = "p1", number = "01711000001", displayName = "Rahim", isInConference = true, canSeparate = true),
                ConferenceParticipant(id = "p2", number = "01711000002", displayName = "", isInConference = true, canSeparate = true)
            )
        )
        assertEquals(2, confState.participantCount)
        assertEquals("Rahim, 01711000002", confState.summaryNames)
    }

    @Test
    fun appUpdatePolicy_nonApiWebParsersAndChangelogHighlights() {
        // Host allowlist permits raw.githubusercontent.com for CHANGELOG.md and blocks untrusted hosts
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl(AppUpdatePolicy.LATEST_RELEASE_WEB_URL))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl(AppUpdatePolicy.RELEASES_ATOM_URL))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl(AppUpdatePolicy.rawChangelogUrl("v1.2.8")))
        assertTrue(AppUpdatePolicy.isAllowedGitHubUrl(AppUpdatePolicy.expandedAssetsUrl("v1.2.8")))
        assertFalse(AppUpdatePolicy.isAllowedGitHubUrl("https://evil.example.com/mdsfahim/clros-sip/releases/tag/v1.2.8"))

        // Redirect Location tag extraction
        assertEquals(
            "v1.2.8",
            AppUpdatePolicy.extractTagFromReleaseRedirectUrl(
                "https://github.com/mdsfahim/clros-sip/releases/tag/v1.2.8"
            )
        )
        assertEquals(
            "1.2.8",
            AppUpdatePolicy.extractTagFromReleaseRedirectUrl(
                "/mdsfahim/clros-sip/releases/tag/1.2.8?from=latest"
            )
        )
        assertNull(
            AppUpdatePolicy.extractTagFromReleaseRedirectUrl(
                "https://untrusted.example.com/mdsfahim/clros-sip/releases/tag/v1.2.8"
            )
        )

        // Atom feed newest stable tag selection ignores beta/rc pre-releases
        val atomXml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry><link rel="alternate" href="https://github.com/mdsfahim/clros-sip/releases/tag/v1.2.9-beta1"/></entry>
              <entry><link rel="alternate" href="https://github.com/mdsfahim/clros-sip/releases/tag/v1.2.8"/></entry>
              <entry><link rel="alternate" href="https://github.com/mdsfahim/clros-sip/releases/tag/v1.2.7.4"/></entry>
            </feed>
        """.trimIndent()
        assertEquals("v1.2.8", AppUpdatePolicy.extractNewestStableTagFromAtom(atomXml))

        // Expanded assets HTML parsing matches exact ABI APK and its .sha256
        val expandedHtml = """
            <ul>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.8/CLros-Phone-v1.2.8-arm64-v8a-release.apk">arm64</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.8/sha256-CLros-Phone-v1.2.8-arm64-v8a-release.apk.sha256">sha64</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.8/CLros-Phone-v1.2.8-universal-release.apk">uni</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.8/sha256-CLros-Phone-v1.2.8-universal-release.apk.sha256">shauni</a></li>
            </ul>
        """.trimIndent()
        val parsedArm64 = AppUpdatePolicy.parseExpandedAssetsHtml(
            html = expandedHtml,
            tagName = "v1.2.8",
            installedVariant = InstalledApkVariant.ARM64_V8A
        )
        assertNotNull(parsedArm64)
        assertEquals("CLros-Phone-v1.2.8-arm64-v8a-release.apk", parsedArm64!!.apkAssetName)
        assertEquals(
            "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.8/CLros-Phone-v1.2.8-arm64-v8a-release.apk",
            parsedArm64.apkDownloadUrl
        )
        assertEquals(
            "https://github.com/mdsfahim/clros-sip/releases/download/v1.2.8/sha256-CLros-Phone-v1.2.8-arm64-v8a-release.apk.sha256",
            parsedArm64.sha256AssetUrl
        )

        // CHANGELOG.md section extraction returns only the requested version's highlights
        val changelog = """
            # Changelog

            ## [1.2.8]

            ### Highlights
            - **Rate-Limit-Free App Update Checker:** Checks public non-API endpoints first.
            - **Airtel (Cirkle) Unavailable:** Marked unavailable in Balance screens.

            ## [1.2.7.4]

            ### Highlights
            - **Old Item:** Should not leak into 1.2.8 highlights.
        """.trimIndent()
        val notes = AppUpdatePolicy.extractChangelogSection(changelog, "1.2.8")
        assertEquals("• Rate-Limit-Free App Update Checker\n• Airtel (Cirkle) Unavailable", notes)
        assertFalse(notes.contains("Checks public non-API endpoints first"))
        assertFalse(notes.contains("Old Item"))

        // Content-Range header total byte parser
        assertEquals(18_432_112L, AppUpdatePolicy.parseContentRangeTotalBytes("bytes 0-0/18432112"))
        assertEquals(0L, AppUpdatePolicy.parseContentRangeTotalBytes(null))

        // Deterministic candidate APK filenames for zero-API HEAD fallback
        assertEquals(
            listOf("CLros-Phone-v1.2.8-arm64-v8a-release.apk"),
            AppUpdatePolicy.candidateApkAssetNames("v1.2.8", InstalledApkVariant.ARM64_V8A)
        )
        assertEquals(
            listOf(
                "CLros-Phone-v1.2.8-universal-release.apk",
                "CLros-Phone-1.2.8-universal-release.apk"
            ),
            AppUpdatePolicy.candidateApkAssetNames("1.2.8", InstalledApkVariant.UNIVERSAL)
        )
    }

    @Test
    fun appUpdatePolicy_accessibilityTrackAndHeadlineNotesAnd6ApkSelection() {
        // Accessibility track version comparison avoids update loops on matching release tags
        assertFalse(AppUpdatePolicy.isNewerVersion("1.2.10.2", "1.2.10.2WithAccessability", isAccessibilityBuild = true))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.10.2", "1.2.10betaWithAccessability", isAccessibilityBuild = true))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.10.3", "1.2.10.2WithAccessability", isAccessibilityBuild = true))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.2.10", "1.2.10betaWithAccessability", isAccessibilityBuild = true))

        // Headline extraction handles colons, times, URLs, and plain bullets cleanly
        val extracted = AppUpdatePolicy.formatReleaseHighlights(
            """
            ### Highlights
            - **Encrypted Backup & Restore in Settings:** Added password-protected .backup archives.
            - **10:30 Retry Window:** Adjusted timing without losing 10:30 text.
            - **Faster https://github.com Checks:** Uses non-API feeds first.
            - Carrier balance improvements
            """.trimIndent()
        )
        assertEquals(
            listOf(
                "• Encrypted Backup & Restore in Settings",
                "• 10:30 Retry Window",
                "• Faster https://github.com Checks",
                "• Carrier balance improvements"
            ).joinToString("\n"),
            extracted
        )

        // 6-APK expanded_assets HTML cleanly isolates Standard vs Accessibility tracks across all 3 ABIs
        val sixApkExpandedHtml = """
            <ul>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-arm64-v8a-release.apk">std64</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-armeabi-v7a-release.apk">std32</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2-universal-release.apk">stduni</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk">acc64</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-armeabi-v7a-release.apk">acc32</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/CLros-Phone-v1.2.10.2WithAccessability-universal-release.apk">accuni</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/SHA256-CLros-Phone-v1.2.10.2-arm64-v8a-release.apk.sha256">shaStd64</a></li>
              <li><a href="/mdsfahim/clros-sip/releases/download/v1.2.10.2/SHA256-CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk.sha256">shaAcc64</a></li>
            </ul>
        """.trimIndent()

        for (variant in InstalledApkVariant.entries) {
            val std = AppUpdatePolicy.parseExpandedAssetsHtml(
                html = sixApkExpandedHtml,
                tagName = "v1.2.10.2",
                installedVariant = variant,
                isAccessibilityBuild = false
            )
            assertNotNull("Expected Standard APK for $variant", std)
            assertEquals("CLros-Phone-v1.2.10.2-${variant.assetToken}-release.apk", std!!.apkAssetName)

            val acc = AppUpdatePolicy.parseExpandedAssetsHtml(
                html = sixApkExpandedHtml,
                tagName = "v1.2.10.2",
                installedVariant = variant,
                isAccessibilityBuild = true
            )
            assertNotNull("Expected Accessibility APK for $variant", acc)
            assertEquals("CLros-Phone-v1.2.10.2WithAccessability-${variant.assetToken}-release.apk", acc!!.apkAssetName)
        }

        // SHA-256 fallback never cross-matches between Standard and Accessibility tracks
        val accArm64Html = AppUpdatePolicy.parseExpandedAssetsHtml(
            html = sixApkExpandedHtml,
            tagName = "v1.2.10.2",
            installedVariant = InstalledApkVariant.ARM64_V8A,
            isAccessibilityBuild = true
        )!!
        assertTrue(accArm64Html.sha256AssetUrl!!.contains("WithAccessability-arm64-v8a"))

        // Candidate APK asset names for Accessibility HEAD fallback
        assertTrue(
            AppUpdatePolicy.candidateApkAssetNames("v1.2.10.2", InstalledApkVariant.ARM64_V8A, isAccessibilityBuild = true)
                .contains("CLros-Phone-v1.2.10.2WithAccessability-arm64-v8a-release.apk")
        )
    }

    @Test
    fun networkDiagnosticsGraphPolicy_rollingBufferScalingAndSummary() {
        // Appending 70 distinct seconds retains only the newest 60 samples
        var history = emptyList<NetworkTelemetrySample>()
        for (sec in 0 until 70) {
            history = NetworkDiagnosticsGraphPolicy.appendSample(
                history = history,
                sample = NetworkTelemetrySample(
                    elapsedSeconds = sec,
                    rttMs = 30 + sec,
                    jitterMs = 5 + (sec % 12),
                    packetLossPercent = if (sec % 20 == 0) 1.5f else 0f
                )
            )
        }
        assertEquals(NetworkDiagnosticsGraphPolicy.MAX_HISTORY_SAMPLES, history.size)
        assertEquals(10, history.first().elapsedSeconds)
        assertEquals(69, history.last().elapsedSeconds)

        // Same-second updates replace the latest point instead of duplicating X ticks
        val updatedSameSec = NetworkDiagnosticsGraphPolicy.appendSample(
            history = history,
            sample = NetworkTelemetrySample(elapsedSeconds = 69, rttMs = 250, jitterMs = 42, packetLossPercent = 2.5f)
        )
        assertEquals(NetworkDiagnosticsGraphPolicy.MAX_HISTORY_SAMPLES, updatedSameSec.size)
        assertEquals(250, updatedSameSec.last().rttMs)
        assertEquals(42, updatedSameSec.last().jitterMs)
        assertEquals(2.5f, updatedSameSec.last().packetLossPercent, 0.001f)

        // Merging snapshot preserves existing history when shouldRecordSample is false
        val previous = CallNetworkQuality(qualityHistory = updatedSameSec)
        val snap = CallNetworkQuality(rttMs = 95, jitterMs = 11, packetLossPercent = 0.2f)
        val skipped = NetworkDiagnosticsGraphPolicy.withMergedSnapshot(
            previous = previous,
            snapshot = snap,
            elapsedSeconds = 70,
            shouldRecordSample = false
        )
        assertEquals(69, skipped.qualityHistory.last().elapsedSeconds)
        assertEquals(95, skipped.rttMs)

        // Dynamic Y-axis ceilings snap cleanly above peaks
        val sampleSet = listOf(
            NetworkTelemetrySample(1, rttMs = 45, jitterMs = 8, packetLossPercent = 0.0f),
            NetworkTelemetrySample(2, rttMs = 140, jitterMs = 55, packetLossPercent = 3.2f)
        )
        assertEquals(1f, NetworkDiagnosticsGraphPolicy.computeYAxisCeil(sampleSet, DiagnosticMetricFilter.ALL), 0.001f)
        assertEquals(200f, NetworkDiagnosticsGraphPolicy.computeYAxisCeil(sampleSet, DiagnosticMetricFilter.LATENCY), 0.001f)
        assertEquals(100f, NetworkDiagnosticsGraphPolicy.computeYAxisCeil(sampleSet, DiagnosticMetricFilter.JITTER), 0.001f)
        assertEquals(5f, NetworkDiagnosticsGraphPolicy.computeYAxisCeil(sampleSet, DiagnosticMetricFilter.PACKET_LOSS), 0.001f)

        // Normalized points stay clamped inside [0f, 1f]
        assertEquals(
            0.70f,
            NetworkDiagnosticsGraphPolicy.normalizeMetricValue(sampleSet[1], DiagnosticMetricFilter.LATENCY, 200f),
            0.001f
        )
        assertEquals(
            0.55f,
            NetworkDiagnosticsGraphPolicy.normalizeMetricValue(sampleSet[1], DiagnosticMetricFilter.JITTER, 100f),
            0.001f
        )
        assertEquals(
            0.64f,
            NetworkDiagnosticsGraphPolicy.normalizeMetricValue(sampleSet[1], DiagnosticMetricFilter.PACKET_LOSS, 5f),
            0.001f
        )

        // Metric summary stats & duration formatting
        val jitterSummary = NetworkDiagnosticsGraphPolicy.summarizeMetric(sampleSet, DiagnosticMetricFilter.JITTER)
        assertEquals(55f, jitterSummary.current, 0.001f)
        assertEquals(31.5f, jitterSummary.avg, 0.001f)
        assertEquals(55f, jitterSummary.peak, 0.001f)
        assertEquals("1:09", NetworkDiagnosticsGraphPolicy.formatDurationTick(69))
    }

    @Test
    fun overlayPreferenceReconciler_preservesSavedOptInAcrossDenialsAndAutoResumesWhenGranted() {
        // Post-APK-update or transient AppOps delay: saved opt-in must NOT be wiped to false
        val pausedDuringUpdate = OverlayPreferenceReconciler.reconcile(
            storedUserOptIn = true,
            hasVerifiedPermission = false,
            pendingOverlayOptIn = false,
            clearPendingIfDenied = true
        )
        assertTrue(pausedDuringUpdate.persistedUserOptIn)
        assertFalse(pausedDuringUpdate.runtimeActive)
        assertFalse(pausedDuringUpdate.shouldNotifyEnableLater)

        // Once Android commits or restores permission, runtime overlay auto-resumes with no re-toggle
        val autoResumed = OverlayPreferenceReconciler.reconcile(
            storedUserOptIn = pausedDuringUpdate.persistedUserOptIn,
            hasVerifiedPermission = true,
            pendingOverlayOptIn = pausedDuringUpdate.nextPendingOptIn,
            clearPendingIfDenied = true
        )
        assertTrue(autoResumed.persistedUserOptIn)
        assertTrue(autoResumed.runtimeActive)
        assertFalse(autoResumed.shouldNotifyEnabled)

        // Brand-new user cancelling permission grant stays opted out
        val firstTimeDenied = OverlayPreferenceReconciler.reconcile(
            storedUserOptIn = false,
            hasVerifiedPermission = false,
            pendingOverlayOptIn = true,
            clearPendingIfDenied = true
        )
        assertFalse(firstTimeDenied.persistedUserOptIn)
        assertFalse(firstTimeDenied.runtimeActive)
        assertFalse(firstTimeDenied.nextPendingOptIn)
        assertTrue(firstTimeDenied.shouldNotifyEnableLater)

        // Brand-new user granting permission promotes opt-in to active and notifies once
        val firstTimeGranted = OverlayPreferenceReconciler.reconcile(
            storedUserOptIn = false,
            hasVerifiedPermission = true,
            pendingOverlayOptIn = true,
            clearPendingIfDenied = false
        )
        assertTrue(firstTimeGranted.persistedUserOptIn)
        assertTrue(firstTimeGranted.runtimeActive)
        assertFalse(firstTimeGranted.nextPendingOptIn)
        assertTrue(firstTimeGranted.shouldNotifyEnabled)
    }

    @Test
    fun simBalanceParser_parsesExactAirtelStar1HashMenuIncludingZeroSmsAndMultilineExpiry() {
        val rawAirtelMenu = """
            Balance: TK 24.70, EXP:
            01-01-27
            Total Mins: 49
            Total SMS: 0
            Total Data: 6.95 GB
            1) Min & SMS balance details
            2) Data Balance
            3) Balance Transfer
            * Next
        """.trimIndent()

        val parsed = SimBalanceParser.parse(rawAirtelMenu, parsePacks = true)
        assertEquals("24.70", parsed.balance)
        assertEquals("01-01-27", parsed.expiry)
        assertEquals("49", parsed.minutes)
        assertEquals("0", parsed.smsPack)
        assertEquals("6.95 GB", parsed.dataPack)
        assertTrue(parsed.hasAnyField)

        val uiState = SimBalanceUiState(
            storageKey = "sub_2",
            subscriptionId = 2,
            slotIndex = 2,
            carrierLabel = "Airtel",
            operator = BdSimOperator.AIRTEL,
            balanceAmount = parsed.balance,
            expiryDate = parsed.expiry,
            minutes = parsed.minutes,
            dataPack = parsed.dataPack,
            smsPack = parsed.smsPack,
            rawResponse = rawAirtelMenu
        )
        assertEquals("৳24.70", uiState.formattedBalance)
        assertEquals("49 min", uiState.formattedMinutes)
        assertEquals("0 SMS", uiState.formattedSms)
        assertEquals("01-01-27", uiState.compactExpiryDate)

        // Fresh Airtel *1# check must overwrite stale cached minutes/SMS/data rather than keeping old values
        val stale = ParsedSimBalanceInfo(
            balance = "50.00",
            expiry = "10-10-26",
            minutes = "120",
            dataPack = "2.00 GB",
            smsPack = "15"
        )
        val merged = SimBalanceParser.merge(stale, parsed, isSmsUpdate = false)
        assertEquals("24.70", merged.balance)
        assertEquals("01-01-27", merged.expiry)
        assertEquals("49", merged.minutes)
        assertEquals("0", merged.smsPack)
        assertEquals("6.95 GB", merged.dataPack)
    }

    @Test
    fun airtelUssdDialogAnalyzer_detectsSummarySlotHintAndCancelOnlyButton() {
        assertFalse(AirtelUssdDialogAnalyzer.isLikelyAirtelBalanceSummary("USSD code running…"))
        assertFalse(AirtelUssdDialogAnalyzer.isLikelyAirtelBalanceSummary("Please wait"))
        assertTrue(
            AirtelUssdDialogAnalyzer.isLikelyAirtelBalanceSummary(
                "Balance: TK 24.70, EXP:\n01-01-27\nTotal Mins: 49\nTotal SMS: 0\nTotal Data: 6.95 GB"
            )
        )

        assertEquals(2, AirtelUssdDialogAnalyzer.extractDialogSimSlotHint(listOf("2", "Carrier info", "Balance: TK 24.70")))
        assertEquals(1, AirtelUssdDialogAnalyzer.extractDialogSimSlotHint(listOf("SIM 1", "Carrier info")))
        assertNull(AirtelUssdDialogAnalyzer.extractDialogSimSlotHint(listOf("Carrier info", "Balance: TK 24.70")))

        assertTrue(AirtelUssdDialogAnalyzer.isCancelNodeCandidate("android:id/button2", "Cancel", null))
        assertTrue(AirtelUssdDialogAnalyzer.isCancelNodeCandidate(null, "Cancel", null))
        assertTrue(AirtelUssdDialogAnalyzer.isCancelNodeCandidate(null, "বাতিল", null))
        assertFalse(AirtelUssdDialogAnalyzer.isCancelNodeCandidate("android:id/button1", "Send", null))
        assertFalse(AirtelUssdDialogAnalyzer.isCancelNodeCandidate("android:id/button2", "Send", null))
        assertFalse(AirtelUssdDialogAnalyzer.isCancelNodeCandidate(null, "OK", null))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun airtelUssdSessionCoordinator_serializesDualAirtelSimsAndCancelsOnLiveSimSwap() {
        AirtelUssdSessionCoordinator.cancelAll()
        try {
            // Dual Airtel SIMs: SIM 1 arms cleanly, SIM 2 is rejected as Busy while SIM 1 is in-flight
            val sim1Arm = AirtelUssdSessionCoordinator.armSession(
                storageKey = "sub_101",
                subscriptionId = 101,
                slotIndex = 1,
                timeoutMs = 18_000L,
                nowMillis = 10_000L
            )
            assertTrue(sim1Arm is AirtelArmOutcome.Armed)
            val armed1 = sim1Arm as AirtelArmOutcome.Armed

            val sim2Busy = AirtelUssdSessionCoordinator.armSession(
                storageKey = "sub_102",
                subscriptionId = 102,
                slotIndex = 2,
                timeoutMs = 18_000L,
                nowMillis = 11_000L
            )
            assertTrue(sim2Busy is AirtelArmOutcome.Busy)
            assertEquals(1, (sim2Busy as AirtelArmOutcome.Busy).activeSession.slotIndex)

            // Completing SIM 1 disarms immediately so SIM 2 can run next
            val completed = AirtelUssdSessionCoordinator.completeFromAccessibility(
                token = armed1.session.token,
                rawText = "Balance: TK 24.70",
                parsed = ParsedSimBalanceInfo(balance = "24.70"),
                dismissedCleanly = true
            )
            assertTrue(completed)
            assertNull(AirtelUssdSessionCoordinator.activeSessionIfArmed(12_000L))
            val result1 = armed1.deferred.getCompleted()
            assertTrue(result1 is AirtelUssdResult.Success)
            assertEquals("sub_101", (result1 as AirtelUssdResult.Success).storageKey)

            // SIM 2 arms, then user hot-swaps SIM 2 out -> coordinator cancels immediately with canceledBySimChange = true
            val sim2Arm = AirtelUssdSessionCoordinator.armSession(
                storageKey = "sub_102",
                subscriptionId = 102,
                slotIndex = 2,
                timeoutMs = 18_000L,
                nowMillis = 12_500L
            ) as AirtelArmOutcome.Armed
            val canceledKey = AirtelUssdSessionCoordinator.cancelIfSimRemovedOrChanged(
                activeStorageKeys = setOf("sub_101", "sub_103"),
                operatorChangedKeys = emptySet()
            )
            assertEquals("sub_102", canceledKey)
            assertNull(AirtelUssdSessionCoordinator.activeSessionIfArmed(13_000L))
            val result2 = sim2Arm.deferred.getCompleted()
            assertTrue(result2 is AirtelUssdResult.Failure)
            assertTrue((result2 as AirtelUssdResult.Failure).canceledBySimChange)
        } finally {
            AirtelUssdSessionCoordinator.cancelAll()
        }
    }

    @Test
    fun simSwapReconciler_handlesRobiToAirtelBanglalinkToGpAndTransientEmptyRadio() {
        // 1. Live swap Robi (sub_10) -> Airtel (sub_11) with distinct subscriptionId
        val airtelSim = TelecomSimInfo(
            slotIndex = 2,
            subscriptionId = 11,
            displayName = "Airtel",
            carrierName = "Airtel",
            mcc = "470",
            mnc = "07"
        )
        val robiToAirtel = SimSwapReconciler.reconcile(
            previousActiveKeys = setOf("sub_10"),
            previousRuntimeOperators = mapOf("sub_10" to BdSimOperator.ROBI),
            storedOperators = mapOf("sub_10" to BdSimOperator.ROBI),
            savedModes = mapOf("sub_10" to SimBalanceMode.OFFLINE_USSD),
            currentSims = listOf(airtelSim)
        )
        assertEquals(setOf("sub_10"), robiToAirtel.removedKeys)
        assertEquals(setOf("sub_11"), robiToAirtel.activeStorageKeys)
        assertEquals(BdSimOperator.AIRTEL, robiToAirtel.updatedStoredOperators["sub_11"])

        // 2. Recycled key (e.g., slot_1 or reused subId) changes Banglalink (ONLINE_API) -> GP (default OFFLINE_USSD)
        val gpSimRecycledKey = TelecomSimInfo(
            slotIndex = 1,
            subscriptionId = 5,
            displayName = "Grameenphone",
            carrierName = "Grameenphone",
            mcc = "470",
            mnc = "01"
        )
        val blToGp = SimSwapReconciler.reconcile(
            previousActiveKeys = setOf("sub_5"),
            previousRuntimeOperators = mapOf("sub_5" to BdSimOperator.BANGLALINK),
            storedOperators = mapOf("sub_5" to BdSimOperator.BANGLALINK),
            savedModes = mapOf("sub_5" to SimBalanceMode.ONLINE_API),
            currentSims = listOf(gpSimRecycledKey)
        )
        assertEquals(setOf("sub_5"), blToGp.operatorChangedKeys)
        assertTrue(blToGp.modesModified)
        assertEquals(SimBalanceMode.OFFLINE_USSD, blToGp.updatedSavedModes["sub_5"])
        assertEquals(BdSimOperator.GRAMEENPHONE, blToGp.updatedStoredOperators["sub_5"])

        // 3. Transient empty radio frame right after tray insertion does NOT overwrite valid stored operator/mode
        val transientBootSim = TelecomSimInfo(
            slotIndex = 1,
            subscriptionId = 5,
            displayName = "SIM 1",
            carrierName = "No service"
        )
        val transientResult = SimSwapReconciler.reconcile(
            previousActiveKeys = setOf("sub_5"),
            previousRuntimeOperators = mapOf("sub_5" to BdSimOperator.GRAMEENPHONE),
            storedOperators = mapOf("sub_5" to BdSimOperator.GRAMEENPHONE),
            savedModes = mapOf("sub_5" to SimBalanceMode.ONLINE_API),
            currentSims = listOf(transientBootSim)
        )
        assertTrue(transientResult.operatorChangedKeys.isEmpty())
        assertFalse(transientResult.modesModified)
        assertEquals(BdSimOperator.GRAMEENPHONE, transientResult.updatedStoredOperators["sub_5"])
        assertEquals(SimBalanceMode.ONLINE_API, transientResult.updatedSavedModes["sub_5"])
    }

    @Test
    fun sipForegroundService_formatsExpandedSimNotificationRowsWithOptionalPacksAndDisambiguation() {
        val sampleInputs = listOf(
            SipForegroundService.SimNotificationRowInput(
                slotIndex = 1,
                operator = BdSimOperator.BANGLALINK,
                balance = "24.70",
                minutes = "49",
                dataPack = "6.95 GB"
            ),
            SipForegroundService.SimNotificationRowInput(
                slotIndex = 2,
                operator = BdSimOperator.ROBI,
                balance = "৳15.50",
                minutes = null,
                dataPack = "1.20 GB"
            ),
            SipForegroundService.SimNotificationRowInput(
                slotIndex = 3,
                operator = BdSimOperator.GRAMEENPHONE,
                balance = "   ", // Blank balance skipped
                minutes = "10",
                dataPack = "500 MB"
            ),
            SipForegroundService.SimNotificationRowInput(
                slotIndex = 4,
                operator = BdSimOperator.UNSUPPORTED, // Unsupported skipped
                balance = "99.00",
                minutes = "10",
                dataPack = "1 GB"
            )
        )

        // Default (packs OFF): Carrier • ৳balance
        val balanceOnly = SipForegroundService.formatSimNotificationRows(sampleInputs, includePacks = false)
        assertEquals(
            listOf(
                "Banglalink • ৳24.70",
                "Robi • ৳15.50"
            ),
            balanceOnly
        )

        // Packs ON: appends minutes and data when available
        val withPacks = SipForegroundService.formatSimNotificationRows(sampleInputs, includePacks = true)
        assertEquals(
            listOf(
                "Banglalink • ৳24.70 • 49 min • 6.95 GB",
                "Robi • ৳15.50 • 1.20 GB"
            ),
            withPacks
        )

        // Dual same-carrier SIMs disambiguate with (SIM N), and list is capped at 3 slots
        val dualSameOperator = listOf(
            SipForegroundService.SimNotificationRowInput(1, BdSimOperator.ROBI, "10.00", null, null),
            SipForegroundService.SimNotificationRowInput(2, BdSimOperator.ROBI, "25.00", "15 min", null),
            SipForegroundService.SimNotificationRowInput(3, BdSimOperator.TELETALK, "84.50", null, null),
            SipForegroundService.SimNotificationRowInput(4, BdSimOperator.GRAMEENPHONE, "5.00", null, null)
        )
        val dualRows = SipForegroundService.formatSimNotificationRows(dualSameOperator, includePacks = true)
        assertEquals(3, dualRows.size)
        assertEquals(
            listOf(
                "Robi (SIM 1) • ৳10.00",
                "Robi (SIM 2) • ৳25.00 • 15 min",
                "Teletalk • ৳84.50"
            ),
            dualRows
        )

        // Airtel is enabled in both Standard (Cirkle online) and Accessibility Beta builds
        val airtelInput = listOf(
            SipForegroundService.SimNotificationRowInput(1, BdSimOperator.AIRTEL, "24.70", "49", "6.95 GB")
        )
        val airtelRows = SipForegroundService.formatSimNotificationRows(airtelInput, includePacks = true)
        assertEquals(listOf("Airtel • ৳24.70 • 49 min • 6.95 GB"), airtelRows)
    }

    @Test
    fun sipStatusNotificationLayouts_containOnlyRemoteViewSupportedTags() {
        val allowedRemoteViewTags = setOf(
            "LinearLayout",
            "FrameLayout",
            "RelativeLayout",
            "GridLayout",
            "TextView",
            "ImageView",
            "Button",
            "ProgressBar",
            "Chronometer",
            "TextClock",
            "CheckBox",
            "RadioButton",
            "Switch",
            "ViewFlipper",
            "ViewAnimator",
            "ViewStub"
        )
        val layoutNames = listOf(
            "notification_sip_status_collapsed.xml",
            "notification_sip_status_expanded.xml"
        )
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()

        layoutNames.forEach { fileName ->
            val candidates = listOf(
                java.io.File("src/main/res/layout/$fileName"),
                java.io.File("app/src/main/res/layout/$fileName")
            )
            val layoutFile = candidates.firstOrNull { it.exists() }
            assertNotNull("Missing notification layout $fileName", layoutFile)

            val doc = builder.parse(layoutFile!!)
            val nodes = doc.getElementsByTagName("*")
            assertTrue("$fileName must contain layout elements", nodes.length > 0)
            for (i in 0 until nodes.length) {
                val tag = nodes.item(i).nodeName
                assertFalse(
                    "$fileName must not use plain <View> (not @RemoteView-annotated)",
                    tag == "View" || tag == "android.view.View"
                )
                assertTrue(
                    "Unsupported RemoteViews tag <$tag> found in $fileName",
                    tag in allowedRemoteViewTags
                )
            }
        }
    }

    @Test
    fun recentsScrollAnchorPolicy_anchorsLaunchAndNewCallsButPreservesWarmResumeScroll() {
        val yesterdayTop = RecentsTopLogSnapshot(id = 10L, timestampMillis = 1_000_000L)
        val todayTop = RecentsTopLogSnapshot(id = -20L, timestampMillis = 2_000_000L)
        val newerCallTop = RecentsTopLogSnapshot(id = -21L, timestampMillis = 2_500_000L)

        // 1. Cold launch key-anchoring drift (Today logs load after Yesterday while user never scrolled) -> snaps to 0
        val launchHydration = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = yesterdayTop,
            currentTop = todayTop,
            previousFilter = CallHistoryFilter.ALL,
            currentFilter = CallHistoryFilter.ALL,
            userScrolledAway = false,
            firstVisibleItemIndex = 3,
            firstVisibleItemScrollOffset = 48
        )
        assertTrue(launchHydration.shouldScrollToTop)
        assertFalse(launchHydration.nextUserScrolledAway)
        assertEquals(todayTop, launchHydration.nextObservedTop)

        // 2. Contact-name enrichment shifts keys slightly when un-scrolled with same top log -> still snaps to 0
        val enrichmentDrift = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = todayTop,
            currentTop = todayTop,
            previousFilter = CallHistoryFilter.ALL,
            currentFilter = CallHistoryFilter.ALL,
            userScrolledAway = false,
            firstVisibleItemIndex = 1,
            firstVisibleItemScrollOffset = 0
        )
        assertTrue(enrichmentDrift.shouldScrollToTop)
        assertFalse(enrichmentDrift.nextUserScrolledAway)

        // 3. Warm resume when user scrolled down and NO new call arrived -> preserves scroll position
        val warmResumeNoNewCall = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = todayTop,
            currentTop = todayTop,
            previousFilter = CallHistoryFilter.ALL,
            currentFilter = CallHistoryFilter.ALL,
            userScrolledAway = true,
            firstVisibleItemIndex = 5,
            firstVisibleItemScrollOffset = 120
        )
        assertFalse(warmResumeNoNewCall.shouldScrollToTop)
        assertTrue(warmResumeNoNewCall.nextUserScrolledAway)

        // 4. New call arrives while user is scrolled down -> jumps back to top (Today)
        val warmNewCall = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = todayTop,
            currentTop = newerCallTop,
            previousFilter = CallHistoryFilter.ALL,
            currentFilter = CallHistoryFilter.ALL,
            userScrolledAway = true,
            firstVisibleItemIndex = 5,
            firstVisibleItemScrollOffset = 120
        )
        assertTrue(warmNewCall.shouldScrollToTop)
        assertFalse(warmNewCall.nextUserScrolledAway)
        assertEquals(newerCallTop, warmNewCall.nextObservedTop)

        // 5. Filter change while scrolled down -> resets scroll to top
        val filterSwitch = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = todayTop,
            currentTop = yesterdayTop,
            previousFilter = CallHistoryFilter.ALL,
            currentFilter = CallHistoryFilter.MISSED,
            userScrolledAway = true,
            firstVisibleItemIndex = 4,
            firstVisibleItemScrollOffset = 10
        )
        assertTrue(filterSwitch.shouldScrollToTop)
        assertFalse(filterSwitch.nextUserScrolledAway)
    }

    @Test
    fun t9SearchSnapshot_defaultsEmptyAndRanksSavedContactsConsistently() {
        val emptySnapshot = com.clros.ui.T9SearchSnapshot()
        assertEquals("", emptySnapshot.query)
        assertTrue(emptySnapshot.contactMatches.isEmpty())
        assertTrue(emptySnapshot.matchingLogs.isEmpty())

        val contacts = listOf(
            ContactItem(
                id = "prefix",
                name = "Fahim",
                phoneNumber = "01711111111",
                phoneNumbers = listOf(com.clros.data.ContactPhoneEntry("01711111111", "Mobile"))
            ),
            ContactItem(
                id = "sub",
                name = "Alfahim",
                phoneNumber = "01811111111",
                phoneNumbers = listOf(com.clros.data.ContactPhoneEntry("01811111111", "Mobile"))
            )
        )
        val matches = com.clros.data.T9SearchEngine.search("324", contacts)
        assertEquals(2, matches.size)
        assertEquals("prefix", matches.first().contact.id)
    }

    @Test
    fun navigationAndRecentCallsStyles_parseSafelyAndGuardRecentsScreen() {
        assertEquals(
            com.clros.data.NavigationBarStyle.STANDARD,
            com.clros.data.NavigationBarStyle.fromNameOrDefault(null)
        )
        assertEquals(
            com.clros.data.NavigationBarStyle.BOTTOM,
            com.clros.data.NavigationBarStyle.fromNameOrDefault("bottom")
        )
        assertEquals(
            com.clros.data.NavigationBarStyle.STANDARD,
            com.clros.data.NavigationBarStyle.fromNameOrDefault("unknown_value")
        )

        assertEquals(
            com.clros.data.RecentCallsInfoStyle.DEFAULT,
            com.clros.data.RecentCallsInfoStyle.fromNameOrDefault(null)
        )
        assertEquals(
            com.clros.data.RecentCallsInfoStyle.COMPACT,
            com.clros.data.RecentCallsInfoStyle.fromNameOrDefault("compact")
        )
        assertEquals(
            com.clros.data.RecentCallsInfoStyle.DEFAULT,
            com.clros.data.RecentCallsInfoStyle.fromNameOrDefault("invalid")
        )

        val recentsRoot = DialerUiState(activeTab = DialerTab.PHONE)
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showThemeCustomizationHub = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showDialerCustomizeScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showNavigationSettingsScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showRecentCallsInfoScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(showSoundNotificationScreen = true)))
        assertFalse(DialerViewModel.isViewingRecentCallsScreen(recentsRoot.copy(activeTab = DialerTab.BALANCE)))
    }

    @Test
    fun callVibrationPolicy_respectsRingerModesTransitionsAndWaveformParity() {
        // Incoming pattern enum fallbacks & timing/amplitude parity
        assertEquals(
            com.clros.telecom.IncomingVibrationStyle.BASIC,
            com.clros.telecom.IncomingVibrationStyle.fromNameOrDefault(null)
        )
        assertEquals(
            com.clros.telecom.IncomingVibrationStyle.HEARTBEAT,
            com.clros.telecom.IncomingVibrationStyle.fromNameOrDefault("heartbeat")
        )
        assertEquals(
            com.clros.telecom.IncomingVibrationStyle.BASIC,
            com.clros.telecom.IncomingVibrationStyle.fromNameOrDefault("unknown_pattern")
        )
        com.clros.telecom.IncomingVibrationStyle.entries.forEach { style ->
            assertEquals("Incoming ${style.name} array length mismatch", style.timings.size, style.amplitudes.size)
            assertTrue("Incoming ${style.name} must have at least 3 segments", style.timings.size >= 3)
            assertEquals("Incoming ${style.name} must start with 0 delay", 0L, style.timings[0])
            style.amplitudes.forEach { amp -> assertTrue("Amplitude out of range: $amp", amp in 0..255) }
        }

        // Answer & end single-shot enum fallbacks & timing/amplitude parity
        assertEquals(
            com.clros.telecom.CallEventVibrationStyle.GENTLE,
            com.clros.telecom.CallEventVibrationStyle.fromNameOrDefault(null)
        )
        assertEquals(
            com.clros.telecom.CallEventVibrationStyle.DOUBLE,
            com.clros.telecom.CallEventVibrationStyle.fromNameOrDefault("DOUBLE")
        )
        assertEquals(
            com.clros.telecom.CallEventVibrationStyle.GENTLE,
            com.clros.telecom.CallEventVibrationStyle.fromNameOrDefault("invalid")
        )
        com.clros.telecom.CallEventVibrationStyle.entries.forEach { style ->
            assertEquals("CallEvent ${style.name} array length mismatch", style.timings.size, style.amplitudes.size)
            assertTrue("CallEvent ${style.name} must have at least 2 segments", style.timings.size >= 2)
            assertEquals("CallEvent ${style.name} must start with 0 delay", 0L, style.timings[0])
            style.amplitudes.forEach { amp -> assertTrue("Amplitude out of range: $amp", amp in 0..255) }
        }

        // Ringer mode rules for incoming vibration
        assertFalse(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
                enabled = false,
                ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE,
                vibrateWhenRingingEnabled = true
            )
        )
        assertFalse(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_SILENT,
                vibrateWhenRingingEnabled = true
            )
        )
        assertTrue(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE,
                vibrateWhenRingingEnabled = false
            )
        )
        assertFalse(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL,
                vibrateWhenRingingEnabled = false
            )
        )
        assertTrue(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL,
                vibrateWhenRingingEnabled = true
            )
        )

        // Ringer mode rules for call event vibration
        assertFalse(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateCallEvent(
                enabled = false,
                ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
            )
        )
        assertFalse(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateCallEvent(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_SILENT
            )
        )
        assertTrue(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateCallEvent(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
            )
        )
        assertTrue(
            com.clros.telecom.CallVibrationPolicy.shouldVibrateCallEvent(
                enabled = true,
                ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
            )
        )

        // Phase transition detection
        assertEquals(
            com.clros.telecom.CallEventVibrationType.ANSWERED,
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.INCOMING_RINGING,
                CallPhase.CONNECTED
            )
        )
        assertEquals(
            com.clros.telecom.CallEventVibrationType.ANSWERED,
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.OUTGOING_CALLING,
                CallPhase.CONNECTED
            )
        )
        assertEquals(
            com.clros.telecom.CallEventVibrationType.ENDED,
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.CONNECTED,
                CallPhase.IDLE
            )
        )
        assertEquals(
            com.clros.telecom.CallEventVibrationType.ENDED,
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.ON_HOLD,
                CallPhase.IDLE
            )
        )
        assertNull(
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.ON_HOLD,
                CallPhase.CONNECTED
            )
        )
        assertNull(
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.INCOMING_RINGING,
                CallPhase.IDLE
            )
        )
        assertNull(
            com.clros.telecom.CallVibrationPolicy.resolveCallEventTransition(
                CallPhase.IDLE,
                CallPhase.IDLE
            )
        )
    }

    @Test
    fun cirkle_discoversServerReferenceAndDistinguishesConflict409() {
        val jsSource = """
            const a=createServerReference("00abcdef1234567890abcdef1234567890abcdef12",callServer,void 0,findSourceMapURL,"sendOtp");
        """.trimIndent()
        val discovered = com.clros.simbalance.cirkle.CirkleHttpHelper.discoverActionIdFromSource(
            source = jsSource,
            fallbackActionId = "000000000000000000000000000000000000000000",
            keywords = listOf("sendotp")
        )
        assertEquals("00abcdef1234567890abcdef1234567890abcdef12", discovered)
    }

    @Test
    fun sipBillingClient_tightensMissedCallMatchingAndBuildsCdrFallbackUrl() {
        assertTrue(com.clros.sip.SipBillingProvider.AMARIP.allowedHosts.contains("sip.amarip.net"))
        assertTrue(com.clros.sip.SipBillingProvider.AMARIP.fallbackBaseUrls.contains("https://sip.amarip.net"))
        val url = com.clros.sip.SipBillingClient.buildCdrUrl(
            baseUrl = "https://sip.amarip.net",
            dateFromUtc = com.clros.sip.SipBillingClient.formatCdrQueryTimeUtc(0L),
            dateToUtc = com.clros.sip.SipBillingClient.formatCdrQueryTimeUtc(60_000L),
            page = 1,
            perPage = 25
        )
        assertTrue(url.startsWith("https://sip.amarip.net/api/cdr?date_from=1970-01-01T00%3A00&date_to=1970-01-01T00%3A01&page=1&per_page=25"))

        val entryBase = SipCdrEntry(
            id = 7L,
            callUuid = "uuid-7",
            callerNumber = "01712345678",
            calleeNumber = "09649644260",
            status = "unknown_status",
            sipStatusCode = 200,
            hangupCause = "normal_clearing",
            startTimeRaw = "2026-12-20T10:00:00Z",
            timestampMillis = 1_797_760_800_000L,
            durationSeconds = 0,
            billableDuration = 0,
            callCost = 0.0,
            ratePerMinute = 0.0
        )
        assertFalse(SipBillingClient.isServerMissedCallCdr(entryBase, "09649644260"))
        assertFalse(SipBillingClient.isServerMissedCallCdr(entryBase.copy(status = "answered", sipStatusCode = 480), "09649644260"))
        assertTrue(SipBillingClient.isServerMissedCallCdr(entryBase.copy(status = "no_answer"), "09649644260"))
        assertTrue(SipBillingClient.isServerMissedCallCdr(entryBase.copy(sipStatusCode = 487), "09649644260"))
    }

    @Test
    fun cirkle_extractsSameOriginInlineChunksAndRanksActionCandidates() {
        val html = """
            <script src="/_next/static/chunks/polyfills-111.js"></script>
            <script src="https://evil.example/_next/static/chunks/login-999.js"></script>
            self.__next_f.push([1,"static/chunks/app/verify-otp-abc.js"])
        """.trimIndent()
        val urls = CirkleHttpHelper.extractNextScriptUrls(
            html = html,
            pageBaseUrl = "https://cirkle.bd",
            maxUrls = 6,
            includeInlineChunkPaths = true
        )
        assertTrue(urls.contains("https://cirkle.bd/_next/static/chunks/app/verify-otp-abc.js"))
        assertTrue(urls.contains("https://cirkle.bd/_next/static/chunks/polyfills-111.js"))
        assertFalse(urls.any { it.contains("evil.example") })
        assertEquals("https://cirkle.bd/_next/static/chunks/app/verify-otp-abc.js", urls.first())

        val source = """
            const url = "static/chunks/verify-00112233445566778899aabbccddeeff00112233.js";
            const x = createServerReference("1111111111111111111111111111111111111111", callServer, void 0, fn, "otherAction");
            const y = createServerReference("2222222222222222222222222222222222222222", callServer, void 0, fn, "verifyOtp");
        """.trimIndent()
        val ranked = CirkleHttpHelper.discoverActionCandidatesFromSource(
            source = source,
            fallbackActionId = "0000000000000000000000000000000000000000",
            keywords = listOf("verifyOtp")
        )
        assertEquals("2222222222222222222222222222222222222222", ranked.first())
        assertFalse(ranked.contains("00112233445566778899aabbccddeeff00112233"))
        assertTrue(ranked.contains("1111111111111111111111111111111111111111"))
    }

    @Test
    fun offlineMissedCallSettings_defaultsNormalizationAndCombinedGate() {
        assertTrue(SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_ENABLED)
        assertEquals(10, SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_MINUTES)
        assertEquals(listOf(5, 10, 20), SipBillingClient.OFFLINE_MISSED_CHECK_MINUTE_OPTIONS)
        assertEquals(5, SipBillingClient.normalizeOfflineMissedCheckMinutes(5))
        assertEquals(10, SipBillingClient.normalizeOfflineMissedCheckMinutes(10))
        assertEquals(20, SipBillingClient.normalizeOfflineMissedCheckMinutes(20))
        assertEquals(10, SipBillingClient.normalizeOfflineMissedCheckMinutes(0))
        assertEquals(10, SipBillingClient.normalizeOfflineMissedCheckMinutes(15))
        assertEquals(10, SipBillingClient.normalizeOfflineMissedCheckMinutes(99))
        assertEquals(300_000L, SipBillingClient.offlineMissedCheckIntervalMs(5))
        assertEquals(600_000L, SipBillingClient.offlineMissedCheckIntervalMs(10))
        assertEquals(1_200_000L, SipBillingClient.offlineMissedCheckIntervalMs(20))

        val now = 2_000_000L
        val fiveMinMs = SipBillingClient.offlineMissedCheckIntervalMs(5)
        assertEquals(
            OfflineMissedCheckDecision.OFFLINE_TOO_BRIEF,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = now - 240_000L,
                safetyState = OfflineMissedCheckSafetyState(),
                nowMillis = now,
                minOfflineMs = fiveMinMs,
                cooldownMs = fiveMinMs
            )
        )
        assertEquals(
            OfflineMissedCheckDecision.COOLDOWN_ACTIVE,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = now - 300_000L,
                safetyState = OfflineMissedCheckSafetyState(lastCheckAtMillis = now - 240_000L),
                nowMillis = now,
                minOfflineMs = fiveMinMs,
                cooldownMs = fiveMinMs
            )
        )
        assertEquals(
            OfflineMissedCheckDecision.ALLOWED,
            SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = now - 300_000L,
                safetyState = OfflineMissedCheckSafetyState(lastCheckAtMillis = now - 300_000L),
                nowMillis = now,
                minOfflineMs = fiveMinMs,
                cooldownMs = fiveMinMs
            )
        )
    }

    @Test
    fun offlineMissedCallStatus_mapsAllStatesInPlainLanguageWithoutCodes() {
        val now = 10_000_000L
        val unsupported = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a1",
            accountLabel = "SIP1",
            provider = null,
            isBalanceEnabled = false,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(),
            nowMillis = now
        )
        assertEquals("Not supported", unsupported.statusLabel)
        assertTrue(unsupported.detailText.contains("AmarIP / BanglaCall"))
        assertTrue(unsupported.detailText.contains("Weblink"))
        assertFalse(unsupported.canResume)

        val off = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a2",
            accountLabel = "SIP2",
            provider = SipBillingProvider.AMARIP,
            isBalanceEnabled = true,
            checkerEnabled = false,
            safetyState = OfflineMissedCheckSafetyState(),
            nowMillis = now
        )
        assertEquals("Off", off.statusLabel)
        assertFalse(off.canResume)

        val balanceOff = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a3",
            accountLabel = "SIP3",
            provider = SipBillingProvider.WEBLINK,
            isBalanceEnabled = false,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(),
            nowMillis = now
        )
        assertEquals("Balance check off", balanceOff.statusLabel)
        assertTrue(balanceOff.detailText.contains("Balance check"))
        assertTrue(balanceOff.detailText.contains("web portal password"))
        assertFalse(balanceOff.canResume)

        val ratePaused = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a4",
            accountLabel = "SIP4",
            provider = SipBillingProvider.AMARIP,
            isBalanceEnabled = true,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(
                pausedUntilRecovery = true,
                pauseReason = "rate_limited"
            ),
            nowMillis = now
        )
        assertEquals("Paused", ratePaused.statusLabel)
        assertTrue(ratePaused.canResume)
        assertFalse(ratePaused.detailText.contains("429"))
        assertFalse(ratePaused.detailText.contains("HTTP", ignoreCase = true))

        val authPaused = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a5",
            accountLabel = "SIP5",
            provider = SipBillingProvider.WEBLINK,
            isBalanceEnabled = true,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(
                pausedUntilRecovery = true,
                pauseReason = "auth_error"
            ),
            nowMillis = now
        )
        assertEquals("Paused", authPaused.statusLabel)
        assertTrue(authPaused.canResume)
        assertFalse(authPaused.detailText.contains("401"))
        assertFalse(authPaused.detailText.contains("HTTP", ignoreCase = true))

        val resting = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a6",
            accountLabel = "SIP6",
            provider = SipBillingProvider.AMARIP,
            isBalanceEnabled = true,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(backoffUntilMillis = now + 60_000L),
            nowMillis = now
        )
        assertEquals("Resting", resting.statusLabel)
        assertTrue(resting.canResume)

        val capped = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a7",
            accountLabel = "SIP7",
            provider = SipBillingProvider.AMARIP,
            isBalanceEnabled = true,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(
                dailyWindowStartMillis = now - 60_000L,
                dailyCheckCount = SipBillingClient.OFFLINE_MISSED_MAX_DAILY_CHECKS
            ),
            nowMillis = now
        )
        assertEquals("Daily limit reached", capped.statusLabel)
        assertFalse(capped.canResume)

        val ready = SipBillingClient.resolveOfflineMissedAccountStatus(
            accountId = "a8",
            accountLabel = "SIP8",
            provider = SipBillingProvider.AMARIP,
            isBalanceEnabled = true,
            checkerEnabled = true,
            safetyState = OfflineMissedCheckSafetyState(
                dailyWindowStartMillis = now - 60_000L,
                dailyCheckCount = 2
            ),
            nowMillis = now
        )
        assertEquals("Ready", ready.statusLabel)
        assertTrue(ready.detailText.contains("2 of 12"))
        assertFalse(ready.canResume)
    }

    @Test
    fun skittoAndRyze_detectionBuildGatingAndModeFlags() {
        assertEquals(
            BdSimOperator.SKITTO,
            BdSimOperator.detect(carrierName = "Skitto", mcc = "470", mnc = "01")
        )
        assertEquals(
            BdSimOperator.SKITTO,
            BdSimOperator.detect(carrierName = "Grameenphone", displayName = "skito SIM", mcc = "470", mnc = "01")
        )
        assertEquals(
            BdSimOperator.GRAMEENPHONE,
            BdSimOperator.detect(carrierName = "Grameenphone", mcc = "470", mnc = "01")
        )
        assertEquals(
            BdSimOperator.RYZE,
            BdSimOperator.detect(carrierName = "Ryze", mcc = "470", mnc = "03")
        )
        assertEquals(
            BdSimOperator.RYZE,
            BdSimOperator.detect(carrierName = "Banglalink", displayName = "RYZE", mcc = "470", mnc = "03")
        )
        assertEquals(
            BdSimOperator.BANGLALINK,
            BdSimOperator.detect(carrierName = "Banglalink", mcc = "470", mnc = "03")
        )
        assertEquals(
            BdSimOperator.SKITTO,
            BdSimOperator.detect(carrierName = "Skitto")
        )
        assertEquals(
            BdSimOperator.RYZE,
            BdSimOperator.detect(carrierName = "Ryze")
        )

        assertFalse(BdSimOperator.SKITTO.supportsOnlineApi)
        assertFalse(BdSimOperator.RYZE.supportsOnlineApi)
        assertFalse(BdSimOperator.SKITTO.requiresInteractiveUssdAccessibility)

        if (com.clros.BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            assertTrue(BdSimOperator.SKITTO.isSupportedForCheck)
            assertEquals("*566#", BdSimOperator.SKITTO.balanceUssd)
            assertTrue(BdSimOperator.SKITTO.supportsOfflineUssd)

            assertTrue(BdSimOperator.RYZE.isSupportedForCheck)
            assertEquals("*121*1#", BdSimOperator.RYZE.balanceUssd)
            assertTrue(BdSimOperator.RYZE.supportsOfflineUssd)
            assertTrue(BdSimOperator.RYZE.requiresInteractiveUssdAccessibility)
            assertTrue(SimBalancePolicy.isManualOnlyInteractiveUssd(BdSimOperator.RYZE))
        } else {
            assertFalse(BdSimOperator.SKITTO.isSupportedForCheck)
            assertEquals("", BdSimOperator.SKITTO.balanceUssd)
            assertFalse(BdSimOperator.RYZE.isSupportedForCheck)
            assertEquals("", BdSimOperator.RYZE.balanceUssd)
            assertFalse(BdSimOperator.RYZE.requiresInteractiveUssdAccessibility)
        }
    }

    @Test
    fun skittoAndRyze_parseExactCarrierReplies() {
        val skittoReply = "Balance Tk101.11 Valid till 27-12-2027;"
        val parsedSkitto = SimBalanceParser.parse(skittoReply, parsePacks = false)
        assertEquals("101.11", parsedSkitto.balance)
        assertEquals("27-12-2027", parsedSkitto.expiry)

        val ryzeReply = """
            My Number:
            01411304001

            Balance: 1.6 TK;
            EXP:01-04-2027;

            Left: 54 Min 30 Sec,
            7.19 GB,

            1)Detail Balance
            0:BACK 00:HOME
        """.trimIndent()
        assertTrue(AirtelUssdDialogAnalyzer.isLikelyBalanceSummary(ryzeReply, BdSimOperator.RYZE))
        val parsedRyze = SimBalanceParser.parse(ryzeReply, parsePacks = true)
        assertEquals("1.6", parsedRyze.balance)
        assertEquals("01-04-2027", parsedRyze.expiry)
        assertEquals("54", parsedRyze.minutes)
        assertEquals("7.19 GB", parsedRyze.dataPack)

        val ryzeNoColon = "Balance: 1.6 TK;\nEXP01-04-2027;\nLeft: 54 Min 30 Sec,\n7.19 GB,"
        val parsedRyzeNoColon = SimBalanceParser.parse(ryzeNoColon, parsePacks = true)
        assertEquals("01-04-2027", parsedRyzeNoColon.expiry)

        val blOfferMenu = "1)5GB-7 Days-50TK\n2)150MIN-30 Days-97Tk"
        assertFalse(AirtelUssdDialogAnalyzer.isLikelyBalanceSummary(blOfferMenu, BdSimOperator.BANGLALINK))
    }

    @Test
    fun resolveActiveCallStatusLabel_hidesConnectedAndDuplicateCallingViaText() {
        assertEquals(
            "Calling…",
            com.clros.ui.screens.resolveActiveCallStatusLabel(
                phase = CallPhase.OUTGOING_CALLING,
                statusDetail = "Calling via Teletalk…",
                onHoldLabel = "On hold"
            )
        )
        assertEquals(
            "Calling…",
            com.clros.ui.screens.resolveActiveCallStatusLabel(
                phase = CallPhase.OUTGOING_CALLING,
                statusDetail = "",
                onHoldLabel = "On hold"
            )
        )
        assertEquals(
            "Ringing…",
            com.clros.ui.screens.resolveActiveCallStatusLabel(
                phase = CallPhase.OUTGOING_CALLING,
                statusDetail = "Ringing…",
                onHoldLabel = "On hold"
            )
        )
        assertEquals(
            "",
            com.clros.ui.screens.resolveActiveCallStatusLabel(
                phase = CallPhase.CONNECTED,
                statusDetail = "Connected",
                onHoldLabel = "On hold"
            )
        )
        assertEquals(
            "On hold",
            com.clros.ui.screens.resolveActiveCallStatusLabel(
                phase = CallPhase.ON_HOLD,
                statusDetail = "Held by remote",
                onHoldLabel = "On hold"
            )
        )
    }

    @Test
    fun sipNotificationFormatting_supportsHidingMaskedUsername() {
        assertEquals(
            "09649****69 • Bangla Call",
            com.clros.sip.SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644269",
                providerName = "Bangla Call",
                displayMode = com.clros.data.SipNotificationDisplayMode.PROVIDER_NAME,
                hideUsername = false
            )
        )
        assertEquals(
            "Bangla Call",
            com.clros.sip.SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644269",
                providerName = "Bangla Call",
                displayMode = com.clros.data.SipNotificationDisplayMode.PROVIDER_NAME,
                hideUsername = true
            )
        )
        assertEquals(
            "৳25.50",
            com.clros.sip.SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644269",
                providerName = "Bangla Call",
                balanceText = "৳25.50",
                displayMode = com.clros.data.SipNotificationDisplayMode.BALANCE,
                hideUsername = true
            )
        )
        assertEquals(
            "",
            com.clros.sip.SipForegroundService.formatSingleAccountNotificationBody(
                username = "09649644269",
                providerName = "Bangla Call",
                displayMode = com.clros.data.SipNotificationDisplayMode.OFF,
                hideUsername = true
            )
        )
        assertEquals(
            "Office (Bangla Call) • Online",
            com.clros.sip.SipForegroundService.formatMultiAccountExpandedRow(
                displayName = "Office",
                username = "09649644269",
                providerName = "Bangla Call",
                statusLabel = "Online",
                displayMode = com.clros.data.SipNotificationDisplayMode.PROVIDER_NAME,
                hideUsername = true
            )
        )
        assertEquals(
            "Office • Online",
            com.clros.sip.SipForegroundService.formatMultiAccountExpandedRow(
                displayName = "Office",
                username = "09649644269",
                providerName = "Bangla Call",
                statusLabel = "Online",
                displayMode = com.clros.data.SipNotificationDisplayMode.OFF,
                hideUsername = true
            )
        )
    }
}
