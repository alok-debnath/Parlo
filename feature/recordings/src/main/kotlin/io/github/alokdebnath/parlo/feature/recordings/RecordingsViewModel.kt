package io.github.alokdebnath.parlo.feature.recordings

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.util.toLocalDate
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.digitsOnly
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One day's recordings, newest first. */
data class RecordingSection(val day: LocalDate, val recordings: List<Recording>)

data class RecordingsUiState(
    val loading: Boolean = true,
    val sections: List<RecordingSection> = emptyList(),
    /** Recordings in the library, before the search filter. */
    val total: Int = 0,
    val totalBytes: Long = 0,
    val query: String = "",
    val searching: Boolean = false,
    val expandedId: Long? = null,
    val selected: Set<Long> = emptySet(),
) {
    val selecting: Boolean get() = selected.isNotEmpty()
    val shown: List<Recording> get() = sections.flatMap { it.recordings }
}

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    private val repository: RecordingsRepository,
    private val callPlacer: CallPlacer,
    /** Deletes finish even if the screen closes meanwhile. */
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val searching = MutableStateFlow(false)
    private val expanded = MutableStateFlow<Long?>(null)
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    /** The filtered library grouped by day, built off the main thread. */
    private val listed = combine(repository.observeRecordings(), query, ::group).flowOn(Dispatchers.Default)

    private data class Listed(val sections: List<RecordingSection>, val total: Int, val bytes: Long)

    private fun group(all: List<Recording>, query: String): Listed {
        val shown = if (query.isBlank()) all else all.filter { it.matches(query) }
        val sections = shown.groupBy { it.day() }.map { (day, items) -> RecordingSection(day, items) }
        return Listed(sections, all.size, all.sumOf { it.sizeBytes })
    }

    private fun state(listed: Listed, query: String, searching: Boolean, expanded: Long?, selected: Set<Long>) =
        RecordingsUiState(
            loading = false,
            sections = listed.sections,
            total = listed.total,
            totalBytes = listed.bytes,
            query = query,
            searching = searching,
            expandedId = expanded,
            selected = selected,
        )

    // The library is already in memory when the screen opens, so its first frame is the real list, not a skeleton.
    val uiState: StateFlow<RecordingsUiState> = combine(listed, query, searching, expanded, selected, ::state)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            repository.snapshot.value
                ?.let { state(group(it, ""), "", false, null, emptySet()) }
                ?: RecordingsUiState(),
        )

    fun setQuery(value: String) = query.update { value }

    @android.annotation.SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) {
        if (number.isNotEmpty()) callPlacer.placeCall(number)
    }

    fun setSearching(value: Boolean) {
        searching.value = value
        if (!value) query.value = ""
    }

    fun toggleExpanded(id: Long) = expanded.update { if (it == id) null else id }

    fun toggleSelected(id: Long) = selected.update { if (id in it) it - id else it + id }

    fun selectAll() {
        val all = uiState.value.shown.map(Recording::id).toSet()
        selected.value = all
    }

    /**
     * Clips from an earlier install that Android wants the user to approve deleting, one at a
     * time; kept here so they survive the screen being recreated while Android asks.
     */
    private val consentQueue = MutableStateFlow<List<PendingConsent>>(emptyList())
    val consent: StateFlow<PendingConsent?> = MutableStateFlow<PendingConsent?>(null).also { head ->
        viewModelScope.launch { consentQueue.collect { head.value = it.firstOrNull() } }
    }

    /** The user answered Android's question for the clip at the head of the queue. */
    suspend fun onConsent(granted: Boolean): Boolean {
        val head = consentQueue.value.firstOrNull() ?: return false
        consentQueue.update { it.drop(1) }
        if (!granted) return false
        return delete(listOf(head.id)).deleted > 0
    }

    fun clearSelection() = selected.update { emptySet() }

    /**
     * Deletes [ids]. Clips from an earlier install need the user's say-so: those come back as
     * intents to launch, after which [delete] runs again for them.
     */
    suspend fun delete(ids: Collection<Long>): DeleteOutcome {
        selected.value = emptySet()
        if (expanded.value in ids) expanded.value = null
        // Owned by the app scope, so leaving the screen mid-way can't stop it half done.
        return appScope.async {
            val confirmations = mutableListOf<PendingConsent>()
            var deleted = 0
            var failed = 0
            ids.forEach { id ->
                when (val result = repository.delete(id)) {
                    DeleteResult.Deleted -> deleted++
                    is DeleteResult.NeedsConfirmation -> confirmations += PendingConsent(id, result.intentSender)
                    DeleteResult.Failed -> failed++
                }
            }
            consentQueue.update { it + confirmations }
            DeleteOutcome(deleted, failed)
        }.await()
    }
}

/** What a delete did: how many went and how many couldn't. Clips that need consent are queued. */
data class DeleteOutcome(val deleted: Int, val failed: Int)

/** A clip Android wants the user's say-so to delete. */
data class PendingConsent(val id: Long, val intentSender: IntentSender)

private fun Recording.matches(query: String): Boolean {
    val q = query.trim()
    if (contactName?.contains(q, ignoreCase = true) == true) return true
    val digits = q.digitsOnly()
    return digits.isNotEmpty() && digits in phoneNumber.digitsOnly()
}

private fun Recording.day(): LocalDate = startedAt.toEpochMilliseconds().toLocalDate()
