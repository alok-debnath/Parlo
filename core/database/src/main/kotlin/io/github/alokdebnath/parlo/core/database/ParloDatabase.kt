package io.github.alokdebnath.parlo.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.model.RecordingEntity

@Database(
    entities = [RecordingEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ParloDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
}
