package com.clros

import com.clros.sip.DtmfDialPolicy
import com.clros.sip.SerializedDtmfQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DtmfDialPolicyTest {

    @Test
    fun normalizeDtmfDigitValidatesAndNormalizesStandardSymbols() {
        for (c in "0123456789*#ABCD") {
            assertEquals(c, DtmfDialPolicy.normalizeDtmfDigit(c))
        }
        assertEquals('A', DtmfDialPolicy.normalizeDtmfDigit('a'))
        assertEquals('D', DtmfDialPolicy.normalizeDtmfDigit('d'))
        assertNull(DtmfDialPolicy.normalizeDtmfDigit('+'))
        assertNull(DtmfDialPolicy.normalizeDtmfDigit(' '))
        assertNull(DtmfDialPolicy.normalizeDtmfDigit('x'))
    }

    @Test
    fun isTelephoneEventMimeIdentifiesRfc2833PayloadsOnly() {
        assertTrue(DtmfDialPolicy.isTelephoneEventMime("telephone-event"))
        assertTrue(DtmfDialPolicy.isTelephoneEventMime("TELEPHONE-EVENT"))
        assertTrue(DtmfDialPolicy.isTelephoneEventMime("  Telephone-Event "))
        assertFalse(DtmfDialPolicy.isTelephoneEventMime("PCMU"))
        assertFalse(DtmfDialPolicy.isTelephoneEventMime("opus"))
        assertFalse(DtmfDialPolicy.isTelephoneEventMime(null))
    }

    @Test
    fun appendEnteredDigitCapsAtMaxLength() {
        var entered = ""
        repeat(30) { idx ->
            entered = DtmfDialPolicy.appendEnteredDigit(entered, ('0' + (idx % 10)))
        }
        assertEquals(DtmfDialPolicy.MAX_ENTERED_DIGITS, entered.length)
        assertEquals("678901234567890123456789", entered)
    }

    @Test
    fun serializedDtmfQueuePlaysRapidTapsSequentiallyWithoutOverlap() = runTest {
        val events = mutableListOf<String>()
        val queue = SerializedDtmfQueue(
            scope = this,
            toneDurationMs = 200L,
            interDigitPauseMs = 70L,
            onStartTone = { digit ->
                events.add("start:$digit@${testScheduler.currentTime}")
                true
            },
            onStopTone = {
                events.add("stop@${testScheduler.currentTime}")
            }
        )

        // Rapidly enqueue 3 digits at t=0
        assertTrue(queue.enqueue('1'))
        assertTrue(queue.enqueue('2'))
        assertTrue(queue.enqueue('#'))
        assertFalse(queue.enqueue('z'))

        advanceUntilIdle()

        assertEquals(
            listOf(
                "start:1@0",
                "stop@200",
                "start:2@270",
                "stop@470",
                "start:#@540",
                "stop@740"
            ),
            events
        )
    }

    @Test
    fun serializedDtmfQueueClearAndStopCancelsPendingAndStopsActiveTone() = runTest {
        val events = mutableListOf<String>()
        val queue = SerializedDtmfQueue(
            scope = this,
            toneDurationMs = 200L,
            interDigitPauseMs = 70L,
            onStartTone = { digit ->
                events.add("start:$digit")
                true
            },
            onStopTone = {
                events.add("stop")
            }
        )

        queue.enqueue('5')
        queue.enqueue('6')
        runCurrent()
        advanceTimeBy(80L)
        // Call ends mid-tone
        queue.clearAndStop()
        advanceUntilIdle()

        assertEquals(listOf("start:5", "stop"), events)
    }
}
