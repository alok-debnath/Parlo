package io.github.alokdebnath.parlo.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.repository.LocalRecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRecordingsRepository(impl: LocalRecordingsRepository): RecordingsRepository
}
