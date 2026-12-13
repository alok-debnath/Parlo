package io.github.alokdebnath.parlo.flavor

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.AssistanceResult
import io.github.alokdebnath.parlo.core.recording.AssistantProblem
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** The call assistant as seen in the Play build: never available. */
@Singleton
internal class NoCallAssistance @Inject constructor() : CallAssistance {
    override val isSupported = false
    override val enabled: Flow<Boolean> = flowOf(false)
    override val carrierBackupOff: Flow<Boolean> = flowOf(false)
    override val active: StateFlow<ActiveAssistance?> = MutableStateFlow(null)
    override val lastError: StateFlow<AssistantProblem?> = MutableStateFlow(null)
    override val lastResult: StateFlow<AssistanceResult?> = MutableStateFlow(null)

    override fun attach(scope: CoroutineScope) = Unit

    override fun sendToAssistant(callId: String) = Unit

    override fun takeOver(callId: String) = Unit

    override fun setListening(callId: String, on: Boolean) = Unit
}

@Module
@InstallIn(SingletonComponent::class)
internal interface NoCallAssistanceModule {
    @Binds
    fun callAssistance(assistance: NoCallAssistance): CallAssistance
}
