package io.github.alokdebnath.parlo.core.updater

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates

@Module
@InstallIn(SingletonComponent::class)
internal interface UpdaterModule {
    @Binds
    fun appUpdates(updater: Updater): AppUpdates
}
