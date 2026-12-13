package io.github.alokdebnath.parlo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import io.github.alokdebnath.parlo.core.database.model.TypedDigitsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TypedDigitsDao {
    /** What was saved at or after [savedSince]: older rows are expired even if not yet pruned. */
    @Query("SELECT * FROM typed_digits WHERE saved_at >= :savedSince ORDER BY call_started_at DESC")
    fun observeSavedSince(savedSince: Long): Flow<List<TypedDigitsEntity>>

    @Query("SELECT id FROM typed_digits WHERE phone_number = :phoneNumber AND call_started_at = :callStartedAt LIMIT 1")
    suspend fun idOf(phoneNumber: String, callStartedAt: Long): Long?

    @Query("UPDATE typed_digits SET digits = :digits, saved_at = :savedAt WHERE id = :id")
    suspend fun update(id: Long, digits: String, savedAt: Long)

    /** One row per call: replaces the digits already kept for it, or adds the row. */
    @Transaction
    suspend fun upsert(entry: TypedDigitsEntity) {
        val id = idOf(entry.phoneNumber, entry.callStartedAtMillis)
        if (id == null) insert(entry) else update(id, entry.digits, entry.savedAtMillis)
    }

    @Insert
    suspend fun insert(entry: TypedDigitsEntity): Long

    @Query("DELETE FROM typed_digits WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM typed_digits")
    suspend fun deleteAll()

    @Query("DELETE FROM typed_digits WHERE saved_at < :before")
    suspend fun deleteOlderThan(before: Long)
}
