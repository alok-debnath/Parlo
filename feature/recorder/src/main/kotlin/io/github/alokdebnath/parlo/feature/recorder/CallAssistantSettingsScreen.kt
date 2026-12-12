package io.github.alokdebnath.parlo.feature.recorder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ListGroup
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.UplinkRoute
import io.github.alokdebnath.parlo.core.recorder.GreetingRecorder
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import java.io.File
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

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
) : ViewModel() {
    private val clip = MutableStateFlow(GreetingClipState())
    private val previewing = MutableStateFlow(false)
    private val message = MutableStateFlow<Int?>(null)
    private val greetingFile = File(File(context.filesDir, "greeting"), "greeting.wav")

    private var recordJob: Job? = null

    @Volatile private var stopRequested = false
    private var player: MediaPlayer? = null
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
        clip.value = GreetingClipState(exists = greetingFile.isFile, lengthMillis = clipLength())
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
            val tmp = File(greetingFile.parentFile, "recording.tmp").apply { parentFile?.mkdirs() }
            try {
                val millis = GreetingRecorder.record(tmp, { stopRequested }) { elapsed ->
                    clip.update { it.copy(elapsedMillis = elapsed) }
                }
                if (millis > 0 && tmp.renameTo(greetingFile)) {
                    update { it.copy(greeting = GreetingChoice.RecordedFile, greetingFilePath = greetingFile.path) }
                } else if (millis <= 0 && !stopRequested) {
                    message.value = R.string.feature_recorder_assistant_record_failed
                }
            } finally {
                // Also on cancellation: never leave a half-written file or a stuck "recording" state.
                tmp.delete()
                clip.value = GreetingClipState(exists = greetingFile.isFile, lengthMillis = clipLength())
            }
        }
    }

    fun stopRecording() {
        stopRequested = true
    }

    fun togglePlayback() {
        if (clip.value.playing) {
            stopPlayback()
            return
        }
        if (!greetingFile.isFile) return
        val next = MediaPlayer()
        try {
            next.setDataSource(greetingFile.path)
            next.setOnCompletionListener { stopPlayback() }
            next.setOnErrorListener { _, _, _ ->
                stopPlayback()
                message.value = R.string.feature_recorder_assistant_play_failed
                true
            }
            next.prepare()
            next.start()
            player = next
            clip.update { it.copy(playing = true) }
        } catch (_: Exception) {
            next.release()
            message.value = R.string.feature_recorder_assistant_play_failed
        }
    }

    fun deleteRecording() {
        stopPlayback()
        greetingFile.delete()
        update { it.copy(greetingFilePath = "") }
        clip.value = GreetingClipState()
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
        player?.release()
        player = null
        clip.update { it.copy(playing = false) }
    }

    private fun clipLength(): Long {
        if (!greetingFile.isFile) return 0
        // 16-bit mono at the recorder's sample rate, after a 44-byte header.
        return ((greetingFile.length() - 44).coerceAtLeast(0)) * 1000L / (GreetingRecorder.SAMPLE_RATE * 2)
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

@Serializable
data object CallAssistantSettingsKey : NavKey

/** Settings → Record calls → Call assistant. */
@Composable
fun CallAssistantSettingsScreen(
    onBack: () -> Unit,
    onOpenRecordCalls: () -> Unit,
    viewModel: CallAssistantSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val settings = state.settings
    val context = LocalContext.current
    val activity = LocalActivity.current
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var micBlocked by rememberSaveable { mutableStateOf(false) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        // Once Android stops showing the dialog, only system Settings can grant it.
        micBlocked = !granted && activity?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
        } == true
        if (granted) viewModel.startRecording()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onScreenStopped() }
    LargeHeaderList(
        title = stringResource(R.string.feature_recorder_assistant),
        navigationIcon = {
            ParloIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.feature_recorder_back),
                onClick = onBack,
            )
        },
    ) {
        state.message?.let { notice ->
            item(key = "message") {
                Notice(text = stringResource(notice), actionLabel = null, onAction = viewModel::dismissMessage)
            }
        }
        if (!state.recorderSetUp) {
            item(key = "setup") { NotSetUpCard(onOpenRecordCalls) }
        }
        cardGroup(
            "enabled",
            rows = listOf {
                SwitchRow(
                    title = stringResource(R.string.feature_recorder_assistant_enable),
                    subtitle = stringResource(R.string.feature_recorder_assistant_enable_summary),
                    checked = settings.enabled,
                    onCheckedChange = { on -> viewModel.update { it.copy(enabled = on) } },
                )
            },
        )
        item(key = "ring") {
            SliderCard(
                title = stringResource(R.string.feature_recorder_assistant_ring),
                value = settings.ringSeconds,
                range = CallAssistantSettings.MIN_RING_SECONDS..CallAssistantSettings.MAX_RING_SECONDS,
                step = 5,
                onChange = { seconds -> viewModel.update { it.copy(ringSeconds = seconds) } },
            )
        }
        item(key = "length") {
            SliderCard(
                title = stringResource(R.string.feature_recorder_assistant_length),
                value = settings.maxMessageSeconds,
                range = CallAssistantSettings.MIN_MESSAGE_SECONDS..CallAssistantSettings.MAX_MESSAGE_SECONDS,
                step = 10,
                onChange = { seconds -> viewModel.update { it.copy(maxMessageSeconds = seconds) } },
            )
        }
        cardGroup(
            "skip",
            rows = listOf {
                SwitchRow(
                    title = stringResource(R.string.feature_recorder_assistant_skip),
                    subtitle = stringResource(R.string.feature_recorder_assistant_skip_summary),
                    checked = settings.skipContacts,
                    onCheckedChange = { on -> viewModel.update { it.copy(skipContacts = on) } },
                )
            },
        )
        cardGroup(
            "greeting",
            header = resources.getString(R.string.feature_recorder_assistant_greeting),
            rows = GreetingChoice.entries.map { choice ->
                {
                    RadioRow(
                        title = stringResource(choice.label()),
                        selected = settings.greeting == choice,
                        onSelect = { viewModel.update { it.copy(greeting = choice) } },
                    )
                }
            },
        )
        when (settings.greeting) {
            GreetingChoice.ToneOnly -> Unit

            GreetingChoice.Spoken -> item(key = "spoken") {
                SpokenGreeting(settings.greetingText, state.previewing, viewModel)
            }

            GreetingChoice.RecordedFile -> item(key = "recorded") {
                RecordedGreeting(
                    clip = state.clip,
                    onRecord = {
                        if (viewModel.hasMicPermission()) {
                            viewModel.startRecording()
                        } else {
                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    viewModel = viewModel,
                )
            }
        }
        if (settings.greeting == GreetingChoice.RecordedFile && micDenied && !viewModel.hasMicPermission()) {
            item(key = "mic-denied") {
                Notice(
                    text = stringResource(R.string.feature_recorder_assistant_mic_denied),
                    actionLabel = if (micBlocked) {
                        stringResource(
                            R.string.feature_recorder_assistant_open_settings,
                        )
                    } else {
                        null
                    },
                    onAction = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                )
            }
        }
        cardGroup(
            "route",
            header = resources.getString(R.string.feature_recorder_assistant_advanced),
            rows = UplinkRoute.entries.map { route ->
                {
                    RadioRow(
                        title = stringResource(route.label()),
                        selected = settings.uplinkRoute == route,
                        onSelect = { viewModel.update { it.copy(uplinkRoute = route) } },
                    )
                }
            },
        )
        item(key = "route-note") {
            Text(
                text = stringResource(R.string.feature_recorder_assistant_route_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
            )
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun Notice(text: String, actionLabel: String?, onAction: () -> Unit) {
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (actionLabel != null) ParloButton(text = actionLabel, onClick = onAction, style = ButtonStyle.Text)
        }
    }
}

@Composable
private fun NotSetUpCard(onOpenRecordCalls: () -> Unit) {
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.feature_recorder_assistant_needs_recorder),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.feature_recorder_assistant_needs_recorder_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ParloButton(
                text = stringResource(R.string.feature_recorder_assistant_go_record_calls),
                onClick = onOpenRecordCalls,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun SliderCard(title: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    val steps = (range.last - range.first) / step - 1
    var dragging by remember { mutableStateOf(value.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    // Follow the saved value, but never while a finger is moving the slider.
    LaunchedEffect(value) { if (!isDragging) dragging = value.toFloat() }
    val seconds = stringResource(R.string.feature_recorder_assistant_seconds, dragging.roundToInt())
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    seconds,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = dragging,
                onValueChange = {
                    isDragging = true
                    if (it.roundToInt() != dragging.roundToInt()) haptics.tick()
                    dragging = it
                },
                onValueChangeFinished = {
                    isDragging = false
                    onChange(dragging.roundToInt())
                },
                modifier = Modifier.semantics { stateDescription = seconds },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = steps.coerceAtLeast(0),
            )
        }
    }
}

@Composable
private fun SpokenGreeting(text: String, previewing: Boolean, viewModel: CallAssistantSettingsViewModel) {
    var input by rememberSaveable { mutableStateOf(text) }
    var edited by rememberSaveable { mutableStateOf(false) }
    // The saved text may arrive after the first frame; show it unless the user has started typing.
    LaunchedEffect(text) { if (!edited) input = text }
    // One DataStore write when typing pauses, not one per key.
    LaunchedEffect(input) {
        if (edited && input != text) {
            delay(TEXT_SAVE_DELAY_MILLIS)
            viewModel.update { settings -> settings.copy(greetingText = input) }
        }
    }
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    edited = true
                    input = it
                },
                label = { Text(stringResource(R.string.feature_recorder_assistant_greeting_text)) },
                placeholder = { Text(stringResource(R.string.feature_recorder_assistant_greeting_default)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            ParloButton(
                text = stringResource(
                    if (previewing) {
                        R.string.feature_recorder_assistant_stop
                    } else {
                        R.string.feature_recorder_assistant_play
                    },
                ),
                onClick = { viewModel.previewSpoken(input) },
                style = ButtonStyle.Tonal,
            )
        }
    }
}

@Composable
private fun RecordedGreeting(clip: GreetingClipState, onRecord: () -> Unit, viewModel: CallAssistantSettingsViewModel) {
    val haptics = rememberHaptics()
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val seconds = (if (clip.recording) clip.elapsedMillis else clip.lengthMillis) / 1000
            Text(
                text = when {
                    clip.recording -> stringResource(
                        R.string.feature_recorder_assistant_recording,
                        seconds,
                        GreetingRecorder.MAX_MILLIS / 1000,
                    )

                    clip.exists -> stringResource(R.string.feature_recorder_assistant_recorded, seconds)

                    else -> stringResource(R.string.feature_recorder_assistant_no_recording)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            AnimatedContent(
                targetState = clip.recording to clip.exists,
                transitionSpec = {
                    (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.96f))
                        .togetherWith(fadeOut(ParloMotion.standard()))
                        .using(SizeTransform(clip = false))
                },
                label = "greeting actions",
            ) { (recording, exists) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recording) {
                        ParloButton(
                            text = stringResource(R.string.feature_recorder_assistant_stop),
                            onClick = {
                                haptics.confirm()
                                viewModel.stopRecording()
                            },
                        )
                    } else {
                        ParloButton(
                            text = stringResource(
                                if (exists) {
                                    R.string.feature_recorder_assistant_record_again
                                } else {
                                    R.string.feature_recorder_assistant_record
                                },
                            ),
                            onClick = onRecord,
                        )
                        if (exists) {
                            ParloButton(
                                text = stringResource(
                                    if (clip.playing) {
                                        R.string.feature_recorder_assistant_stop
                                    } else {
                                        R.string.feature_recorder_assistant_play
                                    },
                                ),
                                onClick = viewModel::togglePlayback,
                                style = ButtonStyle.Tonal,
                            )
                            ParloButton(
                                text = stringResource(R.string.feature_recorder_assistant_delete),
                                onClick = viewModel::deleteRecording,
                                style = ButtonStyle.Text,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TEXT_SAVE_DELAY_MILLIS = 400L

private fun GreetingChoice.label() = when (this) {
    GreetingChoice.ToneOnly -> R.string.feature_recorder_assistant_greeting_tone
    GreetingChoice.Spoken -> R.string.feature_recorder_assistant_greeting_spoken
    GreetingChoice.RecordedFile -> R.string.feature_recorder_assistant_greeting_recorded
}

private fun UplinkRoute.label() = when (this) {
    UplinkRoute.Auto -> R.string.feature_recorder_assistant_route_auto
    UplinkRoute.InCallMusic -> R.string.feature_recorder_assistant_route_music
    UplinkRoute.CallScreening -> R.string.feature_recorder_assistant_route_screening
}
