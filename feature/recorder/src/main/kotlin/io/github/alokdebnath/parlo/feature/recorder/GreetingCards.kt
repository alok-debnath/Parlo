package io.github.alokdebnath.parlo.feature.recorder

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.cardItem
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.GreetingSlot
import io.github.alokdebnath.parlo.core.recorder.GreetingRecorder
import kotlinx.coroutines.delay

/** What a greeting card needs from the screen around it. */
internal class GreetingActions(
    val viewModel: CallAssistantSettingsViewModel,
    val onRecord: (GreetingSlot) -> Unit,
    val onPickLanguage: (GreetingSlot) -> Unit,
    val onInstallVoice: () -> Unit,
)

/**
 * One greeting: a picker for what callers hear (tone, spoken text, or a recording) and, below it,
 * the card for the chosen kind. [title] says whom the greeting is for.
 */
internal fun LazyListScope.greetingSection(
    slot: GreetingSlot,
    title: String,
    state: CallAssistantUiState,
    actions: GreetingActions,
) {
    val greeting = state.settings.greeting(slot)
    cardItem("$slot-kind") {
        IllustratedChoice(
            options = GreetingChoice.entries,
            selected = greeting.kind,
            onSelect = { kind -> actions.viewModel.update { it.withGreeting(slot) { g -> g.copy(kind = kind) } } },
            label = { stringResource(it.label()) },
            description = title,
        ) { kind -> GreetingPreview(kind) }
    }
    when (greeting.kind) {
        GreetingChoice.ToneOnly -> Unit

        GreetingChoice.Spoken -> singleCard("$slot-spoken") {
            SpokenGreeting(
                slot = slot,
                text = greeting.text,
                defaultText = state.defaultTexts[slot].orEmpty(),
                languageTag = greeting.languageTag,
                voiceMissing = state.voices?.isInstalled(greeting.languageTag) == false,
                previewing = state.previewing == slot,
                actions = actions,
            )
        }

        GreetingChoice.RecordedFile -> singleCard("$slot-recorded") {
            RecordedGreeting(slot, state.clips[slot] ?: GreetingClipState(), actions)
        }
    }
}

/** A small drawing of what each kind of greeting is, inside the picker's phone-shaped frame. */
@Composable
private fun GreetingPreview(kind: GreetingChoice) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = when (kind) {
                GreetingChoice.ToneOnly -> ParloIcons.Waveform
                GreetingChoice.Spoken -> ParloIcons.ChatCircleDots
                GreetingChoice.RecordedFile -> ParloIcons.Microphone
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
    }
}

/** Play or Stop; the label and icon morph into each other instead of swapping. */
@Composable
private fun PlayStopButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Tonal,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    /** The main action fills the card; a quiet one in a row keeps its own width. */
    fillWidth: Boolean = false,
) {
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.9f))
                .togetherWith(fadeOut(ParloMotion.standard()))
                .using(SizeTransform(clip = false))
        },
        label = "play or stop",
        modifier = modifier,
    ) { isPlaying ->
        ParloButton(
            text = stringResource(
                if (isPlaying) R.string.feature_recorder_assistant_stop else R.string.feature_recorder_assistant_play,
            ),
            onClick = onClick,
            style = style,
            contentPadding = contentPadding,
            icon = if (isPlaying) ParloIcons.StopFill else ParloIcons.PlayFill,
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
        )
    }
}

@Composable
private fun SpokenGreeting(
    slot: GreetingSlot,
    text: String,
    defaultText: String,
    languageTag: String,
    voiceMissing: Boolean,
    previewing: Boolean,
    actions: GreetingActions,
) {
    var input by rememberSaveable { mutableStateOf(text) }
    var edited by rememberSaveable { mutableStateOf(false) }
    // The saved text may arrive after the first frame; show it unless the user has started typing.
    LaunchedEffect(text) { if (!edited) input = text }
    // One DataStore write when typing pauses, not one per key.
    LaunchedEffect(input) {
        if (edited && input != text) {
            delay(TEXT_SAVE_DELAY_MILLIS)
            actions.viewModel.update { settings -> settings.withGreeting(slot) { it.copy(text = input) } }
        }
    }
    Column {
        ParloRow(
            title = stringResource(R.string.feature_recorder_assistant_voice_language),
            value = if (languageTag.isBlank()) {
                stringResource(R.string.feature_recorder_assistant_voice_phone, languageName(languageTag))
            } else {
                languageName(languageTag)
            },
            onClick = { actions.onPickLanguage(slot) },
        )
        AnimatedVisibility(
            visible = voiceMissing,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        R.string.feature_recorder_assistant_voice_missing,
                        languageName(languageTag),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                ParloButton(
                    text = stringResource(R.string.feature_recorder_assistant_voice_install),
                    onClick = actions.onInstallVoice,
                    style = ButtonStyle.Text,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ParloTextField(
                value = input,
                onValueChange = {
                    edited = true
                    input = it
                },
                label = stringResource(R.string.feature_recorder_assistant_greeting_text),
                hint = defaultText,
                clearDescription = stringResource(R.string.feature_recorder_clear),
                singleLine = false,
                minLines = 3,
            )
            PlayStopButton(
                playing = previewing,
                onClick = { actions.viewModel.previewSpoken(slot, input) },
                modifier = Modifier.fillMaxWidth(),
                fillWidth = true,
            )
        }
    }
}

@Composable
private fun RecordedGreeting(slot: GreetingSlot, clip: GreetingClipState, actions: GreetingActions) {
    val haptics = rememberHaptics()
    val viewModel = actions.viewModel
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            modifier = Modifier.fillMaxWidth(),
        ) { (recording, exists) ->
            // Recording is the one main action, full width; playing and deleting sit quieter under it.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recording) {
                    ParloButton(
                        text = stringResource(R.string.feature_recorder_assistant_stop),
                        onClick = {
                            haptics.confirm()
                            viewModel.stopRecording()
                        },
                        modifier = Modifier.fillMaxWidth(),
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
                        onClick = { actions.onRecord(slot) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (exists) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            PlayStopButton(
                                playing = clip.playing,
                                onClick = { viewModel.togglePlayback(slot) },
                                style = ButtonStyle.Text,
                                contentPadding = QuietButtonPadding,
                            )
                            ParloButton(
                                text = stringResource(R.string.feature_recorder_assistant_delete),
                                onClick = { viewModel.deleteRecording(slot) },
                                style = ButtonStyle.Text,
                                contentPadding = QuietButtonPadding,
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
