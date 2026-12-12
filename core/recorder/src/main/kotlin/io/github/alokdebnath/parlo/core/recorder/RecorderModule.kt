package io.github.alokdebnath.parlo.core.recorder

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import io.github.alokdebnath.parlo.core.recording.CallRecording

@Module
@InstallIn(SingletonComponent::class)
internal interface RecorderModule {
    @Binds
    fun callRecording(recorder: CallRecorder): CallRecording

    @Binds
    fun callAssistance(assistant: CallAssistant): CallAssistance
}
