package io.github.alokdebnath.parlo.feature.recorder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.dimmed
import io.github.alokdebnath.parlo.core.designsystem.component.findActivity
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.AutoRecord
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.recorder.PairingService
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderProblem
import io.github.alokdebnath.parlo.core.recorder.RestoreRecordings
import io.github.alokdebnath.parlo.core.recorder.message
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object RecorderSettingsKey : NavKey

/** Settings → Record calls. */
@Composable
fun RecorderSettingsScreen(
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenCallAssistant: () -> Unit,
    viewModel: RecordingSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val openSettings = rememberIntentLauncher()
    val askToRestore = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.restore()
        } else {
            val canAskAgain = context.findActivity()
                ?.shouldShowRequestPermissionRationale(RestoreRecordings.permission) == true
            viewModel.restoreDenied(permanent = !canAskAgain)
        }
    }
    LaunchedEffect(state.restore) {
        if (state.restore is RestoreStatus.Done || state.restore == RestoreStatus.Failed) {
            delay(RESTORE_STATUS_MILLIS)
            viewModel.clearRestore()
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    var showComputer by remember { mutableStateOf(false) }
    if (showComputer) {
        StartFromComputerSheet(viewModel = viewModel, onDismiss = { showComputer = false })
    }
    LargeHeaderList(
        title = stringResource(R.string.feature_recorder_record_calls),
        navigationIcon = {
            ParloBackButton(onBack)
        },
    ) {
        singleCard("status") { RecorderStatusCard(state, viewModel, context) }
        cardGroup(
            "auto",
            header = resources.getString(R.string.feature_recorder_record_auto),
            rows = AutoRecord.entries.map { rule ->
                {
                    RadioRow(
                        title = stringResource(rule.label()),
                        selected = state.settings.autoRecord == rule,
                        onSelect = { viewModel.update { it.copy(autoRecord = rule) } },
                    )
                }
            },
        )
        if (state.settings.autoRecord == AutoRecord.SelectedNumbers) {
            singleCard("numbers") { SelectedNumbers(state.settings.selectedNumbers, viewModel) }
        }
        cardGroup(
            "mode",
            header = resources.getString(R.string.feature_recorder_record_mode),
            rows = RecorderMode.entries.map { mode ->
                {
                    RadioRow(
                        title = stringResource(mode.label()),
                        subtitle = stringResource(mode.summary()),
                        selected = state.settings.mode == mode,
                        onSelect = { viewModel.update { it.copy(mode = mode) } },
                    )
                }
            },
        )
        cardGroup(
            "assistant",
            rows = listOf {
                ParloRow(
                    title = stringResource(R.string.feature_recorder_assistant),
                    subtitle = stringResource(R.string.feature_recorder_assistant_row_summary),
                    value = if (state.assistantEnabled) {
                        pluralStringResource(
                            R.plurals.feature_recorder_assistant_on_ring,
                            state.assistantRingSeconds,
                            state.assistantRingSeconds,
                        )
                    } else {
                        stringResource(R.string.feature_recorder_assistant_off)
                    },
                    onClick = onOpenCallAssistant,
                )
            },
        )
        cardGroup(
            "library",
            rows = listOf(
                { ParloRow(title = stringResource(R.string.feature_recorder_recordings), onClick = onOpenRecordings) },
                {
                    val running = state.restore == RestoreStatus.Running
                    val blocked = (state.restore as? RestoreStatus.Denied)?.permanent == true
                    ParloRow(
                        title = stringResource(R.string.feature_recorder_restore),
                        modifier = Modifier.dimmed(running),
                        subtitleContent = { RestoreSubtitle(state.restore) },
                        onClick = when {
                            running -> null
                            blocked -> ({ openSettings(context.appDetailsIntent()) })
                            else -> ({ askToRestore.launch(RestoreRecordings.permission) })
                        },
                    )
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_recorder_record_developer_options),
                        onClick = { context.openDeveloperOptions() },
                    )
                },
            ),
        )
        cardGroup(
            "computer",
            rows = listOf {
                ParloRow(
                    title = stringResource(R.string.feature_recorder_computer),
                    subtitle = stringResource(R.string.feature_recorder_computer_summary),
                    onClick = { showComputer = true },
                )
            },
        )
        item(key = "consent") {
            Text(
                text = stringResource(R.string.feature_recorder_record_consent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
            )
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

/** What the status card says; the whole card body swaps when any of it changes. */
private data class StatusContent(
    val availability: RecorderAvailability,
    val problem: RecorderProblem?,
    val developerOptionsOn: Boolean,
)

/** Padding of the quiet text buttons grouped under a card's main action. */
internal val QuietButtonPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)

@Composable
private fun ColumnScope.RecorderStatusCard(
    state: RecordingSettingsUiState,
    viewModel: RecordingSettingsViewModel,
    context: Context,
) {
    val recorder = state.recorder
    AnimatedContent(
        targetState = StatusContent(recorder.availability, recorder.problem, state.developerOptionsOn),
        transitionSpec = {
            (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.96f))
                .togetherWith(fadeOut(ParloMotion.standard()))
                .using(SizeTransform(clip = false))
        },
        label = "recorder status",
        // The card always spans the width; only what is inside it changes.
        modifier = Modifier.fillMaxWidth(),
    ) { content ->
        val availability = content.availability
        val startingDescription = stringResource(R.string.feature_recorder_record_state_starting)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(availability.title()), style = MaterialTheme.typography.titleLarge)
            val explanation = content.problem?.let { stringResource(it.message()) }
                ?: stringResource(availability.summary(content.developerOptionsOn))
            Text(
                explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // One clear main action across the card, as One UI lays them out.
            val primary = Modifier.fillMaxWidth().padding(top = 8.dp)
            when (availability) {
                RecorderAvailability.NotPaired -> ParloButton(
                    text = stringResource(R.string.feature_recorder_record_set_up),
                    onClick = {
                        PairingService.start(context)
                        context.openDeveloperOptions()
                    },
                    modifier = primary,
                )

                RecorderAvailability.Stopped -> ParloButton(
                    text = stringResource(R.string.feature_recorder_record_start),
                    onClick = viewModel::startRecorder,
                    modifier = primary,
                )

                // The title already says Starting; a bar shows it is under way.
                RecorderAvailability.Starting -> LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = startingDescription
                        }
                        .padding(top = 20.dp, bottom = 14.dp)
                        .height(4.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                RecorderAvailability.Running -> ParloButton(
                    text = stringResource(R.string.feature_recorder_record_stop),
                    onClick = viewModel::stopRecorder,
                    style = ButtonStyle.Tonal,
                    modifier = primary,
                )
            }
            // Rarer actions, quieter, together and centred under the full-width main action.
            // Unpair stays reachable while starting, so a start that hangs never traps the user.
            if (availability != RecorderAvailability.NotPaired) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    if (availability == RecorderAvailability.Stopped) {
                        ParloButton(
                            text = stringResource(R.string.feature_recorder_record_pair_again),
                            onClick = {
                                PairingService.start(context)
                                context.openDeveloperOptions()
                            },
                            style = ButtonStyle.Text,
                            contentPadding = QuietButtonPadding,
                        )
                    }
                    ParloButton(
                        text = stringResource(R.string.feature_recorder_record_unpair),
                        onClick = viewModel::unpair,
                        style = ButtonStyle.Text,
                        contentPadding = QuietButtonPadding,
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedNumbers(numbers: Set<String>, viewModel: RecordingSettingsViewModel) {
    val input = rememberTextFieldState()
    // Removal is saved at once; the row just stays drawn until its exit animation is done.
    var removing by remember { mutableStateOf(emptySet<String>()) }
    fun add() {
        val number = input.text.toString().trim()
        if (number.any(Char::isDigit)) {
            removing -= number
            viewModel.update { it.copy(selectedNumbers = it.selectedNumbers + number) }
            input.clearText()
        }
    }
    Column(Modifier.fillMaxWidth().animateContentSize(ParloMotion.standard())) {
        (numbers + removing).sorted().forEach { number ->
            key(number) {
                val shown = remember { MutableTransitionState(false).apply { targetState = true } }
                shown.targetState = number !in removing
                if (number in removing) {
                    LaunchedEffect(Unit) {
                        delay(REMOVE_MILLIS)
                        removing -= number
                    }
                }
                AnimatedVisibility(
                    visibleState = shown,
                    enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                    ) {
                        Text(number, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        ParloIconButton(
                            icon = ParloIcons.X,
                            contentDescription = stringResource(R.string.feature_recorder_remove),
                            onClick = {
                                removing += number
                                viewModel.update { it.copy(selectedNumbers = it.selectedNumbers - number) }
                            },
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            ParloTextField(
                state = input,
                hint = stringResource(R.string.feature_recorder_phone_number),
                clearDescription = stringResource(R.string.feature_recorder_clear),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                onKeyboardAction = { add() },
            )
            ParloButton(
                text = stringResource(R.string.feature_recorder_add),
                onClick = ::add,
                style = ButtonStyle.Text,
                enabled = input.text.any(Char::isDigit),
            )
        }
    }
}

private const val REMOVE_MILLIS = 250L

/** The restore row's second line: what it does, then what the last run did, with progress while it works. */
@Composable
private fun RestoreSubtitle(status: RestoreStatus) {
    AnimatedContent(
        targetState = status,
        transitionSpec = { fadeIn(tween(FADE_MILLIS)) togetherWith fadeOut(tween(FADE_MILLIS)) },
        contentKey = { it::class },
        label = "restoreStatus",
    ) { shown ->
        Column(
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val idle = shown == RestoreStatus.Idle
            Text(
                text = if (idle) stringResource(R.string.feature_recorder_restore_summary) else restoreMessage(shown),
                style = ParloThemeExtras.typography.listCaption,
                color = if (idle) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            if (shown == RestoreStatus.Running) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@Composable
private fun restoreMessage(status: RestoreStatus): String = when (status) {
    RestoreStatus.Idle, RestoreStatus.Running -> stringResource(R.string.feature_recorder_restore_running)

    is RestoreStatus.Denied -> stringResource(
        if (status.permanent) {
            R.string.feature_recorder_restore_denied_permanent
        } else {
            R.string.feature_recorder_restore_denied
        },
    )

    RestoreStatus.Failed -> stringResource(R.string.feature_recorder_restore_failed)

    is RestoreStatus.Done ->
        if (status.result.recordings + status.result.voiceMessages == 0) {
            stringResource(R.string.feature_recorder_restore_none)
        } else {
            stringResource(
                R.string.feature_recorder_restore_done,
                pluralStringResource(
                    R.plurals.feature_recorder_restore_recordings,
                    status.result.recordings,
                    status.result.recordings,
                ),
                pluralStringResource(
                    R.plurals.feature_recorder_restore_messages,
                    status.result.voiceMessages,
                    status.result.voiceMessages,
                ),
            )
        }
}

internal fun Context.appDetailsIntent(): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

private const val RESTORE_STATUS_MILLIS = 6_000L
private const val FADE_MILLIS = 150

private fun Context.openDeveloperOptions() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Developer options are off: About phone is where they are turned on.
        startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun RecorderAvailability.title() = when (this) {
    RecorderAvailability.NotPaired -> R.string.feature_recorder_record_state_not_set_up
    RecorderAvailability.Stopped -> R.string.feature_recorder_record_state_stopped
    RecorderAvailability.Starting -> R.string.feature_recorder_record_state_starting
    RecorderAvailability.Running -> R.string.feature_recorder_record_state_running
}

private fun RecorderAvailability.summary(developerOptionsOn: Boolean) = when (this) {
    RecorderAvailability.NotPaired -> if (developerOptionsOn) {
        R.string.feature_recorder_record_setup_steps
    } else {
        R.string.feature_recorder_record_setup_developer
    }

    RecorderAvailability.Stopped -> R.string.feature_recorder_record_stopped_summary

    RecorderAvailability.Starting -> R.string.feature_recorder_record_starting_summary

    RecorderAvailability.Running -> R.string.feature_recorder_record_running_summary
}

private fun AutoRecord.label() = when (this) {
    AutoRecord.Off -> R.string.feature_recorder_record_auto_off
    AutoRecord.AllCalls -> R.string.feature_recorder_record_auto_all
    AutoRecord.UnsavedNumbers -> R.string.feature_recorder_record_auto_unsaved
    AutoRecord.SelectedNumbers -> R.string.feature_recorder_record_auto_selected
}

private fun RecorderMode.label() = when (this) {
    RecorderMode.KeepRunning -> R.string.feature_recorder_record_mode_keep
    RecorderMode.PerCall -> R.string.feature_recorder_record_mode_per_call
}

private fun RecorderMode.summary() = when (this) {
    RecorderMode.KeepRunning -> R.string.feature_recorder_record_mode_keep_summary
    RecorderMode.PerCall -> R.string.feature_recorder_record_mode_per_call_summary
}
