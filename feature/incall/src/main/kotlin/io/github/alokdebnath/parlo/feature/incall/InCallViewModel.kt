package io.github.alokdebnath.parlo.feature.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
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
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.core.telecom.PhoneAccounts
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
    /**
     * What was typed on the in-call keypad, by call id: tones sent, plus a + typed by holding 0.
     * Kept for as long as this screen lives, so it survives hiding the keypad and the call ending.
     */
    val typedDigits: Map<String, String> = emptyMap(),
    /** The note typed on the call screen, by call id. Kept as long as the call is known, and while the ended screen shows. */
    val notes: Map<String, String> = emptyMap(),
) {
    fun caller(call: OngoingCall): CallerInfo = callers[call.number] ?: CallerInfo.unknown(call.number)

    /** What was typed on the keypad during [call]; empty when nothing was. */
    fun typed(call: OngoingCall): String = typedDigits[call.id].orEmpty()

    /** The note typed during [call]; empty when there is none. */
    fun note(call: OngoingCall): String = notes[call.id].orEmpty()
}

private const val DIALING_TIMEOUT_MILLIS = 5_000L
private const val WRITE_DEBOUNCE_MILLIS = 500L

private data class Extras(
    val accounts: List<PhoneAccount>,
    val recording: ActiveRecording?,
    val assisting: ActiveAssistance?,
    val dialing: Boolean,
    /** What was typed on the keypad, and the notes, by call id. */
    val texts: Pair<Map<String, String>, Map<String, String>>,
)

@HiltViewModel
class InCallViewModel @Inject constructor(
    private val controller: CallController,
    private val callerInfo: CallerInfoRepository,
    private val settings: SettingsRepository,
    private val phoneAccounts: PhoneAccounts,
    private val callRecorder: CallRecording,
    private val callAssistance: CallAssistance,
    private val callPlacer: CallPlacer,
    private val savedDigits: TypedDigitsRepository,
    private val savedNotes: CallNotesRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel(),
    CallActions {
    private val callers = MutableStateFlow<Map<String, CallerInfo>>(emptyMap())
    private val lastCall = MutableStateFlow<OngoingCall?>(null)
    private val accounts = MutableStateFlow<List<PhoneAccount>>(emptyList())
    private val dialing = MutableStateFlow(false)
    private val typedDigits = MutableStateFlow<Map<String, String>>(emptyMap())
    private val notes = MutableStateFlow<Map<String, String>>(emptyMap())

    /** When each noted call started, fixed at its first note so later edits replace the same row. */
    private val noteStarts = ConcurrentHashMap<String, Long>()

    /** The pending write of each call's note. */
    private val noteWrites = ConcurrentHashMap<String, Job>()

    /** Every call seen, as it was last seen: what is kept of a call that Telecom has since dropped. */
    private val lastSeen = ConcurrentHashMap<String, OngoingCall>()

    /** The calls whose typed digits were handed to be kept, so none is kept twice. */
    private val keptIds = mutableSetOf<String>()

    /** The pending write of each call's typed digits. */
    private val writes = ConcurrentHashMap<String, Job>()

    val uiState: StateFlow<InCallUiState> = combine(
        controller.state,
        callers,
        settings.callSettings,
        combine(
            accounts,
            callRecorder.active,
            callAssistance.active,
            dialing,
            combine(typedDigits, notes, ::Pair),
            ::Extras,
        ),
        lastCall,
    ) { calls, callers, settings, (accounts, recording, assisting, dialing, texts), last ->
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
            typedDigits = texts.first,
            notes = texts.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InCallUiState())

    init {
        viewModelScope.launch {
            controller.state.collect { state ->
                if (state.calls.any { it.isLive }) dialing.value = false
                state.calls.lastOrNull { it.parentId == null }?.let { lastCall.value = it }
                state.calls.forEach { lastSeen[it.id] = it }
                keepTypedDigitsOfEndedCalls(state)
                // What was typed lives as long as its call, and then while the ended screen shows it.
                val kept = state.calls.mapTo(mutableSetOf()) { it.id } + listOfNotNull(lastCall.value?.id)
                typedDigits.update { TypedDigits.prune(it, kept) }
                notes.update { it.filterKeys { id -> id in kept } }
                noteStarts.keys.retainAll { it in kept }
                forgetFinishedCalls(state)
                state.calls.map { it.number }.distinct().filter { it !in callers.value }.forEach(::lookUp)
                if (state.calls.any { it.state == CallState.SelectingAccount } &&
                    accounts.value.isEmpty()
                ) {
                    accounts.value = phoneAccounts.callCapable()
                }
            }
        }
    }

    /**
     * Writes what was typed during [callId] to the call's row, a moment after the last key so a
     * run of keys is one write. Runs on the application scope: if the screen closes or the
     * process is about to die mid-call, what was typed is already kept.
     */
    private fun keepWhileTyping(callId: String) {
        val call = lastSeen[callId] ?: return
        writes.remove(callId)?.cancel()
        writes[callId] = appScope.launch {
            delay(WRITE_DEBOUNCE_MILLIS)
            writes.remove(callId)
            keep(call, typedDigits.value[callId].orEmpty())
        }
    }

    /** Writes the [digits] typed during [call] to its row, unless the user asked not to keep them. */
    private suspend fun keep(call: OngoingCall, digits: String) {
        if (digits.isEmpty() || !settings.callSettings.first().keepTypedDigits) return
        savedDigits.save(call.number, call.connectedAtMillis ?: System.currentTimeMillis(), digits)
    }

    /**
     * Finishes what was typed during each call that has ended, with a last write. Calls whose
     * digits are saved and gone are forgotten.
     */
    private fun keepTypedDigitsOfEndedCalls(state: CallsState) {
        typedDigits.value.keys.forEach { id ->
            val live = state.calls.firstOrNull { it.id == id }
            if (id in keptIds || (live != null && !live.hasEnded())) return@forEach
            val call = live ?: lastSeen[id] ?: return@forEach
            val digits = typedDigits.value[id].orEmpty()
            keptIds += id
            writes.remove(id)?.cancel()
            appScope.launch { keep(call, digits) }
        }
    }

    /** Drops what is remembered of calls that are gone and no longer have typed digits shown. */
    private fun forgetFinishedCalls(state: CallsState) {
        val current = state.calls.mapTo(mutableSetOf()) { it.id }
        val typed = typedDigits.value.keys
        keptIds.retainAll(typed)
        lastSeen.keys.retainAll { it in current || it in typed }
    }

    private fun OngoingCall.hasEnded() = state == CallState.Disconnected || state == CallState.Disconnecting

    private fun lookUp(number: String) {
        viewModelScope.launch {
            val info = callerInfo.lookup(number)
            callers.update { it + (number to info) }
        }
    }

    override fun answer(call: OngoingCall) = controller.answer(call.id)

    override fun decline(call: OngoingCall, message: String?) = controller.reject(call.id, message)

    override fun endAndAnswer(call: OngoingCall) = controller.endAndAnswer(call.id)

    /** Dials the number of a call that just ended. */
    override fun callBack(call: OngoingCall) = dial(call.number, call.account?.id)

    /** Dials what was typed during [call], on the same SIM. */
    override fun callTyped(call: OngoingCall) {
        typedDigits.value[call.id]?.takeIf { it.isNotEmpty() }?.let { dial(it, call.account?.id) }
    }

    @Suppress("MissingPermission") // Parlo is the default dialer, which holds CALL_PHONE.
    private fun dial(number: String, accountId: String?) {
        if (runCatching { callPlacer.placeCall(number, accountId) }.isFailure) return
        dialing.value = true
        // If the call never shows up, let the screen close after all.
        viewModelScope.launch {
            delay(DIALING_TIMEOUT_MILLIS)
            dialing.value = false
        }
    }

    override fun hangUp(call: OngoingCall) = controller.hangUp(call.id)

    override fun toggleHold(call: OngoingCall) {
        if (call.state == CallState.Holding) {
            controller.unhold(call.id)
        } else {
            controller.hold(call.id)
        }
    }

    override fun toggleMute(muted: Boolean) = controller.setMuted(!muted)

    override fun toggleSpeaker() = controller.toggleSpeaker()

    override fun setRoute(route: AudioRoute) = controller.setRoute(route)

    /** The call whose tone is playing while a key is held, so the tone is stopped on that call. */
    private var toneCallId: String? = null

    /**
     * Sends [digit] as a tone on [call] and adds it to what was typed during the call. Only an
     * active call can carry tones: on hold, still dialling or already gone, nothing is sent and
     * nothing is kept.
     */
    override fun playDtmf(call: OngoingCall, digit: Char) {
        val current = controller.state.value.call(call.id) ?: return
        if (current.state != CallState.Active) return
        stopTone()
        typedDigits.update { TypedDigits.type(it, call.id, digit) }
        keepWhileTyping(call.id)
        controller.playDtmf(call.id, digit)
        toneCallId = call.id
    }

    /** Stops the tone of the key last pressed, if one is still playing. */
    override fun stopTone() {
        toneCallId?.let(controller::stopDtmf)
        toneCallId = null
    }

    /**
     * Holding 0 types + instead. The 0's tone stops at once, so the other end hears only a short
     * 0, and the 0 typed becomes +.
     */
    override fun typePlus(call: OngoingCall) {
        stopTone()
        typedDigits.update { TypedDigits.plus(it, call.id) }
        keepWhileTyping(call.id)
    }

    /** Forgets everything typed, once the ended screen that offers it has gone. */
    override fun clearTyped() {
        typedDigits.value = emptyMap()
    }

    /**
     * Sets the note of [call] and keeps it a moment after the last key. The write runs on the
     * application scope with the text it was given, so a call ending, the screen closing or the
     * app going away mid-sentence still keeps what was typed.
     */
    override fun setNote(call: OngoingCall, text: String) {
        val note = text.take(CallNotesRepository.MAX_LENGTH)
        notes.update { it + (call.id to note) }
        val startedAt = noteStarts.getOrPut(call.id) { call.connectedAtMillis ?: System.currentTimeMillis() }
        noteWrites.remove(call.id)?.cancel()
        noteWrites[call.id] = appScope.launch {
            delay(WRITE_DEBOUNCE_MILLIS)
            noteWrites.remove(call.id)
            savedNotes.save(call.number, startedAt, note)
        }
    }

    override fun continuePostDial(call: OngoingCall, proceed: Boolean) = controller.continuePostDial(call.id, proceed)

    override fun merge() = controller.merge()

    override fun swap() = controller.swap()

    override fun separate(child: OngoingCall) = controller.separate(child.id)

    /** Opens the keypad in the main app to dial a second call; the current one goes on hold. */
    override fun requestAddCall() {
        addCallRequests.tryEmit(Unit)
    }

    /** Fires when the user taps Add call; the activity opens the keypad. */
    val addCallRequests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun selectAccount(call: OngoingCall, account: PhoneAccount, remember: Boolean) =
        controller.selectAccount(call.id, account.id, remember)

    override fun toggleRecording(call: OngoingCall) = callRecorder.toggle(call.id)

    /** Each new reason a recording failed to start or save. */
    override val recordingErrors: Flow<RecordingProblem> = callRecorder.lastError.drop(1).filterNotNull()

    /** Sends the ringing call to the call assistant, which answers and takes a message. */
    override fun sendToAssistant(call: OngoingCall) = callAssistance.sendToAssistant(call.id)

    /** Takes the call back from the assistant. */
    override fun takeOver(call: OngoingCall) = callAssistance.takeOver(call.id)

    override fun setListening(call: OngoingCall, on: Boolean) = callAssistance.setListening(call.id, on)
}
