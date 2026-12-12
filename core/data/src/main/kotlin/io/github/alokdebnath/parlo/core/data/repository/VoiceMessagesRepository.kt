package io.github.alokdebnath.parlo.core.data.repository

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

    /** Audio file paths of every saved message, to find files that have no row. */
    suspend fun knownFilePaths(): Set<String>

    /** Removes the message and its audio file. */
    suspend fun delete(id: Long)
}
