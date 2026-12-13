package io.github.alokdebnath.parlo.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import kotlinx.coroutines.launch

@Composable
internal fun BlockNumbersPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val messenger = rememberMessenger()
    val number = rememberTextFieldState()
    val unblockedText = stringResource(R.string.feature_settings_unblocked)
    val undo = stringResource(R.string.feature_settings_undo)
    val importFailed = stringResource(R.string.feature_settings_block_import_failed)
    val exportDone = stringResource(R.string.feature_settings_block_export_done)
    val exportFailed = stringResource(R.string.feature_settings_block_export_failed)
    val requestRole = rememberRoleRequest(viewModel)
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                val count = viewModel.importBlocked(it)
                val text = if (count == null) {
                    importFailed
                } else {
                    resources.getQuantityString(R.plurals.feature_settings_blocked_imported, count, count)
                }
                messenger.show(text)
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let { scope.launch { messenger.show(if (viewModel.exportBlocked(it)) exportDone else exportFailed) } }
    }

    // Import and export sit at the bottom, within reach of the thumb, as on One UI.
    val importLabel = stringResource(R.string.feature_settings_block_import)
    val exportLabel = stringResource(R.string.feature_settings_block_export)
    val nothingToExport = stringResource(R.string.feature_settings_block_export_empty)
    val actions = listOf(
        BottomAction(ParloIcons.TrayArrowDown, importLabel, onClick = { importer.launch(arrayOf("text/plain")) }),
        BottomAction(
            ParloIcons.TrayArrowUp,
            exportLabel,
            // Always tappable, so an empty list can say why there is nothing to export.
            onClick = {
                if (state.blocked.isEmpty()) messenger.show(nothingToExport) else exporter.launch("blocked-numbers.txt")
            },
        ),
    )
    Page(R.string.feature_settings_block_numbers, navigator, loaded = state.loaded, bottomActions = actions) {
        defaultAppCard(
            held = state.isDefaultDialer,
            subtitle = R.string.feature_settings_block_needs_default,
            onRequest = requestRole,
        )
        cardGroup(
            "rules",
            rows = listOf(
                {
                    SwitchRow(
                        stringResource(R.string.feature_settings_block_unknown),
                        state.call.blockUnknown,
                        { on -> viewModel.updateCall { it.copy(blockUnknown = on) } },
                        subtitle = stringResource(R.string.feature_settings_block_unknown_summary),
                    )
                },
                {
                    SwitchRow(
                        stringResource(R.string.feature_settings_block_hidden),
                        state.call.blockHidden,
                        { on -> viewModel.updateCall { it.copy(blockHidden = on) } },
                        subtitle = stringResource(R.string.feature_settings_block_hidden_summary),
                    )
                },
            ),
        )
        cardGroup(
            "add",
            rows = listOf {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val canAdd = number.text.any(Char::isDigit) && state.isDefaultDialer
                    fun add() {
                        if (canAdd) {
                            viewModel.block(number.text.toString())
                            number.clearText()
                        }
                    }
                    ParloTextField(
                        state = number,
                        hint = stringResource(R.string.feature_settings_block_add_hint),
                        clearDescription = stringResource(R.string.feature_settings_clear),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done,
                        ),
                        onKeyboardAction = { add() },
                    )
                    ParloIconButton(
                        icon = ParloIcons.Plus,
                        contentDescription = stringResource(R.string.feature_settings_block_add),
                        onClick = ::add,
                        enabled = canAdd,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
        // The list is what the page is for, so it appears once the query answers; "none" would be wrong before.
        if (state.blockedKnown) {
            cardGroup(
                "blocked",
                header = resources.getString(R.string.feature_settings_blocked_list),
                keyedRows = state.blocked.ifEmpty { null }?.map { blocked ->
                    blocked.id to {
                        ParloRow(
                            title = blocked.number,
                            trailing = {
                                ParloIconButton(
                                    icon = ParloIcons.MinusCircle,
                                    contentDescription = stringResource(R.string.feature_settings_unblock),
                                    onClick = {
                                        viewModel.unblock(blocked.number)
                                        messenger.show(unblockedText.format(blocked.number), undo) {
                                            viewModel.reblock(blocked.number)
                                        }
                                    },
                                )
                            },
                        )
                    }
                } ?: listOf(
                    "none" to { ParloRow(title = stringResource(R.string.feature_settings_no_blocked)) },
                ),
            )
        }
    }
}
