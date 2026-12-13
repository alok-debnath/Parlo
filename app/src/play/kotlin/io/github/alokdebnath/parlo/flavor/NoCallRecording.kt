package io.github.alokdebnath.parlo.flavor

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.recording.ActiveRecording
import io.github.alokdebnath.parlo.core.recording.CallRecording
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.core.recording.ResumeAction
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** Recording as seen in the Play build: never available. */
@Singleton
internal class NoCallRecording @Inject constructor() : CallRecording {
    override val isSupported = false
    override val active: StateFlow<ActiveRecording?> = MutableStateFlow(null)
    override val lastError: StateFlow<RecordingProblem?> = MutableStateFlow(null)

    override val paused: Flow<Boolean> = flowOf(false)

    override val resumeAction: Flow<ResumeAction> = flowOf(ResumeAction.OpenSetup)

    override suspend fun refreshStatus() = Unit

    override suspend fun resume() = false

    override fun attach(scope: CoroutineScope) = Unit

    override fun toggle(callId: String) = Unit
}

@Module
@InstallIn(SingletonComponent::class)
internal interface NoCallRecordingModule {
    @Binds
    fun callRecording(recording: NoCallRecording): CallRecording
}
