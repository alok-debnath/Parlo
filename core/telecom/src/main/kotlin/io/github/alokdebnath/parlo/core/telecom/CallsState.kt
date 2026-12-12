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
    private val topLevel: List<OngoingCall> get() = calls.filter { it.parentId == null && it.isLive }

    /** A call waiting to be answered. */
    val incoming: OngoingCall? get() = topLevel.firstOrNull { it.state == CallState.Ringing }

    /** The call in the foreground: connected, connecting or being dialled. */
    val foreground: OngoingCall?
        get() = topLevel.firstOrNull {
            it.state == CallState.Active ||
                it.state == CallState.Dialing ||
                it.state == CallState.Connecting ||
                it.state == CallState.SelectingAccount
        }

    /** A call on hold behind [foreground]. */
    val held: OngoingCall? get() = topLevel.firstOrNull { it.state == CallState.Holding }

    val hasLiveCalls: Boolean get() = topLevel.isNotEmpty()

    fun call(id: String): OngoingCall? = calls.firstOrNull { it.id == id }

    fun childrenOf(conference: OngoingCall): List<OngoingCall> = conference.childIds.mapNotNull(::call)
}
