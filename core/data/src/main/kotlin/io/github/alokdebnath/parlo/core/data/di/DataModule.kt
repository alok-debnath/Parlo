package io.github.alokdebnath.parlo.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.caller.ContactsCallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.calllog.SystemCallLogRepository
import io.github.alokdebnath.parlo.core.data.repository.LocalRecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.settings.DataStoreSettingsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRecordingsRepository(impl: LocalRecordingsRepository): RecordingsRepository

    @Binds
    abstract fun bindCallerInfoRepository(impl: ContactsCallerInfoRepository): CallerInfoRepository

    @Binds
    abstract fun bindCallLogRepository(impl: SystemCallLogRepository): CallLogRepository

    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository
}
