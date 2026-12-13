package io.github.alokdebnath.parlo.core.telecom

import android.telecom.Call
import android.telecom.VideoProfile
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallState
import java.util.IdentityHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The single owner of the calls Telecom hands to Parlo.
 *
 * Parlo's InCallService feeds it ([onCallAdded], [onCallRemoved], [onAudioChanged],
 * [onCanAddCallChanged]) and lends it an [InCallBridge] for the actions only the service can do.
 * Screens read [state] and act through the methods here, by call id.
 */
@Singleton
class CallController @Inject constructor(private val accounts: PhoneAccounts) {
    // Replaced, never mutated: the call assistant answers and hangs up from a background thread, while
    // Telecom adds and removes calls on the main one.
    @Volatile private var calls = emptyMap<String, Call>()

    // The maps below are only used on the main thread.
    private val idOf = IdentityHashMap<Call, String>()
    private val postDialWaits = mutableMapOf<String, String>()
    private var nextId = 0L

    @Volatile private var bridge: InCallBridge? = null

    private val _state = MutableStateFlow(CallsState())
    val state: StateFlow<CallsState> = _state.asStateFlow()

    private val _callScreenVisible = MutableStateFlow(false)

    /** True while the call screen is on screen, so notifications for calls stay quiet. */
    val callScreenVisible: StateFlow<Boolean> = _callScreenVisible.asStateFlow()

    fun setCallScreenVisible(visible: Boolean) {
        _callScreenVisible.value = visible
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
        override fun onChildrenChanged(call: Call, children: List<Call>) = publish()
        override fun onParentChanged(call: Call, parent: Call?) = publish()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: List<Call>) = publish()

        override fun onPostDialWait(call: Call, remainingPostDialSequence: String) {
            idOf[call]?.let { postDialWaits[it] = remainingPostDialSequence }
            publish()
        }
    }

    // region Fed by the InCallService

    fun attach(bridge: InCallBridge) {
        this.bridge = bridge
    }

    fun detach(bridge: InCallBridge) {
        if (this.bridge === bridge) this.bridge = null
    }

    fun onCallAdded(call: Call) {
        val id = "call-${nextId++}"
        idOf[call] = id
        calls += id to call
        call.registerCallback(callback)
        publish()
    }

    fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        idOf.remove(call)?.let {
            calls -= it
            postDialWaits.remove(it)
        }
        publish()
    }

    fun onAudioChanged(audio: CallAudio) = _state.update { it.copy(audio = audio) }

    fun onCanAddCallChanged(canAddCall: Boolean) = _state.update { it.copy(canAddCall = canAddCall) }

    // endregion

    // region Actions

    fun answer(id: String) {
        calls[id]?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /** Declines a ringing call, optionally sending [message] by text. */
    fun reject(id: String, message: String? = null) {
        calls[id]?.reject(message != null, message)
    }

    fun hangUp(id: String) {
        calls[id]?.disconnect()
    }

    /** Ends the foreground call, then answers the ringing one. */
    fun endAndAnswer(ringingId: String) {
        _state.value.foreground?.let { hangUp(it.id) }
        answer(ringingId)
    }

    fun hold(id: String) {
        calls[id]?.hold()
    }

    fun unhold(id: String) {
        calls[id]?.unhold()
    }

    fun playDtmf(id: String, digit: Char) {
        calls[id]?.playDtmfTone(digit)
    }

    fun stopDtmf(id: String) {
        calls[id]?.stopDtmfTone()
    }

    /** Sends (or drops) the digits after a `;` in the dialled number. */
    fun continuePostDial(id: String, proceed: Boolean) {
        postDialWaits.remove(id)
        calls[id]?.postDialContinue(proceed)
        publish()
    }

    /** Merges the foreground and held calls into a conference, or adds to an existing one. */
    fun merge() {
        val state = _state.value
        val foreground = state.foreground?.let { calls[it.id] } ?: return
        val details = foreground.details
        when {
            details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) -> foreground.mergeConference()
            else -> state.held?.let { calls[it.id] }?.let(foreground::conference)
        }
    }

    /** Swaps the foreground call and the held call. */
    fun swap() {
        val state = _state.value
        val foreground = state.foreground?.let { calls[it.id] } ?: return
        if (foreground.details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE)) {
            foreground.swapConference()
        } else {
            state.held?.let { unhold(it.id) }
        }
    }

    /** Takes one person out of a conference into a private call. */
    fun separate(childId: String) {
        calls[childId]?.splitFromConference()
    }

    fun selectAccount(id: String, accountId: String, remember: Boolean) {
        val handle = accounts.handle(accountId) ?: return
        calls[id]?.phoneAccountSelected(handle, remember)
    }

    fun setMuted(muted: Boolean) {
        bridge?.setMuted(muted)
    }

    fun setRoute(route: AudioRoute) {
        bridge?.setRoute(route)
    }

    /** Speaker on, or back to the earpiece (or the headset, if one is connected). */
    fun toggleSpeaker() {
        val audio = _state.value.audio
        val target = if (audio.route == AudioRoute.Speaker) {
            audio.available.firstOrNull { it == AudioRoute.WiredHeadset } ?: AudioRoute.Earpiece
        } else {
            AudioRoute.Speaker
        }
        setRoute(target)
    }

    // endregion

    private fun publish() = _state.update { current ->
        current.copy(
            calls = calls.map { (id, call) ->
                call.toOngoingCall(
                    id = id,
                    idOf = { idOf[it] },
                    postDialWait = postDialWaits[id],
                    account = call.details.accountHandle?.let(accounts::describe),
                )
            },
        )
    }
}

/** What only the bound InCallService can do; Parlo's service implements it. */
interface InCallBridge {
    fun setMuted(muted: Boolean)
    fun setRoute(route: AudioRoute)
}

internal fun Call.Details.can(capability: Int) = (callCapabilities and capability) == capability
