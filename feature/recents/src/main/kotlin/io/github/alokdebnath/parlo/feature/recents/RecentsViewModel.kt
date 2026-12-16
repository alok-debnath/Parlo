package io.github.alokdebnath.parlo.feature.recents

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.calllog.day
import io.github.alokdebnath.parlo.core.data.calllog.groupCalls
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.SavedCallNote
import io.github.alokdebnath.parlo.core.model.SavedTypedDigits
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.model.assignCallNotes
import io.github.alokdebnath.parlo.core.model.assignRecordings
import io.github.alokdebnath.parlo.core.model.assignTypedDigits
import io.github.alokdebnath.parlo.core.model.assignVoiceMessages
import io.github.alokdebnath.parlo.core.model.isMissedKind
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import io.github.alokdebnath.parlo.core.recording.CallRecording
import io.github.alokdebnath.parlo.core.recording.ResumeAction
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class RecentsFilter { All, Missed, Voicemail, Incoming, Outgoing }

/**
 * One row of Recents with everything it shows worked out ahead, off the main thread, so a row
 * keeps the same instance (and skips recomposing) when only the expanded or selected row changes.
 */
data class RecentItem(
    val group: CallLogGroup,
    /** The current contact name for the number, fresher than the call log's cached name. */
    val name: String?,
    val recordings: List<Recording>,
    val voiceMessages: List<VoiceMessage>,
    /** What was typed on the keypad during the latest of these calls that has something kept. */
    val typedDigits: SavedTypedDigits? = null,
    /** The note taken on the call screen during the latest of these calls that has one. */
    val note: SavedCallNote? = null,
    /** Set while searching: how the call matched, for highlighting. */
    val match: CallMatch? = null,
) {
    val key: Long get() = group.key
}

/** A number's current contact name and photo. */
data class Caller(val name: String?, val photoUri: String?)

data class RecentSection(val day: LocalDate, val items: List<RecentItem>)

data class RecentsUiState(
    val loading: Boolean = true,
    val hasPermission: Boolean = true,
    /** The calls by day; empty while searching. */
    val sections: List<RecentSection> = emptyList(),
    /** While searching: the calls that match, best match first. */
    val results: List<RecentItem> = emptyList(),
    val isEmpty: Boolean = false,
    val filter: RecentsFilter = RecentsFilter.All,
    val query: String = "",
    val searching: Boolean = false,
    val expandedKey: Long? = null,
    val selected: Set<Long> = emptySet(),
    /**
     * Current contact name and photo by number. The call log only caches what a contact had at the
     * time of the call, so a name or photo added since would otherwise never show.
     */
    val callers: Map<String, Caller> = emptyMap(),
    /** Call recordings by the call log entry they belong to. */
    val recordings: Map<Long, List<Recording>> = emptyMap(),
    /** Messages callers left with the call assistant, by the call they were left in. */
    val voiceMessages: Map<Long, List<VoiceMessage>> = emptyMap(),
    /**
     * Messages with no call in the call log to hang them on (no call log permission, a hidden
     * number, a call Android didn't log). Shown in their own section so none is ever lost.
     */
    val unmatchedVoiceMessages: List<VoiceMessage> = emptyList(),
    /** False in builds without the call assistant: no Voicemail tab. */
    val voicemailSupported: Boolean = false,
    /** Missed calls not yet seen, for the summary under the title. */
    val newMissed: Int = 0,
    /** Every group shown, across sections, in order; worked out once with the sections. */
    val allGroups: List<CallLogGroup> = emptyList(),
) {
    val selecting: Boolean get() = selected.isNotEmpty()

    /** True while a search is typed: the list shows ranked [results], not days. */
    val hasQuery: Boolean get() = query.isNotBlank()
}

@HiltViewModel
class RecentsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callLog: CallLogRepository,
    private val callerInfo: CallerInfoRepository,
    private val callPlacer: CallPlacer,
    private val blocking: BlockedNumbersRepository,
    recordingsRepository: RecordingsRepository,
    private val voiceMessagesRepository: VoiceMessagesRepository,
    private val typedDigitsRepository: TypedDigitsRepository,
    private val notesRepository: CallNotesRepository,
    callAssistance: CallAssistance,
    private val callRecording: CallRecording,
    private val dismissals: RecentsDismissals,
    private val appUpdates: AppUpdates,
    /** Commits deletes even after the screen's view model is gone. */
    @ApplicationScope private val committer: CoroutineScope,
) : ViewModel() {
    private val voicemailSupported = callAssistance.isSupported

    private val permission = MutableStateFlow(hasPermission())
    private val filter = MutableStateFlow(RecentsFilter.All)
    val searchField = TextFieldState()
    private val query = snapshotFlow { searchField.text.toString() }
    private val searching = MutableStateFlow(false)
    private val expanded = MutableStateFlow<Long?>(null)
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    /**
     * The current contact behind each number, fresher than the call log's cached name and photo.
     * Names and photos are kept together, so a change to either reaches the list in one update.
     */
    private val callers = MutableStateFlow<Map<String, Caller>>(emptyMap())

    /** The calls last listed, so their callers can be looked up again when contacts change. */
    @Volatile private var latestCalls: List<CallLogEntry> = emptyList()
    private var refresh: Job? = null

    /**
     * Calls hidden from the list because they were deleted: the undoable batch and any batch
     * being committed. Ids of deleted calls never come back, so they can stay in the set.
     */
    private val pendingDelete = MutableStateFlow<Set<Long>>(emptySet())

    /** The latest delete, which Undo still restores. */
    private var undoable: Set<Long> = emptySet()
    private var deleteTimer: Job? = null

    private val calls = permission.flatMapLatest { granted ->
        if (granted) callLog.observeCalls() else flowOf(emptyList())
    }.onEach { calls ->
        latestCalls = calls
        lookUpCallers(calls)
    }

    private val resuming = MutableStateFlow(false)
    private val _needsUser = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** "Turn on" could not start the recorder by itself; the screen opens the recording settings. */
    val needsUser: SharedFlow<Unit> = _needsUser.asSharedFlow()

    /** The cards worth a look above the list; empty when nothing needs the user. */
    val notices: StateFlow<List<RecentsNotice>> = combine(
        combine(callRecording.paused.onEach(dismissals::recorderPausedChanged), callRecording.resumeAction, ::Pair),
        combine(callAssistance.enabled, callAssistance.carrierBackupOff, ::Pair),
        voiceMessagesRepository.observeMessages().map { messages -> messages.filter { it.isNew }.map { it.id } },
        combine(resuming, dismissals.state, ::Pair),
        combine(appUpdates.status, appUpdates.dismissedVersion, ::Pair),
    ) { (paused, action), (assistant, carrierOff), newIds, (starting, dismissed), (update, dismissedUpdate) ->
        recentsNotices(
            RecentsNoticeInput(
                recorderStopped = paused,
                resuming = starting,
                resumeAction = action,
                assistantEnabled = assistant,
                carrierBackupOff = carrierOff,
                newVoiceMessageIds = if (voicemailSupported) newIds else emptyList(),
                dismissals = dismissed,
                update = update,
                dismissedUpdate = dismissedUpdate,
            ),
        )
    }.onEach { lastNotices = it }
        .flowOn(Dispatchers.Default)
        // Back on the tab, the cards last shown are there at once instead of popping in.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), lastNotices)

    private val view =
        combine(filter, query, searching, expanded, selected) { f, q, s, e, sel -> ViewOptions(f, q, s, e, sel) }

    private val attachments = combine(
        calls,
        recordingsRepository.observeRecordings(),
        voiceMessagesRepository.observeMessages(),
        typedDigitsRepository.observe(),
        notesRepository.observe(),
    ) { calls, recordings, messages, typed, notes ->
        val byCall = assignVoiceMessages(calls, messages)
        val matched = byCall.values.flatten().map { it.id }.toSet()
        Attachments(
            assignRecordings(calls, recordings),
            byCall,
            messages.filter { it.id !in matched },
            assignTypedDigits(calls, typed),
            assignCallNotes(calls, notes),
        )
    }.flowOn(Dispatchers.Default)

    private data class Attachments(
        val recordings: Map<Long, List<Recording>>,
        val voiceMessages: Map<Long, List<VoiceMessage>>,
        val unmatched: List<VoiceMessage>,
        val typedDigits: Map<Long, SavedTypedDigits>,
        val notes: Map<Long, SavedCallNote>,
    )

    /**
     * The filtered, grouped list, built on a background thread. It depends only on the data, the
     * filter and the query: expanding or selecting a row doesn't rebuild it.
     */
    private val shownCalls = combine(calls, pendingDelete) { calls, hidden ->
        if (hidden.isEmpty()) calls else calls.filterNot { it.id in hidden }
    }

    private val list = combine(shownCalls, filter, query, callers, attachments) {
            calls,
            filter,
            query,
            callers,
            attached,
        ->
        val names = callers.mapValues { (_, caller) -> caller.name }
        val groups = groupCalls(calls.filter { it.matches(filter, attached.voiceMessages) })
        val parsed = SearchQuery.parse(query)
        val sections: List<RecentSection>
        val results: List<RecentItem>
        if (parsed == null) {
            sections = groups.groupBy { it.latest.day() }
                .map { (day, byDay) -> RecentSection(day, byDay.map { it.toItem(names, attached) }) }
            results = emptyList()
        } else {
            sections = emptyList()
            results = matchGroups(groups, names, parsed).map { (group, match) -> group.toItem(names, attached, match) }
        }
        Listed(
            calls,
            sections,
            results,
            attached,
            newMissed = calls.count { it.isNew && it.type == CallType.Missed },
            callers = callers,
        )
    }.flowOn(Dispatchers.Default)

    private data class Listed(
        val calls: List<CallLogEntry>,
        val sections: List<RecentSection>,
        val results: List<RecentItem>,
        val attached: Attachments,
        val newMissed: Int,
        val callers: Map<String, Caller>,
    )

    private fun CallLogGroup.toItem(names: Map<String, String?>, attached: Attachments, match: CallMatch? = null) =
        RecentItem(
            group = this,
            name = names[latest.number],
            recordings = if (attached.recordings.isEmpty()) {
                emptyList()
            } else {
                entries.flatMap { attached.recordings[it.id].orEmpty() }
            },
            voiceMessages = if (attached.voiceMessages.isEmpty()) {
                emptyList()
            } else {
                entries.flatMap { attached.voiceMessages[it.id].orEmpty() }
            },
            typedDigits = if (attached.typedDigits.isEmpty()) {
                null
            } else {
                entries.firstNotNullOfOrNull { attached.typedDigits[it.id] }
            },
            note = if (attached.notes.isEmpty()) null else entries.firstNotNullOfOrNull { attached.notes[it.id] },
            match = match,
        )

    val uiState: StateFlow<RecentsUiState> = combine(
        list,
        view,
        permission,
    ) { listed, options, granted ->
        val attached = listed.attached
        RecentsUiState(
            loading = false,
            hasPermission = granted,
            sections = listed.sections,
            results = listed.results,
            allGroups = if (options.query.isNotBlank()) {
                listed.results.map { it.group }
            } else {
                listed.sections.flatMap { section -> section.items.map { it.group } }
            },
            isEmpty = listed.calls.isEmpty(),
            newMissed = listed.newMissed,
            filter = options.filter,
            query = options.query,
            searching = options.searching,
            expandedKey = options.expanded,
            selected = options.selected,
            callers = listed.callers,
            recordings = attached.recordings,
            voiceMessages = attached.voiceMessages,
            unmatchedVoiceMessages = if (options.query.isBlank() &&
                (options.filter == RecentsFilter.All || options.filter == RecentsFilter.Voicemail)
            ) {
                attached.unmatched
            } else {
                emptyList()
            },
            voicemailSupported = voicemailSupported,
        )
    }.onEach { state ->
        if (!state.loading && !state.hasQuery && state.filter == RecentsFilter.All) {
            lastShown = state.copy(
                filter = RecentsFilter.All,
                expandedKey = null,
                selected = emptySet(),
                query = "",
                searching = false,
            )
        }
    }
        // Back on the tab, the list it last showed is there at once while it refreshes, instead
        // of a placeholder that would swap to it a moment later.
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            lastShown?.takeIf { hasPermission() }
                ?: hasPermission().let { RecentsUiState(loading = it, hasPermission = it) },
        )

    private data class ViewOptions(
        val filter: RecentsFilter,
        val query: String,
        val searching: Boolean,
        val expanded: Long?,
        val selected: Set<Long>,
    )

    fun refreshPermission() {
        permission.value = hasPermission()
    }

    /** Called when Recents is shown: missed calls count as seen, and the recorder's state is checked. */
    fun onShown() {
        viewModelScope.launch { callLog.markMissedCallsRead() }
        viewModelScope.launch { callRecording.refreshStatus() }
    }

    /** Set once a start by itself was tried during the current pause, so a failure is not retried in a loop. */
    private var resumedThisPause = false

    init {
        // A photo or name changed in Contacts reaches the list without leaving it.
        viewModelScope.launch { callerInfo.changes.collect { lookUpAgain() } }
        // Root (and Shizuku while it runs) bring the recorder back with no tap: the card only shows
        // it starting, and offers the tap if that fails.
        viewModelScope.launch {
            combine(callRecording.paused, callRecording.resumeAction, ::Pair).collect { (paused, action) ->
                if (!paused) resumedThisPause = false
                if (shouldResumeByItself(paused, action, resuming.value, resumedThisPause)) {
                    resumedThisPause = true
                    startRecorder(openSetupOnFailure = false)
                }
            }
        }
    }

    /**
     * The paused card's action: starts the recorder on the app scope, so leaving Recents does not
     * cancel it, or opens the setup page when the way it was set up needs the user there (a
     * computer, Shizuku stopped). [needsUser] fires when starting needs the user after all, such
     * as wireless debugging being off.
     */
    fun resumeRecording(action: ResumeAction = ResumeAction.TurnOn) {
        if (action == ResumeAction.OpenSetup) {
            _needsUser.tryEmit(Unit)
            return
        }
        startRecorder(openSetupOnFailure = true)
    }

    private fun startRecorder(openSetupOnFailure: Boolean) {
        if (!resuming.compareAndSet(expect = false, update = true)) return
        committer.launch {
            val started = try {
                withTimeoutOrNull(RESUME_TIMEOUT_MILLIS) { callRecording.resume() } == true
            } finally {
                resuming.value = false
            }
            if (!started && openSetupOnFailure) _needsUser.tryEmit(Unit)
        }
    }

    /** Hides [notice] until it is needed again. */
    fun dismiss(notice: RecentsNotice) = when (notice) {
        is RecentsNotice.AppUpdate -> appUpdates.dismiss(notice.version)
        else -> dismissals.dismiss(notice)
    }

    /** The update card's "Update", "Install" or "Try again". */
    fun updateApp() = appUpdates.update()

    /** Shows the voicemail tab, for the voice messages card's "Listen". */
    fun showVoicemail() = setFilter(RecentsFilter.Voicemail)

    fun setFilter(value: RecentsFilter) = filter.update { value }

    /** Hides a voice message at once and deletes it unless [undoDeleteVoiceMessage] comes first. */
    fun deleteVoiceMessage(message: VoiceMessage) = voiceMessagesRepository.deleteWithUndo(listOf(message.id))

    fun undoDeleteVoiceMessage() = voiceMessagesRepository.undoDelete()

    /** The next voice message from an earlier install that Android wants the user's say-so to delete. */
    val voiceMessageConsent = voiceMessagesRepository.consent

    /** How many voice messages could not be deleted; they are listed again. */
    val voiceMessageDeleteFailures = voiceMessagesRepository.deleteFailures

    fun answerVoiceMessageConsent(granted: Boolean) {
        viewModelScope.launch { voiceMessagesRepository.answerConsent(granted) }
    }

    /** A voice message counts as heard once its playback starts. */
    fun markHeard(message: VoiceMessage) {
        if (message.isNew) viewModelScope.launch { voiceMessagesRepository.markHeard(message.id) }
    }

    fun setSearching(value: Boolean) {
        searching.value = value
        if (!value) searchField.clearText()
    }

    fun toggleExpanded(group: CallLogGroup) = expanded.update { if (it == group.key) null else group.key }

    /**
     * A tap on a row: picks it while selecting, otherwise opens or closes it. Decided here, so
     * the rows' click handlers don't depend on the screen's state and stay the same between taps.
     */
    fun tap(group: CallLogGroup) = if (selected.value.isNotEmpty()) toggleSelected(group) else toggleExpanded(group)

    fun toggleSelected(group: CallLogGroup) = selected.update {
        if (group.key in it) it - group.key else it + group.key
    }

    fun selectAll() = selected.update { uiState.value.allGroups.map(CallLogGroup::key).toSet() }

    fun clearSelection() = selected.update { emptySet() }

    /** Hides the selected calls and deletes them unless [undoDelete] comes first; returns how many rows. */
    fun deleteSelected(): Int {
        val keys = selected.value
        val groups = uiState.value.allGroups.filter { it.key in keys }
        selected.value = emptySet()
        scheduleDelete(groups.flatMap { group -> group.entries.map { it.id } })
        return groups.size
    }

    fun undoDelete() {
        deleteTimer?.cancel()
        deleteTimer = null
        val restored = undoable
        undoable = emptySet()
        pendingDelete.update { it - restored }
    }

    private fun scheduleDelete(ids: List<Long>) {
        if (ids.isEmpty()) return
        commitDelete()
        undoable = ids.toSet()
        pendingDelete.update { it + ids }
        deleteTimer = viewModelScope.launch {
            delay(UNDO_WINDOW_MILLIS)
            commitDelete()
        }
    }

    /** Deletes the undoable batch now. Its rows stay hidden; if the delete fails they return. */
    private fun commitDelete() {
        deleteTimer?.cancel()
        deleteTimer = null
        val ids = undoable
        undoable = emptySet()
        if (ids.isEmpty()) return
        committer.launch(Dispatchers.IO) {
            try {
                callLog.delete(ids.toList())
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Log.w(TAG, "Couldn't delete calls", error)
                pendingDelete.update { it - ids }
            }
        }
    }

    override fun onCleared() {
        commitDelete()
    }

    /** Blocks the numbers of the selected calls; returns how many were newly blocked. */
    suspend fun blockSelected(): Int {
        val keys = selected.value
        val numbers = uiState.value.allGroups.filter { it.key in keys }.map { it.latest.number }
        selected.value = emptySet()
        return blocking.blockAll(numbers)
    }

    /** Forgets the digits kept for one call. */
    fun deleteTypedDigits(typed: SavedTypedDigits) {
        committer.launch { typedDigitsRepository.delete(typed.id) }
    }

    /** Brings back digits just forgotten, from the message's Undo. */
    fun restoreTypedDigits(typed: SavedTypedDigits) {
        committer.launch { typedDigitsRepository.save(typed.phoneNumber, typed.callStartedAt, typed.digits) }
    }

    /** Keeps [text] as the note of the call [note] belongs to; also brings back a deleted note. */
    fun saveNote(note: SavedCallNote, text: String) {
        committer.launch { notesRepository.save(note.phoneNumber, note.callStartedAt, text) }
    }

    fun deleteNote(note: SavedCallNote) {
        committer.launch { notesRepository.delete(note) }
    }

    @android.annotation.SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) {
        if (number.isNotEmpty()) callPlacer.placeCall(number)
    }

    /** Looks up the callers of [calls] not looked up yet. */
    private fun lookUpCallers(calls: List<CallLogEntry>) {
        val known = callers.value
        val missing = numbersOf(calls).filter { it !in known }
        if (missing.isEmpty()) return
        // One lookup pass and a few batched updates, so a long call log rebuilds the list a
        // handful of times instead of once per number.
        viewModelScope.launch(Dispatchers.IO) {
            missing.chunked(LOOKUP_BATCH).forEach { batch ->
                val found = lookUp(batch)
                callers.update { it + found }
            }
        }
    }

    /**
     * Contacts changed: looks every listed caller up again (a new photo, a rename, a number now
     * saved), once the changes settle, and updates them all at once.
     */
    private fun lookUpAgain() {
        refresh?.cancel()
        refresh = viewModelScope.launch(Dispatchers.IO) {
            delay(CONTACTS_SETTLE_MILLIS)
            val numbers = numbersOf(latestCalls)
            if (numbers.isEmpty()) return@launch
            val found = numbers.chunked(LOOKUP_BATCH).flatMap { lookUp(it) }
            callers.update { it + found }
        }
    }

    private fun numbersOf(calls: List<CallLogEntry>): List<String> =
        calls.asSequence().map { it.number }.filter { it.isNotEmpty() }.distinct().take(MAX_LOOKUPS).toList()

    private suspend fun lookUp(numbers: List<String>): List<Pair<String, Caller>> = coroutineScope {
        numbers.map { number ->
            async {
                val info = callerInfo.lookup(number)
                number to Caller(info.name, info.photoUri)
            }
        }.awaitAll()
    }

    private fun hasPermission() = context.isGranted(Manifest.permission.READ_CALL_LOG)

    private companion object {
        /** The list last shown, kept for the life of the process. */
        @Volatile var lastShown: RecentsUiState? = null

        /** The notices last shown, kept for the life of the process. */
        @Volatile var lastNotices: List<RecentsNotice> = emptyList()

        const val RESUME_TIMEOUT_MILLIS = 30_000L

        const val MAX_LOOKUPS = 300
        const val LOOKUP_BATCH = 50

        /** Contacts often change in bursts (a sync, a merge): one look-up after they settle. */
        const val CONTACTS_SETTLE_MILLIS = 500L
    }
}

private fun CallLogEntry.matches(filter: RecentsFilter, voiceMessages: Map<Long, List<VoiceMessage>>) = when (filter) {
    RecentsFilter.All -> true
    RecentsFilter.Missed -> type.isMissedKind
    RecentsFilter.Voicemail -> id in voiceMessages
    RecentsFilter.Incoming -> type == CallType.Incoming
    RecentsFilter.Outgoing -> type == CallType.Outgoing
}

/** How long a delete can be undone: a little longer than its message can stay on screen. */
private const val UNDO_WINDOW_MILLIS = 12_000L

private const val TAG = "Recents"
