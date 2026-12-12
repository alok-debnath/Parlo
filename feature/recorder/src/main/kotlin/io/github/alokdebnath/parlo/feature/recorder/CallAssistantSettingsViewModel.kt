package io.github.alokdebnath.parlo.feature.recorder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.recorder.GreetingClip
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GreetingClipState(
    val exists: Boolean = false,
    val recording: Boolean = false,
    val playing: Boolean = false,
    val elapsedMillis: Long = 0,
    val lengthMillis: Long = 0,
)

data class CallAssistantUiState(
    val settings: CallAssistantSettings = CallAssistantSettings(),
    val recorderSetUp: Boolean = true,
    val clip: GreetingClipState = GreetingClipState(),
    val previewing: Boolean = false,
    /** A string resource telling the user why something did not work; null when there is nothing to say. */
    val message: Int? = null,
)

@HiltViewModel
class CallAssistantSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    recorder: RecorderManager,
    private val greeting: GreetingClip,
) : ViewModel() {
    private val clip = MutableStateFlow(GreetingClipState())
    private val previewing = MutableStateFlow(false)
    private val message = MutableStateFlow<Int?>(null)

    private var recordJob: Job? = null

    @Volatile private var stopRequested = false
    private var player: GreetingClip.Playback? = null
    private var playbackStart: Job? = null
    private var tts: TextToSpeech? = null

    @Volatile private var ttsReady = false
    private var previewTimeout: Job? = null

    val uiState: StateFlow<CallAssistantUiState> = combine(
        settings.callAssistantSettings,
        recorder.state,
        clip,
        previewing,
        message,
    ) { current, recorderState, clipState, preview, notice ->
        CallAssistantUiState(
            settings = current,
            recorderSetUp = recorderState.availability != RecorderAvailability.NotPaired,
            clip = clipState,
            previewing = preview,
            message = notice,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CallAssistantUiState())

    init {
        viewModelScope.launch { clip.value = loadClip() }
    }

    fun dismissMessage() {
        message.value = null
    }

    fun update(transform: (CallAssistantSettings) -> CallAssistantSettings) {
        viewModelScope.launch { settings.updateCallAssistantSettings(transform) }
    }

    fun hasMicPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    fun startRecording() {
        if (recordJob?.isActive == true || !hasMicPermission()) return
        stopPlayback()
        stopRequested = false
        clip.update { it.copy(recording = true, elapsedMillis = 0) }
        message.value = null
        recordJob = viewModelScope.launch {
            try {
                val millis = greeting.record({ stopRequested }) { elapsed ->
                    clip.update { it.copy(elapsedMillis = elapsed) }
                }
                if (millis > 0) {
                    update {
                        it.copy(greeting = GreetingChoice.RecordedFile, greetingFilePath = greeting.file.path)
                    }
                } else if (!stopRequested) {
                    message.value = R.string.feature_recorder_assistant_record_failed
                }
            } finally {
                // Also on cancellation: never leave a stuck "recording" state.
                withContext(NonCancellable) { clip.value = loadClip() }
            }
        }
    }

    fun stopRecording() {
        stopRequested = true
    }

    fun togglePlayback() {
        if (clip.value.playing || playbackStart?.isActive == true) {
            stopPlayback()
            return
        }
        if (!clip.value.exists) return
        playbackStart = viewModelScope.launch {
            val started = greeting.play { failed ->
                stopPlayback()
                if (failed) message.value = R.string.feature_recorder_assistant_play_failed
            }
            if (started == null) {
                message.value = R.string.feature_recorder_assistant_play_failed
            } else {
                player = started
                clip.update { it.copy(playing = true) }
            }
        }
    }

    fun deleteRecording() {
        stopPlayback()
        viewModelScope.launch {
            greeting.delete()
            clip.value = GreetingClipState()
        }
        update { it.copy(greetingFilePath = "") }
    }

    /** Reads the greeting text aloud on the phone's speaker, or stops if it is already doing so. */
    fun previewSpoken(text: String) {
        if (previewing.value) {
            stopPreview()
            return
        }
        val line = text.ifBlank {
            context.getString(io.github.alokdebnath.parlo.core.recorder.R.string.core_recorder_default_greeting)
        }
        previewing.value = true
        message.value = null
        previewTimeout?.cancel()
        previewTimeout = viewModelScope.launch {
            delay(PREVIEW_TIMEOUT_MILLIS)
            stopPreview()
            message.value = R.string.feature_recorder_assistant_preview_failed
        }
        val engine = tts
        if (engine != null && ttsReady) {
            speak(engine, line)
        } else {
            var created: TextToSpeech? = null
            created = TextToSpeech(context) { status ->
                val ready = created
                if (status == TextToSpeech.SUCCESS && ready != null) {
                    ttsReady = true
                    speak(ready, line)
                } else {
                    previewFailed()
                }
            }
            tts = created
        }
    }

    private fun speak(engine: TextToSpeech, text: String) {
        val language = engine.setLanguage(Locale.getDefault())
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            previewFailed()
            return
        }
        engine.setOnUtteranceProgressListener(
            object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = endPreview()

                override fun onStop(utteranceId: String?, interrupted: Boolean) = endPreview()

                override fun onError(utteranceId: String?, errorCode: Int) = previewFailed()

                @Deprecated("Replaced by onError(String, Int)")
                override fun onError(utteranceId: String?) = previewFailed()
            },
        )
        if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "parlo-preview") != TextToSpeech.SUCCESS) {
            previewFailed()
        }
    }

    private fun endPreview() {
        previewTimeout?.cancel()
        previewing.value = false
    }

    private fun previewFailed() {
        endPreview()
        message.value = R.string.feature_recorder_assistant_preview_failed
    }

    private fun stopPreview() {
        tts?.stop()
        endPreview()
    }

    /** The screen is no longer in front: silence the preview and playback, and end a recording. */
    fun onScreenStopped() {
        stopPlayback()
        stopPreview()
        stopRequested = true
    }

    private fun stopPlayback() {
        playbackStart?.cancel()
        playbackStart = null
        player?.release()
        player = null
        clip.update { it.copy(playing = false) }
    }

    private suspend fun loadClip(): GreetingClipState {
        val length = greeting.lengthMillis()
        return GreetingClipState(exists = length != null, lengthMillis = length ?: 0)
    }

    private companion object {
        const val PREVIEW_TIMEOUT_MILLIS = 30_000L
    }

    override fun onCleared() {
        stopRequested = true
        previewTimeout?.cancel()
        player?.release()
        tts?.shutdown()
    }
}
