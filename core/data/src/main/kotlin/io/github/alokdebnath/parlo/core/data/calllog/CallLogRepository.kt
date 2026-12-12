package io.github.alokdebnath.parlo.core.data.calllog

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import kotlinx.coroutines.flow.Flow

/** The phone's call history, live. */
interface CallLogRepository {
    /** Every call, newest first; updates whenever the call log changes. Empty without READ_CALL_LOG. */
    fun observeCalls(): Flow<List<CallLogEntry>>

    /** All calls with [number], newest first. */
    fun observeCallsWith(number: String): Flow<List<CallLogEntry>>

    suspend fun delete(ids: Collection<Long>)

    suspend fun deleteAll()

    /** Marks missed calls as seen, and clears the missed-call notification. */
    suspend fun markMissedCallsRead()
}
