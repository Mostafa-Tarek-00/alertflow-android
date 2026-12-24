package io.github.mostafatarek00.alertflow.audio

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Keeps alerts quiet during phone calls without losing them: they ring once the call is over. */
class CallGate(private val callActive: StateFlow<Boolean>) {

    val isCallActive: Boolean
        get() = callActive.value

    /**
     * Runs [ring] until it finishes. A phone call cancels it, and it starts again after the call.
     *
     * @param onHold runs when a call has silenced the alert, or kept it from starting.
     * @param onCallEnded runs right after the call, before the short wait for the phone to leave the ear.
     */
    suspend fun ringOutsideCalls(
        onHold: suspend () -> Unit,
        onCallEnded: suspend () -> Unit,
        ring: suspend () -> Unit,
    ) {
        if (isCallActive) holdUntilCallEnds(onHold, onCallEnded)
        while (!finishesBeforeACall(ring)) holdUntilCallEnds(onHold, onCallEnded)
    }

    private suspend fun holdUntilCallEnds(onHold: suspend () -> Unit, onCallEnded: suspend () -> Unit) {
        onHold()
        do {
            callActive.first { active -> !active }
            onCallEnded()
            delay(RESUME_DELAY_MS)
        } while (isCallActive)
    }

    private suspend fun finishesBeforeACall(ring: suspend () -> Unit): Boolean = coroutineScope {
        val ringing = launch { ring() }
        val watcher = launch {
            callActive.first { active -> active }
            ringing.cancel()
        }
        ringing.join()
        watcher.cancel()
        !ringing.isCancelled
    }

    companion object {
        const val RESUME_DELAY_MS = 3_000L
    }
}
