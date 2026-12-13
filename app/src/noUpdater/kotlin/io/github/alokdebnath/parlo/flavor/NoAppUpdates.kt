package io.github.alokdebnath.parlo.flavor

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Updates in builds without the updater: the play build, and full builds not made for GitHub
 * (F-Droid's, local ones). Their store, or the user, updates them. See `parlo.distribution` in
 * app/build.gradle.kts.
 */
@Singleton
internal class NoAppUpdates @Inject constructor() : AppUpdates {
    override val isSupported = false
    override val status: StateFlow<UpdateStatus> = MutableStateFlow(UpdateStatus.Unknown)
    override val autoCheck: Flow<Boolean> = flowOf(false)
    override val dismissedVersion: Flow<String?> = flowOf(null)

    override fun start() = Unit

    override fun check() = Unit

    override fun update() = Unit

    override fun dismiss(version: String) = Unit

    override fun setAutoCheck(enabled: Boolean) = Unit
}

@Module
@InstallIn(SingletonComponent::class)
internal interface NoAppUpdatesModule {
    @Binds
    fun appUpdates(updates: NoAppUpdates): AppUpdates
}
