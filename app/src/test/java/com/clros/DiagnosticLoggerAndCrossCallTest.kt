package com.clros

import com.clros.diagnostics.DiagnosticErrorLogger
import com.clros.diagnostics.DiagnosticLogSeverity
import com.clros.security.SecureLogger
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.telecom.ActiveCallLineType
import com.clros.telecom.CrossCallCoordinator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class DiagnosticLoggerAndCrossCallTest {

    private lateinit var tempLogFile: File

    @Before
    fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        tempLogFile = File(ctx.cacheDir, "test_error_logs_${System.nanoTime()}.jsonl")
        DiagnosticErrorLogger.resetForTest(enabled = true)
        DiagnosticErrorLogger.setLogFileForTest(tempLogFile)
        CrossCallCoordinator.resetForTest()
    }

    @After
    fun tearDown() {
        DiagnosticErrorLogger.resetForTest(enabled = true)
        CrossCallCoordinator.resetForTest()
        if (tempLogFile.exists()) {
            tempLogFile.delete()
        }
    }

    @Test
    fun sanitizeText_masksPhoneNumbersSipUrisAndCredentials() {
        val raw = "INVITE failed for sip:09649644260@sip.banglacall.com calling +8801712345678 " +
            "Bearer eyJhbGciOiJIUzI1NiJ9.secret {\"password\":\"MyPass123\",\"token\":\"abc999\"}"
        val safe = DiagnosticErrorLogger.sanitizeText(raw)

        assertFalse("SIP username must be masked: $safe", safe.contains("09649644260"))
        assertFalse("Phone number must be masked: $safe", safe.contains("01712345678"))
        assertFalse("Bearer token must be masked: $safe", safe.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse("Password must be masked: $safe", safe.contains("MyPass123"))
        assertTrue("SIP host should remain for diagnostics: $safe", safe.contains("@sip.banglacall.com"))
    }

    @Test
    fun sanitizeText_scrubsTruecallerClientSecretHeadersJsonAndLiteralValue() {
        val fakeSecret = "TcLiveSecret_9xK2mP7qR4vW"
        DiagnosticErrorLogger.setExtraSecretsForTest(listOf(fakeSecret))

        val raw = "Unexpected char in header clientsecret: $fakeSecret | " +
            "client_secret=otherSecretVal123 | " +
            """{"clientsecret":"jsonSecret88","installationId":"inst_tok_abc123","requestId":"req_xyz_789"} """ +
            "raw leakage $fakeSecret"
        val safe = DiagnosticErrorLogger.sanitizeText(raw)

        assertFalse("Literal Truecaller secret must be scrubbed: $safe", safe.contains(fakeSecret))
        assertFalse("client_secret kv must be scrubbed: $safe", safe.contains("otherSecretVal123"))
        assertFalse("clientsecret JSON must be scrubbed: $safe", safe.contains("jsonSecret88"))
        assertFalse("installationId JSON must be scrubbed: $safe", safe.contains("inst_tok_abc123"))
        assertFalse("requestId JSON must be scrubbed: $safe", safe.contains("req_xyz_789"))
    }

    @Test
    fun problemOnlyLogger_ignoresDebugInfoAndCapturesWarningsErrorsCrashes() {
        SecureLogger.d("TestTag", "Normal debug operation succeeded")
        SecureLogger.i("TestTag", "Normal info call connected cleanly")
        assertTrue("Debug/Info must never enter diagnostic logs", DiagnosticErrorLogger.entries.value.isEmpty())

        SecureLogger.w("SipManager", "Registration timeout for sip:09649644260@sip.example.com")
        SecureLogger.e("SipForegroundService", "Foreground promotion failed", IllegalStateException("Blocked"))
        DiagnosticErrorLogger.recordCrash("CrashHandler", "Fatal crash", RuntimeException("Boom 01712345678"))

        val entries = DiagnosticErrorLogger.entries.value
        assertEquals(3, entries.size)
        assertEquals(DiagnosticLogSeverity.CRASH, entries[0].severity)
        assertEquals(DiagnosticLogSeverity.ERROR, entries[1].severity)
        assertEquals(DiagnosticLogSeverity.WARN, entries[2].severity)
        assertFalse(entries[0].message.contains("01712345678"))
        assertFalse(entries[2].message.contains("09649644260"))
        assertTrue(entries[0].stackTrace.contains("RuntimeException"))

        // Reloading from disk preserves persisted entries
        DiagnosticErrorLogger.reloadFromDisk()
        assertEquals(3, DiagnosticErrorLogger.entries.value.size)

        // Disabling toggle prevents new entries while keeping existing ones until cleared
        DiagnosticErrorLogger.setEnabled(null, false)
        SecureLogger.e("TestTag", "Should not be recorded while disabled")
        assertEquals(3, DiagnosticErrorLogger.entries.value.size)

        // Clearing removes entries cleanly
        DiagnosticErrorLogger.clearLogs()
        assertTrue(DiagnosticErrorLogger.entries.value.isEmpty())
    }

    @Test
    fun plainTextReportAndShareFile_generateValidMaskedTxt() {
        val ctx = RuntimeEnvironment.getApplication()
        DiagnosticErrorLogger.recordError("SipManager", "Call failed to +8801712345678", IllegalArgumentException("Bad URI"))

        val report = DiagnosticErrorLogger.buildPlainTextReport(ctx)
        assertTrue(report.contains("CLros Phone - Diagnostic Error & Crash Log"))
        assertTrue(report.contains("[ERROR] [SipManager]"))
        assertFalse(report.contains("01712345678"))

        val txtFile = DiagnosticErrorLogger.createShareableTxtFile(ctx)
        assertTrue(txtFile.exists())
        assertTrue(txtFile.name.endsWith(".txt"))
        assertTrue(txtFile.readText().contains("[ERROR] [SipManager]"))
        txtFile.delete()
    }

    @Test
    fun crossCallCoordinator_handlesConcurrentSimAndSipSafely() {
        val activeSim = CallUiState(
            phase = CallPhase.CONNECTED,
            isSimCall = true,
            remoteNumber = "01711111111",
            displayName = "SIM Caller"
        )
        val incomingSip = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            isSimCall = false,
            remoteNumber = "09649644260",
            displayName = "SIP Caller"
        )

        // Active SIM stays focused while incoming SIP appears as secondary banner
        CrossCallCoordinator.onLineBecameActive(ActiveCallLineType.SIM, otherLineActive = false)
        CrossCallCoordinator.onLineBecameActive(ActiveCallLineType.SIP, otherLineActive = true)

        val stateWhileSimActive = CrossCallCoordinator.resolveState(simCall = activeSim, sipCall = incomingSip)
        assertEquals(ActiveCallLineType.SIM, stateWhileSimActive.focusedLine)
        assertTrue(stateWhileSimActive.hasBothLinesActive)
        assertTrue(stateWhileSimActive.isSecondaryIncomingRinging)
        assertEquals("SIM Caller", stateWhileSimActive.primaryCall.displayName)
        assertNotNull(stateWhileSimActive.secondaryCall)
        assertEquals("SIP Caller", stateWhileSimActive.secondaryCall?.displayName)

        // Overlay arbitration: only SIM may display floating overlay, never both
        assertTrue(CrossCallCoordinator.shouldSimShowOverlay(simActive = true, sipActive = true))
        assertFalse(CrossCallCoordinator.shouldSipShowOverlay(simActive = true, sipActive = true))

        // After switching focus to SIP (SIM held, SIP connected)
        val heldSim = activeSim.copy(phase = CallPhase.ON_HOLD, isOnHold = true)
        val connectedSip = incomingSip.copy(phase = CallPhase.CONNECTED)
        CrossCallCoordinator.focusLine(ActiveCallLineType.SIP)

        val stateAfterSwitch = CrossCallCoordinator.resolveState(simCall = heldSim, sipCall = connectedSip)
        assertEquals(ActiveCallLineType.SIP, stateAfterSwitch.focusedLine)
        assertEquals("SIP Caller", stateAfterSwitch.primaryCall.displayName)
        assertEquals("SIM Caller", stateAfterSwitch.secondaryCall?.displayName)
        assertFalse(CrossCallCoordinator.shouldSimShowOverlay(simActive = true, sipActive = true))
        assertTrue(CrossCallCoordinator.shouldSipShowOverlay(simActive = true, sipActive = true))

        // When SIP ends, SIM automatically becomes sole primary with no secondary
        val stateAfterSipEnds = CrossCallCoordinator.resolveState(simCall = heldSim, sipCall = CallUiState())
        assertEquals(ActiveCallLineType.SIM, stateAfterSipEnds.focusedLine)
        assertEquals("SIM Caller", stateAfterSipEnds.primaryCall.displayName)
        assertNull(stateAfterSipEnds.secondaryCall)
    }
}
