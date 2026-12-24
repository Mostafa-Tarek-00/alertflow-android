package io.github.mostafatarek00.alertflow.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallGateTest {

    private val callActive = MutableStateFlow(false)
    private val events = mutableListOf<String>()

    private fun TestScope.startAlert(ring: suspend () -> Unit = { awaitCancellation() }) = launch {
        CallGate(callActive).ringOutsideCalls(
            onHold = { events += "hold" },
            onCallEnded = { events += "call ended" },
            ring = {
                events += "ring"
                ring()
            },
        )
    }

    private fun TestScope.setCall(active: Boolean) {
        callActive.value = active
        runCurrent()
    }

    @Test
    fun `without a call the alert rings once and finishes`() = runTest {
        val alert = startAlert(ring = { delay(500) })
        advanceTimeBy(501)

        assertTrue(alert.isCompleted)
        assertEquals(listOf("ring"), events)
    }

    @Test
    fun `a call silences a ringing alert and it rings again afterwards`() = runTest {
        val alert = startAlert()
        runCurrent()
        assertEquals(listOf("ring"), events)

        setCall(true)
        advanceTimeBy(600_000)
        assertEquals(listOf("ring", "hold"), events)

        setCall(false)
        assertEquals(listOf("ring", "hold", "call ended"), events)
        advanceTimeBy(CallGate.RESUME_DELAY_MS + 1)
        assertEquals(listOf("ring", "hold", "call ended", "ring"), events)
        alert.cancel()
    }

    @Test
    fun `an alert that starts during a call rings after it`() = runTest {
        callActive.value = true
        val alert = startAlert(ring = { delay(500) })
        advanceTimeBy(60_000)
        assertEquals(listOf("hold"), events)

        setCall(false)
        advanceTimeBy(CallGate.RESUME_DELAY_MS + 501)
        assertEquals(listOf("hold", "call ended", "ring"), events)
        assertTrue(alert.isCompleted)
    }

    @Test
    fun `a new call right after the first keeps the alert quiet`() = runTest {
        callActive.value = true
        val alert = startAlert()
        runCurrent()

        setCall(false)
        advanceTimeBy(CallGate.RESUME_DELAY_MS / 2)
        setCall(true)
        advanceTimeBy(60_000)
        assertFalse("ring" in events)

        setCall(false)
        advanceTimeBy(CallGate.RESUME_DELAY_MS + 1)
        assertEquals(1, events.count { it == "ring" })
        alert.cancel()
    }

    @Test
    fun `an alert stopped during the call stays quiet after it`() = runTest {
        val alert = startAlert()
        runCurrent()
        setCall(true)

        alert.cancel()
        setCall(false)
        advanceTimeBy(60_000)

        assertEquals(listOf("ring", "hold"), events)
    }

    @Test
    fun `an alert that already finished does not come back after a later call`() = runTest {
        startAlert(ring = { delay(500) })
        advanceTimeBy(501)

        setCall(true)
        setCall(false)
        advanceTimeBy(60_000)

        assertEquals(listOf("ring"), events)
    }
}
