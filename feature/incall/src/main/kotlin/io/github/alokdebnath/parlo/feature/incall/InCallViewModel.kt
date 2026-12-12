package io.github.alokdebnath.parlo.feature.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.model.isLive
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.ActiveRecording
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import io.github.alokdebnath.parlo.core.recording.CallRecording
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.core.telecom.PhoneAccounts
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InCallUiState(
    val calls: CallsState = CallsState(),
    val callers: Map<String, CallerInfo> = emptyMap(),
    val settings: CallSettings = CallSettings(),
    val accounts: List<PhoneAccount> = emptyList(),
    /** The last call seen, kept to show "Call ended" after Telecom drops it. */
    val lastCall: OngoingCall? = null,
    /** The call being recorded, if any. */
    val recordingCallId: String? = null,
    /** When recording of [recordingCallId] started, for the timer in the recording pill. */
    val recordingStartedAt: Long? = null,
    /** False in builds without the recorder. */
    val canRecord: Boolean = false,
    /** False in builds without the call assistant. */
    val canAssist: Boolean = false,
    /** The call the assistant is taking a message on, if any. */
    val assisting: ActiveAssistance? = null,
    /** True after Call back, until the new call shows up: keeps the ended screen from closing. */
    val dialing: Boolean = false,
) {
    fun caller(call: OngoingCall): CallerInfo = callers[call.number] ?: CallerInfo.unknown(call.number)
}

private const val DIALING_TIMEOUT_MILLIS = 5_000L

private data class Extras(
    val accounts: List<PhoneAccount>,
    val recording: ActiveRecording?,
    val assisting: ActiveAssistance?,
    val dialing: Boolean,
)

@HiltViewModel
class InCallViewModel @Inject constructor(
    private val controller: CallController,
    private val callerInfo: CallerInfoRepository,
    settings: SettingsRepository,
    private val phoneAccounts: PhoneAccounts,
    private val callRecorder: CallRecording,
    private val callAssistance: CallAssistance,
    private val callPlacer: CallPlacer,
) : ViewModel() {
    private val callers = MutableStateFlow<Map<String, CallerInfo>>(emptyMap())
    private val lastCall = MutableStateFlow<OngoingCall?>(null)
    private val accounts = MutableStateFlow<List<PhoneAccount>>(emptyList())
    private val dialing = MutableStateFlow(false)

    val uiState: StateFlow<InCallUiState> = combine(
        controller.state,
        callers,
        settings.callSettings,
        combine(accounts, callRecorder.active, callAssistance.active, dialing, ::Extras),
        lastCall,
    ) { calls, callers, settings, (accounts, recording, assisting, dialing), last ->
        InCallUiState(
            calls = calls,
            callers = callers,
            settings = settings,
            accounts = accounts,
            lastCall = last,
            recordingCallId = recording?.callId,
            recordingStartedAt = recording?.startedAtMillis,
            canRecord = callRecorder.isSupported,
            canAssist = callAssistance.isSupported,
            assisting = assisting,
            dialing = dialing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InCallUiState())

    init {
        viewModelScope.launch {
            controller.state.collect { state ->
                if (state.calls.any { it.isLive }) dialing.value = false
                state.calls.lastOrNull { it.parentId == null }?.let { lastCall.value = it }
                state.calls.map { it.number }.distinct().filter { it !in callers.value }.forEach(::lookUp)
                if (state.calls.any { it.state == CallState.SelectingAccount } &&
                    accounts.value.isEmpty()
                ) {
                    accounts.value = phoneAccounts.callCapable()
                }
            }
        }
    }

    private fun lookUp(number: String) {
        viewModelScope.launch {
            val info = callerInfo.lookup(number)
            callers.update { it + (number to info) }
        }
    }

    fun answer(call: OngoingCall) = controller.answer(call.id)

    fun decline(call: OngoingCall, message: String? = null) = controller.reject(call.id, message)

    fun endAndAnswer(call: OngoingCall) = controller.endAndAnswer(call.id)

    /** Dials the number of a call that just ended. */
    @Suppress("MissingPermission") // Parlo is the default dialer, which holds CALL_PHONE.
    fun callBack(call: OngoingCall) {
        if (runCatching { callPlacer.placeCall(call.number, call.account?.id) }.isFailure) return
        dialing.value = true
        // If the call never shows up, let the screen close after all.
        viewModelScope.launch {
            delay(DIALING_TIMEOUT_MILLIS)
            dialing.value = false
        }
    }

    fun hangUp(call: OngoingCall) = controller.hangUp(call.id)

    fun toggleHold(call: OngoingCall) {
        if (call.state == CallState.Holding) {
            controller.unhold(call.id)
        } else {
            controller.hold(call.id)
        }
    }

    fun toggleMute(muted: Boolean) = controller.setMuted(!muted)

    fun toggleSpeaker() = controller.toggleSpeaker()

    fun setRoute(route: AudioRoute) = controller.setRoute(route)

    fun playDtmf(call: OngoingCall, digit: Char) = controller.playDtmf(call.id, digit)

    fun stopDtmf(call: OngoingCall) = controller.stopDtmf(call.id)

    fun continuePostDial(call: OngoingCall, proceed: Boolean) = controller.continuePostDial(call.id, proceed)

    fun merge() = controller.merge()

    fun swap() = controller.swap()

    fun separate(child: OngoingCall) = controller.separate(child.id)

    /** Opens the keypad in the main app to dial a second call; the current one goes on hold. */
    fun requestAddCall() {
        addCallRequests.tryEmit(Unit)
    }

    /** Fires when the user taps Add call; the activity opens the keypad. */
    val addCallRequests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun selectAccount(call: OngoingCall, account: PhoneAccount, remember: Boolean) =
        controller.selectAccount(call.id, account.id, remember)

    fun toggleRecording(call: OngoingCall) = callRecorder.toggle(call.id)

    /** Each new reason a recording failed to start or save. */
    val recordingErrors: Flow<String> = callRecorder.lastError.drop(1).filterNotNull()

    /** Sends the ringing call to the call assistant, which answers and takes a message. */
    fun sendToAssistant(call: OngoingCall) = callAssistance.sendToAssistant(call.id)

    /** Takes the call back from the assistant. */
    fun takeOver(call: OngoingCall) = callAssistance.takeOver(call.id)
}
