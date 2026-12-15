package io.github.alokdebnath.parlo.feature.messages

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.model.MessagingSettings
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

@Serializable
data object MessagesSettingsKey : NavKey

@Composable
fun MessagesSettingsScreen(
    onBack: () -> Unit,
    onOpenBlockRules: () -> Unit,
    onOpenQuickReplies: () -> Unit,
    viewModel: MessagesSettingsViewModel = hiltViewModel(),
) {
    HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val roleRequest =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refresh() }
    val exportTo =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let(viewModel::export)
        }
    val importFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::import)
    }
    val settings = state.settings
    val sendingHeader = stringResource(R.string.feature_messages_settings_sending)
    val receivingHeader = stringResource(R.string.feature_messages_settings_receiving)
    val protectionHeader = stringResource(R.string.feature_messages_settings_protection)
    val chatHeader = stringResource(R.string.feature_messages_settings_chat)
    val backupHeader = stringResource(R.string.feature_messages_settings_backup)
    val delayHeader = stringResource(R.string.feature_messages_send_delay)
    val codesHeader = stringResource(R.string.feature_messages_delete_codes)
    val offersHeader = stringResource(R.string.feature_messages_delete_offers)
    val defaultYes = stringResource(R.string.feature_messages_default_yes)
    val defaultNo = stringResource(R.string.feature_messages_default_no)
    val backupName = stringResource(R.string.feature_messages_backup_file, LocalDate.now().toString())
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_settings),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        cardGroup(
            key = "default",
            rows = listOf<@Composable () -> Unit> {
                ParloRow(
                    title = stringResource(R.string.feature_messages_default_app),
                    value = if (state.isDefault) defaultYes else defaultNo,
                    onClick = {
                        // Making Parlo the messaging app is one dialog; changing it back is in Android's settings.
                        if (state.isDefault) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                        } else {
                            SmsRole.requestIntent(context)?.let(roleRequest::launch)
                        }
                    },
                )
            },
        )
        cardGroup(
            key = "sending",
            header = sendingHeader,
            rows = listOf<@Composable () -> Unit>(
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_group_mms),
                        subtitle = stringResource(R.string.feature_messages_group_mms_summary),
                        checked = settings.groupAsMms,
                        onCheckedChange = { on -> viewModel.update { it.copy(groupAsMms = on) } },
                    )
                },
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_delivery_reports),
                        subtitle = stringResource(R.string.feature_messages_delivery_reports_summary),
                        checked = settings.deliveryReports,
                        onCheckedChange = { on -> viewModel.update { it.copy(deliveryReports = on) } },
                    )
                },
            ),
        )
        // Undo send: how long a message waits after Send.
        cardGroup(
            key = "delay",
            header = delayHeader,
            rows = MessagingSettings.SEND_DELAYS.map { seconds ->
                {
                    RadioRow(
                        title = if (seconds == 0) {
                            stringResource(R.string.feature_messages_send_delay_off)
                        } else {
                            pluralStringResource(R.plurals.feature_messages_send_delay_seconds, seconds, seconds)
                        },
                        selected = settings.sendDelaySeconds == seconds,
                        onSelect = { viewModel.update { it.copy(sendDelaySeconds = seconds) } },
                    )
                }
            },
        )
        cardGroup(
            key = "receiving",
            header = receivingHeader,
            rows = listOf<@Composable () -> Unit>(
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_auto_download),
                        subtitle = stringResource(R.string.feature_messages_auto_download_summary),
                        checked = settings.autoDownloadMms,
                        onCheckedChange = { on -> viewModel.update { it.copy(autoDownloadMms = on) } },
                    )
                },
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_copy_codes),
                        subtitle = stringResource(R.string.feature_messages_copy_codes_summary),
                        checked = settings.copyCodes,
                        onCheckedChange = { on -> viewModel.update { it.copy(copyCodes = on) } },
                    )
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_messages_notifications),
                        subtitle = stringResource(R.string.feature_messages_notifications_summary),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                    )
                },
            ),
        )
        cardGroup(
            key = "quick-replies",
            rows = listOf<@Composable () -> Unit> {
                ParloRow(
                    title = stringResource(R.string.feature_messages_quick_replies),
                    subtitle = stringResource(R.string.feature_messages_quick_replies_summary),
                    onClick = onOpenQuickReplies,
                )
            },
        )
        cardGroup(
            key = "chat",
            header = chatHeader,
            rows = listOf<@Composable () -> Unit>(
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_sounds),
                        subtitle = stringResource(R.string.feature_messages_sounds_summary),
                        checked = settings.sounds,
                        onCheckedChange = { on -> viewModel.update { it.copy(sounds = on) } },
                    )
                },
                {
                    SwitchRow(
                        title = stringResource(R.string.feature_messages_simple_characters),
                        subtitle = stringResource(R.string.feature_messages_simple_characters_summary),
                        checked = settings.simpleCharacters,
                        onCheckedChange = { on -> viewModel.update { it.copy(simpleCharacters = on) } },
                    )
                },
                {
                    val percent = (settings.textScale * 100).roundToInt()
                    ParloRow(
                        title = stringResource(R.string.feature_messages_text_size),
                        subtitle = stringResource(R.string.feature_messages_text_size_summary),
                        value = stringResource(R.string.feature_messages_text_size_value, percent),
                        trailing = {
                            AnimatedVisibility(
                                visible = percent != 100,
                                enter = fadeIn(ParloMotion.standard()) + expandHorizontally(),
                                exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(),
                            ) {
                                ParloButton(
                                    text = stringResource(R.string.feature_messages_text_size_reset),
                                    onClick = { viewModel.update { it.copy(textScale = 1f) } },
                                    style = ButtonStyle.Text,
                                )
                            }
                        },
                    )
                },
            ),
        )
        cardGroup(
            key = "delete-codes",
            header = codesHeader,
            rows = MessagingSettings.CODE_LIFETIMES.map { hours ->
                {
                    RadioRow(
                        title = when (hours) {
                            0 -> stringResource(R.string.feature_messages_keep)
                            else -> pluralStringResource(R.plurals.feature_messages_after_hours, hours, hours)
                        },
                        selected = settings.deleteCodesAfterHours == hours,
                        onSelect = { viewModel.update { it.copy(deleteCodesAfterHours = hours) } },
                    )
                }
            },
        )
        cardGroup(
            key = "delete-offers",
            header = offersHeader,
            rows = MessagingSettings.OFFER_LIFETIMES.map { days ->
                {
                    RadioRow(
                        title = when (days) {
                            0 -> stringResource(R.string.feature_messages_keep)
                            else -> pluralStringResource(R.plurals.feature_messages_after_days, days, days)
                        },
                        selected = settings.deleteOffersAfterDays == days,
                        onSelect = { viewModel.update { it.copy(deleteOffersAfterDays = days) } },
                    )
                }
            },
        )
        item(key = "delete-note", contentType = "note") {
            Text(
                stringResource(R.string.feature_messages_delete_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp).animateItem(),
            )
        }
        cardGroup(
            key = "protection",
            header = protectionHeader,
            rows = listOf<@Composable () -> Unit> {
                ParloRow(
                    title = stringResource(R.string.feature_messages_block_rules),
                    subtitle = stringResource(R.string.feature_messages_block_rules_summary),
                    onClick = onOpenBlockRules,
                )
            },
        )
        cardGroup(
            key = "backup",
            header = backupHeader,
            rows = listOf<@Composable () -> Unit>(
                {
                    ParloRow(
                        title = stringResource(R.string.feature_messages_backup_export),
                        subtitle = stringResource(R.string.feature_messages_backup_export_summary),
                        onClick = { exportTo.launch(backupName) },
                    )
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_messages_backup_import),
                        subtitle = stringResource(R.string.feature_messages_backup_import_summary),
                        onClick = {
                            importFrom.launch(arrayOf("application/json", "text/xml", "application/xml", "*/*"))
                        },
                    )
                },
            ),
        )
        if (state.backup != BackupProgress.Idle) {
            singleCard(key = "backup-progress") {
                BackupStatus(
                    state.backup,
                    onCancel = viewModel::cancelBackup,
                    onDismiss = viewModel::dismissBackupResult,
                )
            }
        }
    }
}

private fun BackupProgress.Failed.Reason.message(): Int = when (this) {
    BackupProgress.Failed.Reason.NotDefaultApp -> R.string.feature_messages_backup_needs_default
    BackupProgress.Failed.Reason.UnknownFile -> R.string.feature_messages_backup_unknown_file
    BackupProgress.Failed.Reason.Other -> R.string.feature_messages_backup_error
}

@Composable
private fun BackupStatus(progress: BackupProgress, onCancel: () -> Unit, onDismiss: () -> Unit) {
    AnimatedContent(
        targetState = progress,
        contentKey = { it::class },
        transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
        label = "backup",
    ) { shown ->
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (shown) {
                BackupProgress.Idle -> Unit

                is BackupProgress.Running -> {
                    Text(
                        stringResource(if (shown.exporting) EXPORTING else IMPORTING),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val total = shown.total
                    if (total != null && total > 0) {
                        LinearProgressIndicator(progress = {
                            shown.done.toFloat() / total
                        }, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.feature_messages_backup_count, shown.done, total),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    ParloButton(
                        text = stringResource(R.string.feature_messages_cancel),
                        onClick = onCancel,
                        style = ButtonStyle.Text,
                    )
                }

                is BackupProgress.Done -> {
                    val result = shown.result
                    val count = result.sms + result.mms
                    Text(
                        if (shown.exporting) {
                            pluralStringResource(R.plurals.feature_messages_backup_exported, count, count)
                        } else {
                            pluralStringResource(R.plurals.feature_messages_backup_imported, count, count)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val notes = listOfNotNull(
                        result.skipped.takeIf { it > 0 && !shown.exporting }?.let {
                            pluralStringResource(R.plurals.feature_messages_backup_skipped, it, it)
                        },
                        result.failed.takeIf {
                            it > 0
                        }?.let { pluralStringResource(R.plurals.feature_messages_backup_failed, it, it) },
                    )
                    if (notes.isNotEmpty()) {
                        Text(
                            notes.joinToString(" "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ParloButton(
                        text = stringResource(R.string.feature_messages_done),
                        onClick = onDismiss,
                        style = ButtonStyle.Tonal,
                    )
                }

                is BackupProgress.Failed -> {
                    Text(
                        stringResource(shown.reason.message()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    ParloButton(
                        text = stringResource(R.string.feature_messages_done),
                        onClick = onDismiss,
                        style = ButtonStyle.Tonal,
                    )
                }
            }
        }
    }
}

private val EXPORTING = R.string.feature_messages_backup_exporting
private val IMPORTING = R.string.feature_messages_backup_importing
