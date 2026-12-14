package io.github.alokdebnath.parlo.core.data.repository

import android.content.IntentSender
import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An item Android wants the user's say-so to delete: launch [intentSender], then [DeferredDeletes.answer]. */
data class DeleteConsent(val id: Long, val intentSender: IntentSender)

/**
 * Deletes that can be undone. [schedule] hides items at once ([hidden]) and deletes them after
 * [window] unless [undo] comes first. Only the latest batch can be undone: a newer [schedule]
 * commits the one before it. Runs on [scope], so a delete finishes even if the screen has gone.
 *
 * An item that could not be deleted is shown again. If Android wants the user's say-so it waits
 * in [consent]; otherwise [failed] says how many there were.
 */
internal class DeferredDeletes(
    private val scope: CoroutineScope,
    private val delete: suspend (id: Long) -> DeleteResult,
    private val window: Duration = 12.seconds,
) {
    private class Batch(val ids: Set<Long>) {
        var timer: Job? = null
    }

    private val _hidden = MutableStateFlow<Set<Long>>(emptySet())
    private val consents = MutableStateFlow<List<DeleteConsent>>(emptyList())
    private val _failed = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    private var current: Batch? = null

    /** Ids deleted or about to be: the undoable batch and any being committed. */
    val hidden: StateFlow<Set<Long>> = _hidden

    /** The next item waiting for the user's say-so, if any. */
    val consent: Flow<DeleteConsent?> = consents.map { it.firstOrNull() }.distinctUntilChanged()

    /** How many items could not be deleted, per batch. */
    val failed: SharedFlow<Int> = _failed

    @Synchronized
    fun schedule(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        commit(current)
        val batch = Batch(ids.toSet())
        current = batch
        _hidden.update { it + batch.ids }
        batch.timer = scope.launch {
            delay(window)
            commit(batch)
        }
    }

    @Synchronized
    fun undo() {
        val batch = current ?: return
        current = null
        batch.timer?.cancel()
        _hidden.update { it - batch.ids }
    }

    /** The user answered Android's question for the head of [consent]. */
    suspend fun answer(granted: Boolean) {
        val head = consents.value.firstOrNull() ?: return
        consents.update { it.drop(1) }
        if (granted && delete(head.id) != DeleteResult.Deleted) _failed.emit(1)
    }

    /** Deletes [batch] now, unless it is no longer the current one (undone, or already committed). */
    @Synchronized
    private fun commit(batch: Batch?) {
        if (batch == null || batch !== current) return
        current = null
        batch.timer?.cancel()
        scope.launch { run(batch.ids) }
    }

    private suspend fun run(ids: Set<Long>) {
        var failures = 0
        ids.forEach { id ->
            when (val result = delete(id)) {
                DeleteResult.Deleted -> Unit
                is DeleteResult.NeedsConfirmation -> consents.update { it + DeleteConsent(id, result.intentSender) }
                DeleteResult.Failed -> failures++
            }
            // Gone for good, or back in the list to be tried again: either way no longer hidden.
            _hidden.update { it - id }
        }
        if (failures > 0) _failed.emit(failures)
    }
}
