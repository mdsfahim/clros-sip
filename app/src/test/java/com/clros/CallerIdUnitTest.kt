package com.clros

import android.app.Application
import com.clros.callerid.CallerIdApiClient
import com.clros.callerid.CallerIdApiLookupResult
import com.clros.callerid.CallerIdClientConfig
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdPrefs
import com.clros.callerid.CallerIdRepository
import com.clros.callerid.CallerIdSessionTokenValidator
import com.clros.callerid.CallerIdUtils
import com.clros.callerid.SpamHandlingMode
import com.clros.sip.CallOverlayController
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.telecom.CLrosCallScreeningService
import com.clros.telecom.CLrosCallScreeningService.Companion.ScreeningDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CallerIdUnitTest {

    @Test
    fun sipUriAndBangladeshVariantsShareCanonicalKey() {
        val fromSip = CallerIdUtils.extractNumberFromSipOrSim("sip:01712345678@sip.example.com")
        assertEquals("01712345678", fromSip)

        val keyLocal = CallerIdUtils.canonicalKey("01712345678", "BD")
        val keyNoPlus = CallerIdUtils.canonicalKey("8801712345678", "BD")
        val keyE164 = CallerIdUtils.canonicalKey("+8801712345678", "BD")

        assertEquals("+8801712345678", keyLocal)
        assertEquals("+8801712345678", keyNoPlus)
        assertEquals("+8801712345678", keyE164)

        val candidates = CallerIdUtils.lookupCandidateKeys("sip:+8801712345678@pbx.bd", "BD")
        assertTrue(candidates.contains("+8801712345678"))
        assertTrue(candidates.contains("bd:01712345678"))
        assertTrue(candidates.contains("d10:1712345678"))
    }

    @Test
    fun otpNormalizationAndValidationWork() {
        assertEquals("1712345678", CallerIdUtils.normalizeNumberForOtp("01712-345 678"))
        assertTrue(CallerIdUtils.isValidOtp("123456"))
        assertFalse(CallerIdUtils.isValidOtp("12ab"))
        assertFalse(CallerIdUtils.isValidOtp("12"))
    }

    @Test
    fun parseSearchResponseExtractsCallerNameAddressAndSpamMetadata() {
        val json = """
            {
              "data": [
                {
                  "name": "Loan Offer Center",
                  "image": "https://cdn.example.com/avatar.jpg",
                  "addresses": [
                    {"city": "Dhaka", "countryCode": "BD"}
                  ],
                  "spamInfo": {
                    "spamScore": 42,
                    "spamType": "TOP_SPAMMER"
                  }
                }
              ]
            }
        """.trimIndent()

        val result = CallerIdApiClient.parseSearchResponse(
            jsonStr = json,
            rawHandle = "01799887766",
            extractedPhone = "01799887766",
            defaultRegionIso = "BD"
        )
        assertTrue(result is CallerIdApiLookupResult.Success)
        val entry = (result as CallerIdApiLookupResult.Success).entry
        assertEquals("+8801799887766", entry.normalizedKey)
        assertEquals("Loan Offer Center", entry.callerName)
        assertEquals("Dhaka, Bangladesh", entry.address)
        assertTrue(entry.isSpam)
        assertEquals(42, entry.spamScore)
        assertEquals("TOP_SPAMMER", entry.spamType)
    }

    @Test
    fun parseSearchResponseReturnsNotFoundWhenEmpty() {
        val result = CallerIdApiClient.parseSearchResponse(
            jsonStr = """{"data": []}""",
            rawHandle = "01711112222",
            extractedPhone = "01711112222",
            defaultRegionIso = "BD"
        )
        assertTrue(result is CallerIdApiLookupResult.NotFound)
    }

    @Test
    fun screeningDecisionRespectsSpamModesAndContactSafety() {
        // Blocked numbers always reject
        assertEquals(
            ScreeningDecision.BLOCK,
            CLrosCallScreeningService.decideScreeningAction(
                isBlocked = true,
                isSavedContact = true,
                isSpam = false,
                mode = SpamHandlingMode.WARN
            )
        )
        // Saved contacts are never silenced or auto-blocked as spam
        assertEquals(
            ScreeningDecision.ALLOW,
            CLrosCallScreeningService.decideScreeningAction(
                isBlocked = false,
                isSavedContact = true,
                isSpam = true,
                mode = SpamHandlingMode.AUTO_BLOCK
            )
        )
        // Unknown spam follows user mode
        assertEquals(
            ScreeningDecision.ALLOW,
            CLrosCallScreeningService.decideScreeningAction(
                isBlocked = false,
                isSavedContact = false,
                isSpam = true,
                mode = SpamHandlingMode.WARN
            )
        )
        assertEquals(
            ScreeningDecision.SILENCE,
            CLrosCallScreeningService.decideScreeningAction(
                isBlocked = false,
                isSavedContact = false,
                isSpam = true,
                mode = SpamHandlingMode.SILENCE
            )
        )
        assertEquals(
            ScreeningDecision.BLOCK,
            CLrosCallScreeningService.decideScreeningAction(
                isBlocked = false,
                isSavedContact = false,
                isSpam = true,
                mode = SpamHandlingMode.AUTO_BLOCK
            )
        )
    }

    @Test
    fun prefetchSelectorSkipsSavedContactsCachedAndDuplicateNumbers() {
        val visible = listOf(
            "01711111111", // saved contact -> skip
            "01722222222", // cached -> skip
            "01733333333", // recently attempted -> skip
            "01744444444", // unknown -> keep
            "+8801744444444", // duplicate canonical -> skip
            "123" // too short -> skip
        )
        val selected = CallerIdRepository.selectUnknownHandlesForPrefetch(
            visibleHandles = visible,
            countryIso = "BD",
            isLoggedIn = true,
            autoLookupEnabled = true,
            isContact = { it == "01711111111" },
            isCached = { it == "01722222222" },
            isRecentlyAttempted = { it == "01733333333" }
        )
        assertEquals(listOf("01744444444"), selected)

        val disabled = CallerIdRepository.selectUnknownHandlesForPrefetch(
            visibleHandles = visible,
            countryIso = "BD",
            isLoggedIn = true,
            autoLookupEnabled = false,
            isContact = { false },
            isCached = { false },
            isRecentlyAttempted = { false }
        )
        assertTrue(disabled.isEmpty())
    }

    @Test
    fun resolveCallerDisplayPrioritizesSavedContactsOverCallerIdCache() {
        val cached = CallerIdEntry(
            normalizedKey = "+8801712345678",
            displayNumber = "01712345678",
            callerName = "Unknown Caller Name",
            isSpam = true,
            spamScore = 15
        )
        val savedDisplay = CallerIdRepository.resolveCallerDisplay(
            savedContactName = "Mom",
            cachedEntry = cached,
            locallyMarkedSpam = false
        )
        assertEquals("Mom", savedDisplay?.name)
        assertFalse(savedDisplay?.isFromCallerId == true)
        assertFalse(savedDisplay?.isSpam == true)

        val unknownDisplay = CallerIdRepository.resolveCallerDisplay(
            savedContactName = null,
            cachedEntry = cached,
            locallyMarkedSpam = false
        )
        assertEquals("Unknown Caller Name", unknownDisplay?.name)
        assertTrue(unknownDisplay?.isFromCallerId == true)
        assertTrue(unknownDisplay?.isSpam == true)
    }

    @Test
    fun clientSecretNormalizationAndValidationHandlesQuotesAndPlaceholders() {
        assertFalse(CallerIdApiClient.isValidClientSecret(null))
        assertFalse(CallerIdApiClient.isValidClientSecret(""))
        assertFalse(CallerIdApiClient.isValidClientSecret("   "))
        assertFalse(CallerIdApiClient.isValidClientSecret("your_truecaller_client_secret_here"))
        assertFalse(CallerIdApiClient.isValidClientSecret("\"your_truecaller_client_secret_here\""))

        assertEquals("abc123_XYZ", CallerIdApiClient.normalizeClientSecret("  \"abc123_XYZ\" \r\n"))
        assertEquals("abc123_XYZ", CallerIdApiClient.normalizeClientSecret("'abc123_XYZ'"))
        assertTrue(CallerIdApiClient.isValidClientSecret("  \"abc123_XYZ\"\n"))
    }

    @Test
    fun callerIdCacheEntryEnforcesSevenDayFreshnessWindow() {
        val baseTime = 1_700_000_000_000L
        val entry = CallerIdEntry(
            normalizedKey = "+8801712345678",
            displayNumber = "+8801712345678",
            callerName = "Tanvir Ahmed",
            updatedAtMs = baseTime
        )

        // Fresh at 6 days 23 hours
        val justBeforeSevenDays = baseTime + CallerIdEntry.CACHE_TTL_MS - 3_600_000L
        assertTrue(entry.isFresh(justBeforeSevenDays))

        // Stale at exactly 7 days
        val atSevenDays = baseTime + CallerIdEntry.CACHE_TTL_MS
        assertFalse(entry.isFresh(atSevenDays))
    }

    @Test
    fun selectHandlesForPrefetchIncludesSavedContactsWhenEnabledAndSkipsFreshCache() {
        val selected = CallerIdRepository.selectHandlesForPrefetch(
            visibleHandles = listOf("01711111111", "01822222222", "+8801711111111", "01933333333"),
            countryIso = "BD",
            isLoggedIn = true,
            autoLookupEnabled = true,
            includeSavedContacts = true,
            isContact = { it == "01711111111" },
            isFreshlyCached = { it == "01822222222" },
            isRecentlyAttempted = { false }
        )
        // Saved contact 01711111111 is included (deduplicated against +8801711111111),
        // freshly cached 01822222222 is skipped, uncached 01933333333 is included.
        assertEquals(listOf("01711111111", "01933333333"), selected)
    }

    @Test
    fun savedContactCallStateAndFloatingOverlayExposeTruecallerNameWithoutDuplicatingUnsaved() {
        val savedCall = CallUiState(
            phase = CallPhase.OUTGOING_CALLING,
            remoteNumber = "+8801712345678",
            displayName = "Mom",
            isCallerIdName = false,
            callerIdName = "Fatema Begum",
            callerIdAddress = "Dhaka, Bangladesh"
        )
        assertEquals("Mom", savedCall.title)
        assertEquals("Fatema Begum", savedCall.secondaryCallerIdName)
        assertTrue(CallOverlayController.formatMetaSubtitle(savedCall).contains("ID · Fatema Begum"))
        assertTrue(CallOverlayController.formatTerminalMetaLine(savedCall).contains("ID:Fatema Begum"))

        val unsavedCall = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            remoteNumber = "+8801799999999",
            displayName = "Rahim Uddin",
            isCallerIdName = true,
            callerIdName = "Rahim Uddin"
        )
        assertEquals("Rahim Uddin", unsavedCall.title)
        assertEquals("", unsavedCall.secondaryCallerIdName)
        assertFalse(CallOverlayController.formatMetaSubtitle(unsavedCall).contains("ID · "))
    }

    @Test
    fun generatedOnboardingDeviceIdsAreSixteenCharAlphanumericAndDistinct() {
        val id1 = CallerIdPrefs.generateRandomDeviceId()
        val id2 = CallerIdPrefs.generateRandomDeviceId()
        assertEquals(16, id1.length)
        assertEquals(16, id2.length)
        assertTrue(id1.all { it in '0'..'9' || it in 'a'..'z' })
        assertTrue(id2.all { it in '0'..'9' || it in 'a'..'z' })
        assertTrue(id1 != id2)
    }

    @Test
    fun clientConfigFormatsUserAgentsAndValidatesVersions() {
        val defaults = CallerIdClientConfig()
        assertFalse(defaults.isCustom)
        assertEquals("Truecaller/26.51.5 (Android;16)", defaults.onboardingUserAgent())
        assertEquals("Truecaller/26.51.5 (Android;16)", defaults.searchUserAgent())
        assertEquals("Truecaller/26.51.5 (Android;16)", CallerIdApiClient.FALLBACK_SEARCH_USER_AGENT)
        assertEquals(Triple(26, 51, 5), defaults.parseOnboardingVersionTriple())

        assertEquals(null, CallerIdClientConfig.validate("26.51.5", "26.50.6", "16"))
        assertTrue(CallerIdClientConfig.validate("bad", "26.51.5", "16") != null)
        assertTrue(CallerIdClientConfig.validate("26.51.5", "26.51", "16") != null)
        assertTrue(CallerIdClientConfig.validate("26.51.5", "26.51.5", "5") != null)

        val fallback = CallerIdClientConfig.fromStored("bad", null, "99")
        assertEquals(CallerIdClientConfig.DEFAULT_ONBOARDING_VERSION, fallback.onboardingVersion)
        assertEquals(CallerIdClientConfig.DEFAULT_SEARCH_VERSION, fallback.searchVersion)
        assertEquals(CallerIdClientConfig.DEFAULT_ANDROID_OS_VERSION, fallback.androidOsVersion)

        val custom = CallerIdClientConfig.fromStored("26.52.1", "26.52.1", "15")
        assertTrue(custom.isCustom)
    }

    @Test
    fun detectsHttp426AndBody42601AsUpgradeRequired() {
        assertTrue(CallerIdApiClient.isUpgradeRequiredResponse(426, ""))
        assertTrue(
            CallerIdApiClient.isUpgradeRequiredResponse(
                400,
                """{"status":42601,"message":"Client must be upgraded"}"""
            )
        )
        assertFalse(
            CallerIdApiClient.isUpgradeRequiredResponse(
                401,
                """{"status":40101,"message":"Unauthorized"}"""
            )
        )
        val formatted = CallerIdApiClient.formatUpgradeRequiredMessage(
            """{"status":42601,"message":"Client must be upgraded"}"""
        )
        assertEquals("HTTP 426 · Session safe · Update client version", formatted)
    }

    @Test
    fun manualSessionTokenValidatorRejectsBlankWhitespaceAndShortValues() {
        assertTrue(CallerIdSessionTokenValidator.validate("") != null)
        assertTrue(CallerIdSessionTokenValidator.validate("short") != null)
        assertTrue(CallerIdSessionTokenValidator.validate("valid_length token_here") != null)
        assertEquals(null, CallerIdSessionTokenValidator.validate("  a1i0c--valid-installation-id-123  "))
        assertEquals(
            "a1i0c--valid-installation-id-123",
            CallerIdSessionTokenValidator.normalize("  a1i0c--valid-installation-id-123\n")
        )
    }
}
