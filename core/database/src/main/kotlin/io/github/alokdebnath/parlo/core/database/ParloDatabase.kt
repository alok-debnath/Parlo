package io.github.alokdebnath.parlo.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.dao.TrashedContactDao
import io.github.alokdebnath.parlo.core.database.dao.VoiceMessageDao
import io.github.alokdebnath.parlo.core.database.model.RecordingEntity
import io.github.alokdebnath.parlo.core.database.model.TrashedContactEntity
import io.github.alokdebnath.parlo.core.database.model.VoiceMessageEntity

@Database(
    entities = [RecordingEntity::class, TrashedContactEntity::class, VoiceMessageEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class ParloDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    abstract fun trashedContactDao(): TrashedContactDao

    abstract fun voiceMessageDao(): VoiceMessageDao
}
