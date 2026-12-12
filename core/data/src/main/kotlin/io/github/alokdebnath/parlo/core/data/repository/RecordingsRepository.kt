package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.model.Recording
import kotlinx.coroutines.flow.Flow

interface RecordingsRepository {
    /** Every recording, newest first. */
    fun observeRecordings(): Flow<List<Recording>>

    suspend fun delete(id: Long)
}
