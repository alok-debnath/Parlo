package io.github.alokdebnath.parlo.feature.recents

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.SavedCallNote
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.model.assignCallNotes
import io.github.alokdebnath.parlo.core.model.assignRecordings
import io.github.alokdebnath.parlo.core.model.assignVoiceMessages
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CallDetailsUiState(
    val number: String,
    val caller: CallerInfo,
    val calls: List<CallLogEntry> = emptyList(),
    val blocked: Boolean = false,
    /** Call recordings by the call they belong to. */
    val recordings: Map<Long, List<Recording>> = emptyMap(),
    /** Voice messages the call assistant took, by the call they were left in. */
    val voiceMessages: Map<Long, List<VoiceMessage>> = emptyMap(),
    /** The note taken on the call screen, by the call it was taken in. */
    val notes: Map<Long, SavedCallNote> = emptyMap(),
)

@HiltViewModel(assistedFactory = CallDetailsViewModel.Factory::class)
class CallDetailsViewModel @dagger.assisted.AssistedInject constructor(
    @dagger.assisted.Assisted private val number: String,
    private val callLog: CallLogRepository,
    private val callerInfo: CallerInfoRepository,
    private val callPlacer: CallPlacer,
    private val blocking: BlockedNumbersRepository,
    recordingsRepository: RecordingsRepository,
    private val voiceMessagesRepository: VoiceMessagesRepository,
    private val notesRepository: CallNotesRepository,
) : ViewModel() {
    val uiState: StateFlow<CallDetailsUiState> = combine(
        flow { emit(callerInfo.lookup(number)) },
        callLog.observeCallsWith(number),
        blocking.observeBlockedAmong(listOf(number)),
        recordingsRepository.observeRecordings(),
        combine(voiceMessagesRepository.observeMessages(), notesRepository.observe(), ::Pair),
    ) { caller, calls, blocked, recordings, (messages, notes) ->
        CallDetailsUiState(
            number = number,
            caller = caller,
            calls = calls,
            blocked = number in blocked,
            recordings = assignRecordings(calls, recordings),
            voiceMessages = assignVoiceMessages(calls, messages),
            notes = assignCallNotes(calls, notes),
        )
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            // The recents list already looked this number up, so the page opens under the right name.
            CallDetailsUiState(number, callerInfo.cached(number) ?: CallerInfo.unknown(number)),
        )

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call() = callPlacer.placeCall(number)

    fun setBlocked(blocked: Boolean) {
        viewModelScope.launch { if (blocked) blocking.block(number) else blocking.unblock(number) }
    }

    /** A voice message counts as heard once its playback starts. */
    fun markHeard(message: VoiceMessage) {
        if (message.isNew) viewModelScope.launch { voiceMessagesRepository.markHeard(message.id) }
    }

    /** Keeps [text] as [note]'s text; also brings back a deleted note. */
    fun saveNote(note: SavedCallNote, text: String) {
        viewModelScope.launch { notesRepository.save(note.phoneNumber, note.callStartedAt, text) }
    }

    fun deleteNote(note: SavedCallNote) {
        viewModelScope.launch { notesRepository.delete(note) }
    }

    fun deleteHistory() {
        viewModelScope.launch { callLog.delete(uiState.value.calls.map { it.id }) }
    }

    @dagger.assisted.AssistedFactory
    interface Factory {
        fun create(number: String): CallDetailsViewModel
    }
}
