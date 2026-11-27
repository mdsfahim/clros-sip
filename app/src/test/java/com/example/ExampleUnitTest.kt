package com.example

import android.media.MediaRecorder
import com.example.telecom.OemRecordingHelper
import com.example.telecom.OemRomFamily
import com.example.telecom.SimRecordAudioSource
import com.example.telecom.TelecomHelper
import com.example.telecom.TelecomSimInfo
import com.example.ui.screens.LaunchLogoTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    }

    @Test
    fun oemRecordingHelper_skipsPrivilegedSourcesInUnprivilegedAutoMode() {
        val unprivileged = OemRecordingHelper.preferredAudioSources(
            romFamily = OemRomFamily.COLOR_OS,
            selectedSource = SimRecordAudioSource.AUTO,
            hasPrivilegedVoiceCallGrant = false
        )
        assertFalse(unprivileged.contains(MediaRecorder.AudioSource.VOICE_CALL))
        assertFalse(unprivileged.contains(MediaRecorder.AudioSource.VOICE_DOWNLINK))

        val privileged = OemRecordingHelper.preferredAudioSources(
            romFamily = OemRomFamily.COLOR_OS,
            selectedSource = SimRecordAudioSource.AUTO,
            hasPrivilegedVoiceCallGrant = true
        )
        assertEquals(MediaRecorder.AudioSource.VOICE_CALL, privileged.first())

        val explicitVoiceCall = OemRecordingHelper.preferredAudioSources(
            romFamily = OemRomFamily.STOCK,
            selectedSource = SimRecordAudioSource.VOICE_CALL,
            hasPrivilegedVoiceCallGrant = false
        )
        assertEquals(MediaRecorder.AudioSource.VOICE_CALL, explicitVoiceCall.first())
    }
}
