package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.SliderRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.cardItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallStyle

@Composable
internal fun CallDisplayPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Page(R.string.feature_settings_call_display, navigator, loaded = state.loaded) {
        cardItem("display") {
            IllustratedChoice(
                options = CallDisplay.entries,
                selected = state.call.callDisplay,
                onSelect = { option -> viewModel.updateCall { it.copy(callDisplay = option) } },
                label = { option ->
                    stringResource(option.label())
                },
                description = stringResource(R.string.feature_settings_display_summary),
            ) { option -> CallDisplayPreview(option) }
        }
        cardItem("style") {
            Column {
                IllustratedChoice(
                    options = CallStyle.entries,
                    selected = state.call.callStyle,
                    onSelect = { style -> viewModel.updateCall { it.copy(callStyle = style) } },
                    label = { style -> stringResource(style.label()) },
                    description = stringResource(R.string.feature_settings_style_title),
                ) { style -> CallStylePreview(style) }
                ParloButton(
                    text = stringResource(R.string.feature_settings_style_preview),
                    onClick = navigator::previewCallDesign,
                    style = ButtonStyle.Tonal,
                    backdrop = Backdrop.Page,
                    icon = ParloIcons.PhoneFill,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ParloSpacing.cardMargin, vertical = 12.dp),
                )
            }
        }
    }
}

internal fun CallDisplay.label() = when (this) {
    CallDisplay.FullScreen -> R.string.feature_settings_display_full
    CallDisplay.PopUp -> R.string.feature_settings_display_popup
}

internal fun CallStyle.label() = when (this) {
    CallStyle.OneUi -> R.string.feature_settings_style_oneui
    CallStyle.Classic -> R.string.feature_settings_style_classic
    CallStyle.Poster -> R.string.feature_settings_style_poster
}

@Composable
internal fun CallAlertsPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val open = rememberIntentLauncher()
    Page(R.string.feature_settings_call_alerts, navigator, loaded = state.loaded) {
        cardGroup(
            "ringtone",
            rows = listOf {
                Link(R.string.feature_settings_ringtone, R.string.feature_settings_ringtone_summary, external = true) {
                    open(Intent(Settings.ACTION_SOUND_SETTINGS))
                }
            },
        )
        cardGroup(
            "alerts",
            rows = listOf(
                {
                    SwitchRow(
                        stringResource(
                            R.string.feature_settings_vibrate_answer,
                        ),
                        state.call.vibrateOnAnswer,
                        { on ->
                            viewModel.updateCall { it.copy(vibrateOnAnswer = on) }
                        },
                    )
                },
                {
                    SwitchRow(stringResource(R.string.feature_settings_vibrate_end), state.call.vibrateOnEnd, { on ->
                        viewModel.updateCall { it.copy(vibrateOnEnd = on) }
                    })
                },
                {
                    SwitchRow(stringResource(R.string.feature_settings_end_tone), state.call.endTone, { on ->
                        viewModel.updateCall { it.copy(endTone = on) }
                    })
                },
            ),
        )
    }
}

@Composable
internal fun AnsweringPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val open = rememberIntentLauncher()
    val resources = LocalResources.current
    Page(R.string.feature_settings_answering, navigator, loaded = state.loaded) {
        cardGroup(
            "answer",
            rows = listOf(
                {
                    SwitchRow(
                        stringResource(
                            R.string.feature_settings_volume_up_answers,
                        ),
                        state.call.volumeUpAnswers,
                        { on ->
                            viewModel.updateCall { it.copy(volumeUpAnswers = on) }
                        },
                    )
                },
                {
                    // The delay belongs to auto answer: it unfolds under the switch when it's on.
                    Column {
                        SwitchRow(
                            stringResource(R.string.feature_settings_auto_answer),
                            state.call.autoAnswerOnHeadset,
                            { on -> viewModel.updateCall { it.copy(autoAnswerOnHeadset = on) } },
                            subtitle = stringResource(R.string.feature_settings_auto_answer_summary),
                        )
                        AnimatedVisibility(
                            visible = state.call.autoAnswerOnHeadset,
                            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                        ) {
                            SliderRow(
                                title = stringResource(R.string.feature_settings_auto_answer_delay_title),
                                value = state.call.autoAnswerDelaySeconds,
                                range = 2..10,
                                onChange = { seconds ->
                                    viewModel.updateCall { it.copy(autoAnswerDelaySeconds = seconds) }
                                },
                                valueText = { resources.getQuantityString(R.plurals.feature_settings_seconds, it, it) },
                            )
                        }
                    }
                },
                {
                    Link(
                        R.string.feature_settings_side_key_ends,
                        R.string.feature_settings_side_key_summary,
                        external = true,
                    ) {
                        open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                },
            ),
        )
        cardGroup(
            "other",
            header = resources.getString(R.string.feature_settings_other),
            rows = listOf(
                {
                    SwitchRow(
                        stringResource(R.string.feature_settings_proximity),
                        state.call.proximityScreenOff,
                        { on -> viewModel.updateCall { it.copy(proximityScreenOff = on) } },
                        subtitle = stringResource(R.string.feature_settings_proximity_summary),
                    )
                },
                {
                    SwitchRow(
                        stringResource(R.string.feature_settings_keep_typed),
                        state.call.keepTypedDigits,
                        viewModel::setKeepTypedDigits,
                        subtitle = stringResource(R.string.feature_settings_keep_typed_summary),
                    )
                },
            ),
        )
    }
}

@Composable
internal fun QuickDeclinePage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val messenger = rememberMessenger()
    val deletedText = stringResource(R.string.feature_settings_message_deleted)
    val undo = stringResource(R.string.feature_settings_undo)
    val messages = state.call.quickDeclineMessages
    // Identical messages get distinct keys, so each row keeps its identity as others come and go.
    val keyed = remember(messages) {
        val seen = mutableMapOf<String, Int>()
        messages.mapIndexed { index, message ->
            val n = seen.merge(message, 1, Int::plus)
            Triple(index, message, "$message#$n")
        }
    }
    val actions = listOf(
        BottomAction(
            ParloIcons.Plus,
            stringResource(R.string.feature_settings_add_message),
            onClick = { editing = messages.size },
        ),
    )
    Page(R.string.feature_settings_quick_decline, navigator, loaded = state.loaded, bottomActions = actions) {
        cardGroup(
            "messages",
            keyedRows = keyed.map { (index, message, key) ->
                key to {
                    ParloRow(
                        title = message,
                        onClick = { editing = index },
                        trailing = {
                            ParloIconButton(
                                icon = ParloIcons.MinusCircle,
                                contentDescription = stringResource(R.string.feature_settings_delete),
                                onClick = {
                                    viewModel.updateCall { settings ->
                                        settings.copy(
                                            quickDeclineMessages = settings.quickDeclineMessages.filterIndexed { i, _ ->
                                                i != index
                                            },
                                        )
                                    }
                                    // Put it back after the message that was above it, wherever that is now.
                                    val above = messages.getOrNull(index - 1)
                                    messenger.show(deletedText, undo) {
                                        viewModel.updateCallDetached { settings ->
                                            val list = settings.quickDeclineMessages.toMutableList()
                                            val at = (above?.let { list.indexOf(it) + 1 } ?: 0).coerceIn(0, list.size)
                                            if (list.getOrNull(at) != message) list.add(at, message)
                                            settings.copy(quickDeclineMessages = list)
                                        }
                                    }
                                },
                            )
                        },
                    )
                }
            },
        )
        if (messages.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.feature_settings_no_messages),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.animateItem().padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
                )
            }
        }
    }
    val text = rememberTextFieldState()
    // Each opening starts from the message being edited (or empty for a new one).
    LaunchedEffect(editing) { editing?.let { text.setTextAndPlaceCursorAtEnd(messages.getOrNull(it).orEmpty()) } }
    val save = {
        val trimmed = text.text.toString().trim()
        val index = editing
        if (index != null && trimmed.isNotEmpty()) {
            viewModel.updateCall { settings ->
                val list = settings.quickDeclineMessages.toMutableList()
                if (index < list.size) list[index] = trimmed else list += trimmed
                settings.copy(quickDeclineMessages = list)
            }
            editing = null
        }
    }
    ParloDialog(
        visible = editing != null,
        onDismiss = { editing = null },
        confirmLabel = stringResource(R.string.feature_settings_save),
        onConfirm = { save() },
        confirmEnabled = text.text.isNotBlank(),
    ) {
        ParloTextField(
            state = text,
            hint = stringResource(R.string.feature_settings_message_hint),
            clearDescription = stringResource(R.string.feature_settings_clear),
            modifier = Modifier.padding(horizontal = 24.dp),
            backdrop = Backdrop.Overlay,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
        )
    }
}
