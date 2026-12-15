package io.github.alokdebnath.parlo.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import io.github.alokdebnath.parlo.core.database.dao.CallNoteDao
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.dao.TrashedContactDao
import io.github.alokdebnath.parlo.core.database.dao.TypedDigitsDao
import io.github.alokdebnath.parlo.core.database.dao.VoiceMessageDao
import io.github.alokdebnath.parlo.core.database.model.CallNoteEntity
import io.github.alokdebnath.parlo.core.database.model.ConversationMetaEntity
import io.github.alokdebnath.parlo.core.database.model.MessageBlockRuleEntity
import io.github.alokdebnath.parlo.core.database.model.MessageDraftEntity
import io.github.alokdebnath.parlo.core.database.model.MessageReminderEntity
import io.github.alokdebnath.parlo.core.database.model.QuickReplyEntity
import io.github.alokdebnath.parlo.core.database.model.RecordingEntity
import io.github.alokdebnath.parlo.core.database.model.ScheduledMessageEntity
import io.github.alokdebnath.parlo.core.database.model.StarredMessageEntity
import io.github.alokdebnath.parlo.core.database.model.TrashedContactEntity
import io.github.alokdebnath.parlo.core.database.model.TypedDigitsEntity
import io.github.alokdebnath.parlo.core.database.model.VoiceMessageEntity

@Database(
    entities = [
        RecordingEntity::class,
        TrashedContactEntity::class,
        VoiceMessageEntity::class,
        TypedDigitsEntity::class,
        CallNoteEntity::class,
        ConversationMetaEntity::class,
        MessageDraftEntity::class,
        ScheduledMessageEntity::class,
        MessageBlockRuleEntity::class,
        StarredMessageEntity::class,
        QuickReplyEntity::class,
        MessageReminderEntity::class,
    ],
    version = 8,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
    ],
)
abstract class ParloDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    abstract fun trashedContactDao(): TrashedContactDao

    abstract fun voiceMessageDao(): VoiceMessageDao

    abstract fun typedDigitsDao(): TypedDigitsDao

    abstract fun callNoteDao(): CallNoteDao

    abstract fun messagingDao(): MessagingDao
}
