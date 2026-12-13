package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.recorder.daemon.Protocol

/** What the carrier does with a call nobody answers, as far as the phone can tell. */
sealed interface ForwardingState {
    /** The phone (Android 12 or older) or the carrier would not say. */
    data object Unsupported : ForwardingState

    /** The recorder is not running, so nothing could be asked. */
    data object Unavailable : ForwardingState

    data object NotActive : ForwardingState

    /** Unanswered calls go to [number] after [timerSeconds] of ringing. */
    data class Active(val number: String, val timerSeconds: Int) : ForwardingState
}

/** What to do so Parlo's call assistant answers before the carrier's voicemail. */
sealed interface CarrierAdvice {
    /** The assistant answers first; nothing to do. */
    data object Fine : CarrierAdvice

    /** Let the carrier wait [seconds] before it forwards. */
    data class RaiseTimer(val seconds: Int) : CarrierAdvice

    /** The carrier's timer cannot go high enough, so have the assistant answer after [seconds]. */
    data class LowerRing(val seconds: Int) : CarrierAdvice

    /** The timer is so short that the assistant cannot beat it; switch the carrier's forwarding off. */
    data object TurnOff : CarrierAdvice
}

/**
 * Whether the carrier's voicemail will answer before Parlo's assistant, and what to change.
 *
 * Both start counting at the first ring, but they differ by a second or two (the carrier counts
 * from when the network rings, Parlo from when Android reports it), so the assistant needs a
 * [MARGIN_SECONDS] lead to be sure.
 */
object CarrierVoicemail {
    const val MARGIN_SECONDS = 3

    /** The timers a carrier accepts: 5 to 30 in steps of 5. */
    val TIMER_SECONDS: IntProgression = Protocol.MIN_NO_REPLY_SECONDS..Protocol.MAX_NO_REPLY_SECONDS step
        Protocol.NO_REPLY_STEP_SECONDS

    fun carrierWins(timerSeconds: Int, ringSeconds: Int): Boolean = timerSeconds <= ringSeconds + MARGIN_SECONDS

    fun advise(state: ForwardingState, ringSeconds: Int): CarrierAdvice {
        if (state !is ForwardingState.Active || !carrierWins(state.timerSeconds, ringSeconds)) {
            return CarrierAdvice.Fine
        }
        val longest = TIMER_SECONDS.last
        if (longest > ringSeconds + MARGIN_SECONDS) return CarrierAdvice.RaiseTimer(longest)
        // Rounded down to the ring slider's steps of 5.
        val lowered = (state.timerSeconds - MARGIN_SECONDS) / TIMER_SECONDS.step * TIMER_SECONDS.step
        return if (lowered >= CallAssistantSettings.MIN_RING_SECONDS) {
            CarrierAdvice.LowerRing(lowered)
        } else {
            CarrierAdvice.TurnOff
        }
    }
}
