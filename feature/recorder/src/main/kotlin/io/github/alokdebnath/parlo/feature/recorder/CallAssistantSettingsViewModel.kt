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
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.GreetingSlot
import io.github.alokdebnath.parlo.core.recorder.GreetingClip
import io.github.alokdebnath.parlo.core.recorder.GreetingText
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import io.github.alokdebnath.parlo.core.recorder.SpokenLine
import io.github.alokdebnath.parlo.core.recorder.VoiceLanguageLoader
import io.github.alokdebnath.parlo.core.recorder.VoiceLanguages
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    val clips: Map<GreetingSlot, GreetingClipState> = emptyMap(),
    /** The greeting being read aloud on the speaker, if any. */
    val previewing: GreetingSlot? = null,
    /** The languages the text-to-speech engine offers; null until it has answered, or if it never does. */
    val voices: VoiceLanguages? = null,
    /** The built-in text each greeting would read, in the language it would be read in. */
    val defaultTexts: Map<GreetingSlot, String> = emptyMap(),
    /** A string resource telling the user why something did not work; null when there is nothing to say. */
    val message: Int? = null,
)

@HiltViewModel
class CallAssistantSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    recorder: RecorderManager,
    private val greeting: GreetingClip,
    private val lines: GreetingText,
    private val voiceLoader: VoiceLanguageLoader,
) : ViewModel() {
    private val clips = MutableStateFlow(GreetingSlot.entries.associateWith { GreetingClipState() })
    private val previewing = MutableStateFlow<GreetingSlot?>(null)
    private val voices = MutableStateFlow<VoiceLanguages?>(null)
    private val message = MutableStateFlow<Int?>(null)

    private var recordJob: Job? = null

    @Volatile private var stopRequested = false
    private var player: GreetingClip.Playback? = null
    private var playingSlot: GreetingSlot? = null
    private var playbackStart: Job? = null
    private var tts: TextToSpeech? = null

    @Volatile private var ttsReady = false
    private var previewTimeout: Job? = null

    /** Only changes with the settings, not with every recording tick. */
    private val defaultTexts = settings.callAssistantSettings.map { current ->
        GreetingSlot.entries.associateWith { lines.resolve(current.greeting(it).copy(text = "")).text }
    }.distinctUntilChanged()

    val uiState: StateFlow<CallAssistantUiState> = combine(
        settings.callAssistantSettings,
        recorder.state,
        clips,
        previewing,
        combine(voices, message, defaultTexts, ::Triple),
    ) { current, recorderState, clipStates, preview, (voiceLanguages, notice, texts) ->
        CallAssistantUiState(
            settings = current,
            recorderSetUp = recorderState.availability != RecorderAvailability.NotSetUp,
            clips = clipStates,
            previewing = preview,
            voices = voiceLanguages,
            defaultTexts = texts,
            message = notice,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        // What is already in memory, so the first frame shows the real toggles and set-up state.
        CallAssistantUiState(
            settings = settings.snapshot.value?.assistant ?: CallAssistantSettings(),
            recorderSetUp = recorder.state.value.availability != RecorderAvailability.NotSetUp,
        ),
    )

    init {
        viewModelScope.launch {
            GreetingSlot.entries.forEach { reloadClip(it) }
        }
        refreshVoices()
    }

    /** Asks the engine again, for when the user comes back from installing a voice. */
    fun refreshVoices() {
        viewModelScope.launch { voices.value = voiceLoader.load() ?: voices.value }
    }

    private fun updateClip(slot: GreetingSlot, transform: (GreetingClipState) -> GreetingClipState) {
        clips.update { it + (slot to transform(it.getValue(slot))) }
    }

    fun dismissMessage() {
        message.value = null
    }

    fun update(transform: (CallAssistantSettings) -> CallAssistantSettings) {
        viewModelScope.launch { settings.updateCallAssistantSettings(transform) }
    }

    fun hasMicPermission() = context.isGranted(Manifest.permission.RECORD_AUDIO)

    fun startRecording(slot: GreetingSlot) {
        if (recordJob?.isActive == true || !hasMicPermission()) return
        stopPlayback()
        stopRequested = false
        updateClip(slot) { it.copy(recording = true, elapsedMillis = 0) }
        message.value = null
        recordJob = viewModelScope.launch {
            try {
                val millis = greeting.record(slot, { stopRequested }) { elapsed ->
                    updateClip(slot) { it.copy(elapsedMillis = elapsed) }
                }
                if (millis > 0) {
                    update {
                        it.withGreeting(slot) { current ->
                            current.copy(kind = GreetingChoice.RecordedFile, filePath = greeting.file(slot).path)
                        }
                    }
                } else if (!stopRequested) {
                    message.value = R.string.feature_recorder_assistant_record_failed
                }
            } finally {
                // Also on cancellation: never leave a stuck "recording" state.
                withContext(NonCancellable) { reloadClip(slot) }
            }
        }
    }

    fun stopRecording() {
        stopRequested = true
    }

    fun togglePlayback(slot: GreetingSlot) {
        if (playingSlot == slot || playbackStart?.isActive == true) {
            stopPlayback()
            return
        }
        if (!clips.value.getValue(slot).exists) return
        stopPlayback()
        playbackStart = viewModelScope.launch {
            val started = greeting.play(slot) { failed ->
                stopPlayback()
                if (failed) message.value = R.string.feature_recorder_assistant_play_failed
            }
            if (started == null) {
                message.value = R.string.feature_recorder_assistant_play_failed
            } else {
                player = started
                playingSlot = slot
                updateClip(slot) { it.copy(playing = true) }
            }
        }
    }

    fun deleteRecording(slot: GreetingSlot) {
        stopPlayback()
        viewModelScope.launch {
            greeting.delete(slot)
            updateClip(slot) { GreetingClipState() }
        }
        update { it.withGreeting(slot) { current -> current.copy(filePath = "") } }
    }

    /** Reads the greeting text aloud on the phone's speaker, or stops if it is already doing so. */
    fun previewSpoken(slot: GreetingSlot, text: String) {
        if (previewing.value != null) {
            stopPreview()
            return
        }
        val line = lines.resolve(uiState.value.settings.greeting(slot).copy(text = text))
        previewing.value = slot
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

    private fun speak(engine: TextToSpeech, line: SpokenLine) {
        val language = engine.setLanguage(line.locale)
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
        if (engine.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, "parlo-preview") != TextToSpeech.SUCCESS) {
            previewFailed()
        }
    }

    private fun endPreview() {
        previewTimeout?.cancel()
        previewing.value = null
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
        playingSlot?.let { slot -> updateClip(slot) { it.copy(playing = false) } }
        playingSlot = null
    }

    private suspend fun reloadClip(slot: GreetingSlot) {
        val length = greeting.lengthMillis(slot)
        updateClip(slot) { GreetingClipState(exists = length != null, lengthMillis = length ?: 0) }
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
