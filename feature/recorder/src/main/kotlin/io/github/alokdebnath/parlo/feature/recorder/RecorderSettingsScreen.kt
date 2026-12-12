package io.github.alokdebnath.parlo.feature.recorder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ListGroup
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.model.AutoRecord
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.recorder.PairingService
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import io.github.alokdebnath.parlo.core.recorder.RecorderState
import io.github.alokdebnath.parlo.core.recorder.message
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

data class RecordingSettingsUiState(
    val recorder: RecorderState = RecorderState(),
    val settings: RecordingSettings = RecordingSettings(),
    val developerOptionsOn: Boolean = false,
    val assistantEnabled: Boolean = false,
)

@HiltViewModel
class RecordingSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val developerOptions = MutableStateFlow(developerOptionsOn())

    val uiState: StateFlow<RecordingSettingsUiState> =
        combine(
            recorder.state,
            settings.recordingSettings,
            developerOptions,
            settings.callAssistantSettings,
        ) { recorderState, recording, developer, assistant ->
            RecordingSettingsUiState(recorderState, recording, developer, assistant.enabled)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingSettingsUiState())

    /** Re-reads what may have changed while the user was in system Settings. */
    fun refresh() {
        developerOptions.value = developerOptionsOn()
        viewModelScope.launch { recorder.refresh() }
    }

    fun startRecorder() {
        viewModelScope.launch {
            recorder.ensureRunning(settings.recordingSettings.first().mode == RecorderMode.KeepRunning)
        }
    }

    fun stopRecorder() {
        viewModelScope.launch { recorder.shutDown() }
    }

    fun unpair() {
        viewModelScope.launch { recorder.unpair() }
    }

    fun update(transform: (RecordingSettings) -> RecordingSettings) {
        viewModelScope.launch { settings.updateRecordingSettings(transform) }
    }

    private fun developerOptionsOn() =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
}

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
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    LargeHeaderList(
        title = stringResource(R.string.feature_recorder_record_calls),
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.feature_recorder_back),
                )
            }
        },
    ) {
        item(key = "status") { RecorderStatusCard(state, viewModel, context) }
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
            item(key = "numbers") { SelectedNumbers(state.settings.selectedNumbers, viewModel) }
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
                    subtitle = stringResource(
                        R.string.feature_recorder_assistant_row_summary,
                        stringResource(
                            if (state.assistantEnabled) {
                                R.string.feature_recorder_assistant_on
                            } else {
                                R.string.feature_recorder_assistant_off
                            },
                        ),
                    ),
                    onClick = onOpenCallAssistant,
                )
            },
        )
        cardGroup(
            "library",
            rows = listOf(
                { ParloRow(title = stringResource(R.string.feature_recorder_recordings), onClick = onOpenRecordings) },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_recorder_record_developer_options),
                        onClick = { context.openDeveloperOptions() },
                    )
                },
            ),
        )
        item(key = "consent") {
            Text(
                text = stringResource(R.string.feature_recorder_record_consent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun RecorderStatusCard(
    state: RecordingSettingsUiState,
    viewModel: RecordingSettingsViewModel,
    context: Context,
) {
    val recorder = state.recorder
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(recorder.availability.title()), style = MaterialTheme.typography.titleLarge)
            val explanation = recorder.problem?.let { stringResource(it.message()) }
                ?: stringResource(recorder.availability.summary(state.developerOptionsOn))
            Text(
                explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                when (recorder.availability) {
                    RecorderAvailability.NotPaired -> Button(onClick = {
                        PairingService.start(context)
                        context.openDeveloperOptions()
                    }) { Text(stringResource(R.string.feature_recorder_record_set_up)) }

                    RecorderAvailability.Stopped -> {
                        Button(onClick = viewModel::startRecorder) {
                            Text(stringResource(R.string.feature_recorder_record_start))
                        }
                        TextButton(onClick = {
                            PairingService.start(context)
                            context.openDeveloperOptions()
                        }) { Text(stringResource(R.string.feature_recorder_record_pair_again)) }
                    }

                    RecorderAvailability.Starting -> Unit

                    RecorderAvailability.Running -> OutlinedButton(onClick = viewModel::stopRecorder) {
                        Text(stringResource(R.string.feature_recorder_record_stop))
                    }
                }
                if (recorder.availability != RecorderAvailability.NotPaired) {
                    TextButton(onClick = viewModel::unpair) {
                        Text(stringResource(R.string.feature_recorder_record_unpair))
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedNumbers(numbers: Set<String>, viewModel: RecordingSettingsViewModel) {
    var input by rememberSaveable { mutableStateOf("") }
    ListGroup(Modifier.padding(bottom = 12.dp)) {
        numbers.sorted().forEach { number ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            ) {
                Text(number, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { viewModel.update { it.copy(selectedNumbers = it.selectedNumbers - number) } }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.feature_recorder_remove))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.feature_recorder_phone_number)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = input.any(Char::isDigit),
                onClick = {
                    val number = input.trim()
                    viewModel.update { it.copy(selectedNumbers = it.selectedNumbers + number) }
                    input = ""
                },
            ) { Text(stringResource(R.string.feature_recorder_add)) }
        }
    }
}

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
