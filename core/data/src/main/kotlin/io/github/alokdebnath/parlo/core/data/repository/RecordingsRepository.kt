package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.model.Recording
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface RecordingsRepository {
    /** Every recording, newest first. */
    fun observeRecordings(): Flow<List<Recording>>

    /** [observeRecordings] already in memory, or null in the first moments after the process starts. */
    val snapshot: StateFlow<List<Recording>?>

    /**
     * Removes the audio, then the row. The row stays unless the result is [DeleteResult.Deleted];
     * after the user confirms a [DeleteResult.NeedsConfirmation], call this again.
     */
    suspend fun delete(id: Long): DeleteResult

    /** Locations (URI or path) of every saved recording, to find audio that has no row. */
    suspend fun knownLocations(): Set<String>

    /** Saves a finished recording; returns its id. */
    suspend fun add(recording: Recording): Long

    suspend fun get(id: Long): Recording?
}
