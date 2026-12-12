package io.github.alokdebnath.parlo.feature.recorder

import android.Manifest
import android.provider.Settings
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SliderRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.UplinkRoute
import io.github.alokdebnath.parlo.core.recorder.GreetingRecorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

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
    val openSettings = rememberIntentLauncher()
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
            ParloBackButton(onBack)
        },
    ) {
        state.message?.let { notice ->
            singleCard("message") {
                Notice(text = stringResource(notice), actionLabel = null, onAction = viewModel::dismissMessage)
            }
        }
        if (!state.recorderSetUp) {
            singleCard("setup") { NotSetUpCard(onOpenRecordCalls) }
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
        // Everything below belongs to the assistant: it eases away while the assistant is off.
        if (settings.enabled) {
            cardGroup(
                "limits",
                rows = listOf(
                    {
                        SliderRow(
                            title = stringResource(R.string.feature_recorder_assistant_ring),
                            value = settings.ringSeconds,
                            range = CallAssistantSettings.MIN_RING_SECONDS..CallAssistantSettings.MAX_RING_SECONDS,
                            step = 5,
                            onChange = { seconds -> viewModel.update { it.copy(ringSeconds = seconds) } },
                            valueText = { resources.getString(R.string.feature_recorder_assistant_seconds, it) },
                        )
                    },
                    {
                        SliderRow(
                            title = stringResource(R.string.feature_recorder_assistant_length),
                            value = settings.maxMessageSeconds,
                            range = MESSAGE_SECONDS,
                            step = 10,
                            onChange = { seconds -> viewModel.update { it.copy(maxMessageSeconds = seconds) } },
                            valueText = { resources.getString(R.string.feature_recorder_assistant_seconds, it) },
                        )
                    },
                ),
            )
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

                GreetingChoice.Spoken -> singleCard("spoken") {
                    SpokenGreeting(settings.greetingText, state.previewing, viewModel)
                }

                GreetingChoice.RecordedFile -> singleCard("recorded") {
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
                singleCard("mic-denied") {
                    Notice(
                        text = stringResource(R.string.feature_recorder_assistant_mic_denied),
                        actionLabel = if (micBlocked) {
                            stringResource(R.string.feature_recorder_assistant_open_settings)
                        } else {
                            null
                        },
                        onAction = {
                            openSettings(context.appDetailsIntent())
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
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
                )
            }
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun Notice(text: String, actionLabel: String?, onAction: () -> Unit) {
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

@Composable
private fun NotSetUpCard(onOpenRecordCalls: () -> Unit) {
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

/** Play or Stop; the label and icon morph into each other instead of swapping. */
@Composable
private fun PlayStopButton(playing: Boolean, onClick: () -> Unit) {
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.9f))
                .togetherWith(fadeOut(ParloMotion.standard()))
                .using(SizeTransform(clip = false))
        },
        label = "play or stop",
    ) { isPlaying ->
        ParloButton(
            text = stringResource(
                if (isPlaying) R.string.feature_recorder_assistant_stop else R.string.feature_recorder_assistant_play,
            ),
            onClick = onClick,
            style = ButtonStyle.Tonal,
            icon = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
        )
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
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ParloTextField(
            value = input,
            onValueChange = {
                edited = true
                input = it
            },
            label = stringResource(R.string.feature_recorder_assistant_greeting_text),
            hint = stringResource(R.string.feature_recorder_assistant_greeting_default),
            clearDescription = stringResource(R.string.feature_recorder_clear),
            singleLine = false,
            minLines = 3,
        )
        PlayStopButton(playing = previewing, onClick = { viewModel.previewSpoken(input) })
    }
}

@Composable
private fun RecordedGreeting(clip: GreetingClipState, onRecord: () -> Unit, viewModel: CallAssistantSettingsViewModel) {
    val haptics = rememberHaptics()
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
                        PlayStopButton(playing = clip.playing, onClick = viewModel::togglePlayback)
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

private const val TEXT_SAVE_DELAY_MILLIS = 400L

private val MESSAGE_SECONDS = CallAssistantSettings.MIN_MESSAGE_SECONDS..CallAssistantSettings.MAX_MESSAGE_SECONDS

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
