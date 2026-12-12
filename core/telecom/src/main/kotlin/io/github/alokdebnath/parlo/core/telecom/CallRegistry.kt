package io.github.alokdebnath.parlo.core.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.VideoProfile
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import java.util.IdentityHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Holds the calls Telecom has handed to Parlo's InCallService and exposes them to the UI.
 *
 * The InCallService calls [onCallAdded] and [onCallRemoved]; screens read [calls] and act
 * through [answer], [reject] and [hangUp].
 */
@Singleton
class CallRegistry @Inject constructor() {
    private val telecomCalls = linkedMapOf<String, Call>()
    private val idOf = IdentityHashMap<Call, String>()
    private var nextId = 0L
    private val _calls = MutableStateFlow<List<OngoingCall>>(emptyList())
    val calls: StateFlow<List<OngoingCall>> = _calls.asStateFlow()

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
    }

    fun onCallAdded(call: Call) {
        val id = "call-${nextId++}"
        idOf[call] = id
        telecomCalls[id] = call
        call.registerCallback(callback)
        publish()
    }

    fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        idOf.remove(call)?.let(telecomCalls::remove)
        publish()
    }

    fun answer(id: String) = telecomCalls[id]?.answer(VideoProfile.STATE_AUDIO_ONLY)

    fun reject(id: String) = telecomCalls[id]?.reject(false, null)

    fun hangUp(id: String) = telecomCalls[id]?.disconnect()

    private fun publish() = _calls.update { telecomCalls.map { (id, call) -> call.toOngoingCall(id) } }
}

private fun Call.toOngoingCall(id: String) = OngoingCall(
    id = id,
    number = details.handle?.schemeSpecificPart.orEmpty(),
    state = currentState().toCallState(),
    direction = if (details.callDirection == Call.Details.DIRECTION_INCOMING) {
        CallDirection.Incoming
    } else {
        CallDirection.Outgoing
    },
)

@Suppress("DEPRECATION") // Call.getState() is the only option below Android 12.
private fun Call.currentState(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) details.state else state

private fun Int.toCallState(): CallState = when (this) {
    Call.STATE_RINGING -> CallState.Ringing
    Call.STATE_DIALING -> CallState.Dialing
    Call.STATE_CONNECTING, Call.STATE_NEW, Call.STATE_SELECT_PHONE_ACCOUNT -> CallState.Connecting
    Call.STATE_ACTIVE -> CallState.Active
    Call.STATE_HOLDING -> CallState.Holding
    Call.STATE_DISCONNECTING -> CallState.Disconnecting
    else -> CallState.Disconnected
}
