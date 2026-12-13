package io.github.alokdebnath.parlo.feature.recorder

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import io.github.alokdebnath.parlo.core.recorder.RecorderState
import io.github.alokdebnath.parlo.core.recorder.RestoreRecordings
import io.github.alokdebnath.parlo.core.recorder.RestoreResult
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecordingSettingsUiState(
    val recorder: RecorderState = RecorderState(),
    val settings: RecordingSettings = RecordingSettings(),
    val developerOptionsOn: Boolean = false,
    val assistantEnabled: Boolean = false,
    val assistantRingSeconds: Int = 0,
    val restore: RestoreStatus = RestoreStatus.Idle,
)

sealed interface RestoreStatus {
    data object Idle : RestoreStatus

    data object Running : RestoreStatus

    /** [permanent]: the system will not ask again, only the app's settings page can grant it. */
    data class Denied(val permanent: Boolean) : RestoreStatus

    data object Failed : RestoreStatus

    data class Done(val result: RestoreResult) : RestoreStatus
}

@HiltViewModel
class RecordingSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
    private val restoreRecordings: RestoreRecordings,
) : ViewModel() {
    private val developerOptions = MutableStateFlow(developerOptionsOn())
    private val restore = MutableStateFlow<RestoreStatus>(RestoreStatus.Idle)

    val uiState: StateFlow<RecordingSettingsUiState> =
        combine(
            recorder.state,
            settings.recordingSettings,
            developerOptions,
            settings.callAssistantSettings,
            restore,
        ) { recorderState, recording, developer, assistant, restoreStatus ->
            RecordingSettingsUiState(
                recorderState,
                recording,
                developer,
                assistant.enabled,
                assistant.ringSeconds,
                restoreStatus,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingSettingsUiState())

    /** Re-reads what may have changed while the user was in system Settings. */
    fun refresh() {
        developerOptions.value = developerOptionsOn()
        viewModelScope.launch { recorder.refresh() }
    }

    /** Whether the recorder answers and accepts the app right now; also updates the status card. */
    suspend fun check(): Boolean = recorder.verify()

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

    /** The audio permission was refused; [permanent] when the system will not ask again. */
    fun restoreDenied(permanent: Boolean) {
        restore.value = RestoreStatus.Denied(permanent)
    }

    /** Hides the result of the last restore. */
    fun clearRestore() {
        if (restore.value !is RestoreStatus.Running) restore.value = RestoreStatus.Idle
    }

    /** Adds back recordings and voice messages found in shared storage; needs the audio permission. */
    fun restore() {
        if (restore.value == RestoreStatus.Running) return
        restore.value = RestoreStatus.Running
        viewModelScope.launch {
            restore.value = try {
                RestoreStatus.Done(restoreRecordings())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RestoreStatus.Failed
            }
        }
    }

    fun update(transform: (RecordingSettings) -> RecordingSettings) {
        viewModelScope.launch { settings.updateRecordingSettings(transform) }
    }

    private fun developerOptionsOn() =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
}
