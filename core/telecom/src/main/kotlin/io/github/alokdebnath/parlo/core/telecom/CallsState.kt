package io.github.alokdebnath.parlo.core.telecom

import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.isLive

/** Everything the call screen needs from Telecom, in one snapshot. */
data class CallsState(
    val calls: List<OngoingCall> = emptyList(),
    val audio: CallAudio = CallAudio(),
    val canAddCall: Boolean = false,
) {
    private val OngoingCall.topLevel: Boolean get() = parentId == null && isLive

    /** A call waiting to be answered. */
    val incoming: OngoingCall? get() = calls.firstOrNull { it.topLevel && it.state == CallState.Ringing }

    /** The call in the foreground: connected, connecting or being dialled. */
    val foreground: OngoingCall?
        get() = calls.firstOrNull {
            it.topLevel && (
                it.state == CallState.Active ||
                    it.state == CallState.Dialing ||
                    it.state == CallState.Connecting ||
                    it.state == CallState.SelectingAccount
                )
        }

    /** A call on hold behind [foreground]. */
    val held: OngoingCall? get() = calls.firstOrNull { it.topLevel && it.state == CallState.Holding }

    val hasLiveCalls: Boolean get() = calls.any { it.topLevel }

    fun call(id: String): OngoingCall? = calls.firstOrNull { it.id == id }

    fun childrenOf(conference: OngoingCall): List<OngoingCall> = conference.childIds.mapNotNull(::call)
}
