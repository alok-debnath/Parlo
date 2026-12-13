package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import io.github.alokdebnath.parlo.core.data.updates.PARLO_RELEASES_URL
import io.github.alokdebnath.parlo.core.data.updates.UpdateFailure
import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import io.github.alokdebnath.parlo.core.data.updates.installPermissionIntent
import io.github.alokdebnath.parlo.core.data.updates.isWorking
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal data class UpdatesUiState(
    val status: UpdateStatus = UpdateStatus.Unknown,
    val autoCheck: Boolean = true,
    /** False until the saved switch is read, so it never flips from the default. */
    val loaded: Boolean = false,
)

/** About's updates card. Only builds published on GitHub can update themselves ([AppUpdates.isSupported]). */
@HiltViewModel
internal class UpdatesViewModel @Inject constructor(private val updates: AppUpdates) : ViewModel() {
    val supported = updates.isSupported

    val state: StateFlow<UpdatesUiState> = combine(updates.status, updates.autoCheck) { status, auto ->
        UpdatesUiState(status, auto, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpdatesUiState(updates.status.value))

    fun check() = updates.check()

    fun update() = updates.update()

    fun setAutoCheck(enabled: Boolean) = updates.setAutoCheck(enabled)
}

/**
 * Software update, the automatic check and the release notes, as one card. The first row says
 * where things stand in plain words and its tap does the one next step: check, update, allow
 * installing, or try again.
 */
internal fun LazyListScope.updatesCard(state: UpdatesUiState, viewModel: UpdatesViewModel) {
    cardGroup(
        "updates",
        rows = listOf(
            { UpdateRow(state.status, viewModel) },
            {
                SwitchRow(
                    title = stringResource(R.string.feature_settings_update_auto),
                    checked = state.autoCheck,
                    onCheckedChange = viewModel::setAutoCheck,
                    subtitle = stringResource(R.string.feature_settings_update_auto_summary),
                )
            },
            {
                val open = rememberIntentLauncher()
                val notes = (state.status as? UpdateStatus.WithUpdate)?.update?.notesUrl ?: PARLO_RELEASES_URL
                ParloRow(
                    title = stringResource(R.string.feature_settings_update_notes),
                    subtitle = stringResource(R.string.feature_settings_update_notes_summary),
                    onClick = { open(Intent(Intent.ACTION_VIEW, notes.toUri())) },
                )
            },
        ),
    )
}

@Composable
private fun UpdateRow(status: UpdateStatus, viewModel: UpdatesViewModel) {
    val context = LocalContext.current
    val open = rememberIntentLauncher()
    val busy = status is UpdateStatus.Checking || status.isWorking
    val onClick: (() -> Unit)? = when (status) {
        UpdateStatus.Checking, is UpdateStatus.Downloading, is UpdateStatus.Verifying -> null

        // Opens the switch while it is off; the update carries on once the user is back with it on.
        is UpdateStatus.NeedsPermission -> {
            {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    open(installPermissionIntent(context.packageName))
                }
                viewModel.update()
            }
        }

        is UpdateStatus.Available, is UpdateStatus.Installing, is UpdateStatus.Failed -> viewModel::update

        UpdateStatus.Unknown, UpdateStatus.UpToDate, is UpdateStatus.CheckFailed -> viewModel::check
    }
    val summary = updateSummary(status)
    ParloRow(
        title = stringResource(R.string.feature_settings_update),
        onClick = onClick,
        subtitleContent = {
            AnimatedContent(
                targetState = summary,
                transitionSpec = { fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard())) },
                label = "update summary",
                // Says the outcome of a check without the user having to look for it.
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            ) { text ->
                Text(
                    text,
                    style = ParloThemeExtras.typography.listCaption,
                    color = if (status is UpdateStatus.Available || status is UpdateStatus.NeedsPermission) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        trailing = {
            AnimatedVisibility(
                visible = busy,
                enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.gentle()),
                exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.gentle()),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        },
    )
}

@Composable
private fun updateSummary(status: UpdateStatus): String = when (status) {
    UpdateStatus.Unknown -> stringResource(R.string.feature_settings_update_unknown)

    UpdateStatus.Checking -> stringResource(R.string.feature_settings_update_checking)

    UpdateStatus.UpToDate -> stringResource(R.string.feature_settings_update_up_to_date)

    is UpdateStatus.CheckFailed -> stringResource(
        if (status.offline) R.string.feature_settings_update_offline else R.string.feature_settings_update_no_info,
    )

    is UpdateStatus.Available -> stringResource(R.string.feature_settings_update_available, status.update.version)

    // In steps of ten, so the words (and TalkBack) aren't busy with every percent.
    is UpdateStatus.Downloading -> stringResource(
        R.string.feature_settings_update_downloading,
        status.update.version,
        (status.progress * 10).toInt() * 10,
    )

    is UpdateStatus.Verifying -> stringResource(R.string.feature_settings_update_verifying)

    is UpdateStatus.NeedsPermission -> stringResource(R.string.feature_settings_update_permission)

    is UpdateStatus.Installing -> stringResource(R.string.feature_settings_update_installing)

    is UpdateStatus.Failed -> stringResource(
        when (status.reason) {
            UpdateFailure.Download -> R.string.feature_settings_update_failed_download
            UpdateFailure.NotGenuine -> R.string.feature_settings_update_failed_genuine
            UpdateFailure.NotNewer -> R.string.feature_settings_update_failed_newer
            UpdateFailure.Install -> R.string.feature_settings_update_failed_install
        },
    )
}
