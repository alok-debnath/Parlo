package io.github.alokdebnath.parlo.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.dimmed
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import kotlinx.coroutines.launch

@Composable
internal fun BackupPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val messenger = rememberMessenger()
    val saved = stringResource(R.string.feature_settings_backup_done)
    val saveFailed = stringResource(R.string.feature_settings_backup_failed)
    val restored = stringResource(R.string.feature_settings_restore_done)
    val restoreFailed = stringResource(R.string.feature_settings_restore_failed)
    val working by viewModel.working.collectAsStateWithLifecycle()
    // The work outlives this screen; its result waits in the view model until it is shown.
    LaunchedEffect(Unit) {
        viewModel.results.collect { result ->
            val message = when (result.action) {
                BackupAction.Saving -> if (result.success) saved else saveFailed
                BackupAction.Restoring -> if (result.success) restored else restoreFailed
            }
            messenger.show(message)
        }
    }
    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let { viewModel.runBackup(BackupAction.Saving, it) }
        }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.runBackup(BackupAction.Restoring, it) }
    }
    Page(R.string.feature_settings_backup, navigator) {
        cardGroup(
            "backup",
            rows = listOf(
                {
                    BackupRow(
                        title = R.string.feature_settings_backup_export,
                        busy = working == BackupAction.Saving,
                        enabled = working == null,
                    ) { exporter.launch("parlo-settings.json") }
                },
                {
                    BackupRow(
                        title = R.string.feature_settings_backup_import,
                        busy = working == BackupAction.Restoring,
                        enabled = working == null,
                    ) { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
                },
            ),
        )
    }
}

/** A backup action: dims while another one runs, and shows "Working" on the one that is running. */
@Composable
private fun BackupRow(title: Int, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    ParloRow(
        title = stringResource(title),
        modifier = Modifier.dimmed(!enabled && !busy),
        onClick = if (enabled) onClick else null,
        subtitleContent = {
            AnimatedVisibility(
                visible = busy,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
            ) {
                Text(
                    stringResource(R.string.feature_settings_working),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        trailing = {
            AnimatedVisibility(
                visible = busy,
                enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()),
            ) {
                CircularProgressIndicator(
                    Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    strokeWidth = 2.dp,
                )
            }
        },
    )
}
