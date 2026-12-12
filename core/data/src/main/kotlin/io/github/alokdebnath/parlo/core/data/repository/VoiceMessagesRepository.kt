package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import kotlinx.coroutines.flow.Flow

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
}
