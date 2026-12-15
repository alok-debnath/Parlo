package io.github.alokdebnath.parlo.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.database.ParloDatabase
import io.github.alokdebnath.parlo.core.database.dao.CallNoteDao
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.dao.TrashedContactDao
import io.github.alokdebnath.parlo.core.database.dao.TypedDigitsDao
import io.github.alokdebnath.parlo.core.database.dao.VoiceMessageDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ParloDatabase =
        Room.databaseBuilder(context, ParloDatabase::class.java, "parlo.db").build()

    @Provides
    fun provideRecordingDao(database: ParloDatabase): RecordingDao = database.recordingDao()

    @Provides
    fun provideTrashedContactDao(database: ParloDatabase): TrashedContactDao = database.trashedContactDao()

    @Provides
    fun provideVoiceMessageDao(database: ParloDatabase): VoiceMessageDao = database.voiceMessageDao()

    @Provides
    fun provideTypedDigitsDao(database: ParloDatabase): TypedDigitsDao = database.typedDigitsDao()

    @Provides
    fun provideCallNoteDao(database: ParloDatabase): CallNoteDao = database.callNoteDao()

    @Provides
    fun provideMessagingDao(database: ParloDatabase): MessagingDao = database.messagingDao()
}
