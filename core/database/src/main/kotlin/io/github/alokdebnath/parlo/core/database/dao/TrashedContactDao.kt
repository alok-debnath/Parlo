package io.github.alokdebnath.parlo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import io.github.alokdebnath.parlo.core.database.model.TrashedContactEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashedContactDao {
    @Query("SELECT * FROM trashed_contacts ORDER BY deleted_at DESC")
    fun observeAll(): Flow<List<TrashedContactEntity>>

    @Query("SELECT * FROM trashed_contacts WHERE id IN (:ids)")
    suspend fun byIds(ids: Collection<Long>): List<TrashedContactEntity>

    @Insert
    suspend fun insert(contact: TrashedContactEntity): Long

    @Query("DELETE FROM trashed_contacts WHERE id IN (:ids)")
    suspend fun delete(ids: Collection<Long>)

    @Query("DELETE FROM trashed_contacts WHERE deleted_at < :before")
    suspend fun deleteOlderThan(before: Long)
}
