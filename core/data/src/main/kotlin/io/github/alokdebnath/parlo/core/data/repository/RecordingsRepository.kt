package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.model.Recording
import kotlinx.coroutines.flow.Flow

interface RecordingsRepository {
    /** Every recording, newest first. */
    fun observeRecordings(): Flow<List<Recording>>

    suspend fun delete(id: Long)

    /** Saves a finished recording; returns its id. */
    suspend fun add(recording: Recording): Long

    suspend fun get(id: Long): Recording?
}
