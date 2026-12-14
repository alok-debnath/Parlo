package io.github.alokdebnath.parlo.feature.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.repository.DeleteConsent
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceMessagesUiState(
    val loading: Boolean = true,
    val sections: List<DaySection<VoiceMessage>> = emptyList(),
    val totalBytes: Long = 0,
    /** Current contact names by number; the message keeps only the name it had when it was left. */
    val names: Map<String, String> = emptyMap(),
    val expandedId: Long? = null,
    val selected: Set<Long> = emptySet(),
) {
    val shown: List<VoiceMessage> get() = sections.flatMap { it.items }
    val total: Int get() = shown.size
    val selecting: Boolean get() = selected.isNotEmpty()

    fun nameOf(message: VoiceMessage): String? = names[message.phoneNumber] ?: message.contactName
}

@HiltViewModel
class VoiceMessagesViewModel @Inject constructor(
    private val repository: VoiceMessagesRepository,
    private val callerInfo: CallerInfoRepository,
    private val callPlacer: CallPlacer,
) : ViewModel() {
    private val expanded = MutableStateFlow<Long?>(null)
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    private data class Listed(
        val sections: List<DaySection<VoiceMessage>>,
        val bytes: Long,
        val names: Map<String, String>,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val listed = combine(
        repository.observeMessages(),
        callerInfo.changes.onStart {
            emit(Unit)
        },
    ) { messages, _ ->
        messages
    }.mapLatest { messages ->
        Listed(
            sections = groupByDay(messages) { it.receivedAt.toEpochMilliseconds() },
            bytes = messages.sumOf { it.sizeBytes },
            names = namesOf(messages),
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<VoiceMessagesUiState> = combine(listed, expanded, selected) { list, open, picked ->
        VoiceMessagesUiState(
            loading = false,
            sections = list.sections,
            totalBytes = list.bytes,
            names = list.names,
            expandedId = open,
            selected = picked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceMessagesUiState())

    /** The next message from an earlier install that Android wants the user's say-so to delete. */
    val consent = repository.consent

    /** How many messages could not be deleted. */
    val deleteFailures: SharedFlow<Int> = repository.deleteFailures

    private suspend fun namesOf(messages: List<VoiceMessage>): Map<String, String> = coroutineScope {
        messages.map { it.phoneNumber }.filter { it.isNotEmpty() }.distinct().map { number ->
            async { callerInfo.lookup(number).name?.let { number to it } }
        }.awaitAll().filterNotNull().toMap()
    }

    @android.annotation.SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) {
        if (number.isNotEmpty()) callPlacer.placeCall(number)
    }

    fun toggleExpanded(id: Long) = expanded.update { if (it == id) null else id }

    fun toggleSelected(id: Long) = selected.update { if (id in it) it - id else it + id }

    fun selectAll() {
        selected.value = uiState.value.shown.map(VoiceMessage::id).toSet()
    }

    fun clearSelection() = selected.update { emptySet() }

    fun markHeard(message: VoiceMessage) {
        if (message.isNew) viewModelScope.launch { repository.markHeard(message.id) }
    }

    /** Hides [ids] and deletes them unless [undoDelete] comes first. */
    fun delete(ids: Collection<Long>) {
        selected.value = emptySet()
        if (expanded.value in ids) expanded.value = null
        repository.deleteWithUndo(ids)
    }

    /** Deletes every message there is now. */
    fun deleteAll(): Int {
        val ids = uiState.value.shown.map(VoiceMessage::id)
        delete(ids)
        return ids.size
    }

    fun undoDelete() = repository.undoDelete()

    fun answerConsent(granted: Boolean) {
        viewModelScope.launch { repository.answerConsent(granted) }
    }
}
