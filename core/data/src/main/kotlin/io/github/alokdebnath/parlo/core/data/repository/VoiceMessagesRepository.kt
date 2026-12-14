package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

/** Messages callers left with the call assistant. */
interface VoiceMessagesRepository {
    /** Every message, newest first. */
    fun observeMessages(): Flow<List<VoiceMessage>>

    /** How many messages the user has not played yet. */
    fun observeNewCount(): Flow<Int>

    /** Saves a message; returns its id. */
    suspend fun add(message: VoiceMessage): Long

    suspend fun get(id: Long): VoiceMessage?

    suspend fun markHeard(id: Long)

    /** Locations (URI or path) of every saved message, to find files that have no row. */
    suspend fun knownLocations(): Set<String>

    /**
     * Removes the audio, then the row. The row stays unless the result is [DeleteResult.Deleted];
     * after the user confirms a [DeleteResult.NeedsConfirmation], call this again.
     */
    suspend fun delete(id: Long): DeleteResult

    /**
     * Takes [ids] out of [observeMessages] at once and deletes them for good a few seconds later,
     * unless [undoDelete] comes first. A newer call commits the one before it. Runs on the app's
     * scope, so it finishes even if the screen that asked has gone.
     */
    fun deleteWithUndo(ids: Collection<Long>)

    /** Brings back what the last [deleteWithUndo] took out, if it has not been committed yet. */
    fun undoDelete()

    /**
     * The next message Android wants the user's say-so to delete (it came from an earlier install).
     * Launch its intent sender, then call [answerConsent].
     */
    val consent: Flow<DeleteConsent?>

    suspend fun answerConsent(granted: Boolean)

    /** How many messages could not be deleted when their undo window closed; they are listed again. */
    val deleteFailures: SharedFlow<Int>
}
