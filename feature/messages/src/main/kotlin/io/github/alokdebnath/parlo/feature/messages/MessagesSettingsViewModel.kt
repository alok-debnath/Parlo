package io.github.alokdebnath.parlo.feature.messages

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.messaging.backup.BackupResult
import io.github.alokdebnath.parlo.core.messaging.backup.MessageBackup
import io.github.alokdebnath.parlo.core.messaging.backup.NotDefaultSmsAppException
import io.github.alokdebnath.parlo.core.messaging.backup.UnsupportedBackupException
import io.github.alokdebnath.parlo.core.model.MessagingSettings
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a backup or restore stands. */
sealed interface BackupProgress {
    data object Idle : BackupProgress

    /** Running: [done] of [total] messages, [total] null while unknown. */
    data class Running(val exporting: Boolean, val done: Int, val total: Int?) : BackupProgress

    data class Done(val exporting: Boolean, val result: BackupResult) : BackupProgress

    data class Failed(val exporting: Boolean, val reason: Reason) : BackupProgress {
        enum class Reason { NotDefaultApp, UnknownFile, Other }
    }
}

data class MessagesSettingsUiState(
    val settings: MessagingSettings = MessagingSettings(),
    val isDefault: Boolean = false,
    val backup: BackupProgress = BackupProgress.Idle,
)

@HiltViewModel
class MessagesSettingsViewModel @Inject constructor(
    private val application: Application,
    private val settings: SettingsRepository,
    private val backup: MessageBackup,
    @ApplicationScope private val appScope: CoroutineScope,
) : AndroidViewModel(application) {
    private val isDefault = MutableStateFlow(SmsRole.isHeld(application))
    private val progress = MutableStateFlow<BackupProgress>(BackupProgress.Idle)
    private var running: Job? = null

    val uiState: StateFlow<MessagesSettingsUiState> =
        combine(settings.messagingSettings, isDefault, progress, ::MessagesSettingsUiState)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                MessagesSettingsUiState(isDefault = isDefault.value),
            )

    fun refresh() {
        isDefault.value = SmsRole.isHeld(application)
    }

    fun update(transform: (MessagingSettings) -> MessagingSettings) {
        viewModelScope.launch { settings.updateMessagingSettings(transform) }
    }

    /** Writes every message to [target]; runs on in the app's scope if the page closes. */
    fun export(target: Uri) = run(exporting = true) {
        backup.export(target) { done, total -> progress.value = BackupProgress.Running(true, done, total) }
    }

    /** Adds the messages in [source] that aren't on the phone yet. */
    fun import(source: Uri) = run(exporting = false) {
        backup.import(source) { done, total -> progress.value = BackupProgress.Running(false, done, total) }
    }

    fun cancelBackup() {
        running?.cancel()
        progress.value = BackupProgress.Idle
    }

    fun dismissBackupResult() = progress.update { if (it is BackupProgress.Running) it else BackupProgress.Idle }

    private fun run(exporting: Boolean, block: suspend () -> BackupResult) {
        if (running?.isActive == true) return
        progress.value = BackupProgress.Running(exporting, 0, null)
        running = appScope.launch {
            progress.value = try {
                BackupProgress.Done(exporting, block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: NotDefaultSmsAppException) {
                BackupProgress.Failed(exporting, BackupProgress.Failed.Reason.NotDefaultApp)
            } catch (e: UnsupportedBackupException) {
                Log.w(TAG, "Not a backup Parlo can read", e)
                BackupProgress.Failed(exporting, BackupProgress.Failed.Reason.UnknownFile)
            } catch (e: Exception) {
                Log.w(TAG, "Backup failed", e)
                BackupProgress.Failed(exporting, BackupProgress.Failed.Reason.Other)
            }
        }
    }

    private companion object {
        const val TAG = "MessagesSettings"
    }
}
