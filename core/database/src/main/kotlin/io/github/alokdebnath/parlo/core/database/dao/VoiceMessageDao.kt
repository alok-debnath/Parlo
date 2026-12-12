package io.github.alokdebnath.parlo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import io.github.alokdebnath.parlo.core.database.model.VoiceMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceMessageDao {
    @Query("SELECT * FROM voice_messages ORDER BY received_at DESC")
    fun observeAll(): Flow<List<VoiceMessageEntity>>

    @Query("SELECT COUNT(*) FROM voice_messages WHERE is_new = 1")
    fun observeNewCount(): Flow<Int>

    @Query("SELECT * FROM voice_messages WHERE id = :id")
    suspend fun get(id: Long): VoiceMessageEntity?

    @Query("SELECT file_path FROM voice_messages")
    suspend fun filePaths(): List<String>

    @Insert
    suspend fun insert(message: VoiceMessageEntity): Long

    @Query("UPDATE voice_messages SET is_new = 0 WHERE id = :id")
    suspend fun markHeard(id: Long)

    @Query("DELETE FROM voice_messages WHERE id = :id")
    suspend fun delete(id: Long)
}
