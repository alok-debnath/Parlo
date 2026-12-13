package io.github.alokdebnath.parlo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import io.github.alokdebnath.parlo.core.database.model.CallNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class CallNoteDao {
    @Query("SELECT * FROM call_notes ORDER BY call_started_at DESC")
    abstract fun observeAll(): Flow<List<CallNoteEntity>>

    @Query("SELECT * FROM call_notes")
    abstract suspend fun all(): List<CallNoteEntity>

    /**
     * One note per call: the call's number and start identify it, and a new text replaces the old. The row keeps
     * its id, so a screen showing it is not reset by each edit.
     */
    @Transaction
    open suspend fun upsert(entry: CallNoteEntity) {
        val updated = update(entry.phoneNumber, entry.callStartedAtMillis, entry.note, entry.savedAtMillis)
        if (updated == 0) insert(entry)
    }

    @Query(
        "UPDATE call_notes SET note = :note, saved_at = :savedAt " +
            "WHERE phone_number = :phoneNumber AND call_started_at = :callStartedAt",
    )
    abstract suspend fun update(phoneNumber: String, callStartedAt: Long, note: String, savedAt: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entry: CallNoteEntity)

    @Query("DELETE FROM call_notes WHERE phone_number = :phoneNumber AND call_started_at = :callStartedAt")
    abstract suspend fun delete(phoneNumber: String, callStartedAt: Long)

    @Query("DELETE FROM call_notes WHERE id IN (:ids)")
    abstract suspend fun delete(ids: List<Long>)

    @Query("DELETE FROM call_notes")
    abstract suspend fun deleteAll()
}
