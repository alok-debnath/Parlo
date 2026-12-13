package io.github.alokdebnath.parlo.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.blocking.SystemBlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.caller.ContactsCallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.calllog.SystemCallLogRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.contacts.RoomContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.SystemContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.SystemContactsRepository
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.notes.RoomCallNotesRepository
import io.github.alokdebnath.parlo.core.data.repository.LocalRecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.LocalVoiceMessagesRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.data.settings.DataStoreSettingsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.typed.RoomTypedDigitsRepository
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRecordingsRepository(impl: LocalRecordingsRepository): RecordingsRepository

    @Binds
    abstract fun bindVoiceMessagesRepository(impl: LocalVoiceMessagesRepository): VoiceMessagesRepository

    @Binds
    abstract fun bindCallerInfoRepository(impl: ContactsCallerInfoRepository): CallerInfoRepository

    @Binds
    abstract fun bindCallLogRepository(impl: SystemCallLogRepository): CallLogRepository

    @Binds
    abstract fun bindContactsRepository(impl: SystemContactsRepository): ContactsRepository

    @Binds
    abstract fun bindContactGroupsRepository(impl: SystemContactGroupsRepository): ContactGroupsRepository

    @Binds
    abstract fun bindContactTrashRepository(impl: RoomContactTrashRepository): ContactTrashRepository

    @Binds
    abstract fun bindBlockedNumbersRepository(impl: SystemBlockedNumbersRepository): BlockedNumbersRepository

    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun bindTypedDigitsRepository(impl: RoomTypedDigitsRepository): TypedDigitsRepository

    @Binds
    abstract fun bindCallNotesRepository(impl: RoomCallNotesRepository): CallNotesRepository
}
