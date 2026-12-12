package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallStyle
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle
import kotlinx.coroutines.launch

@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    navigator: SettingsNavigator,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    when (page) {
        SettingsPage.BlockNumbers -> BlockNumbersPage(navigator, viewModel)
        SettingsPage.CallDisplay -> CallDisplayPage(navigator, viewModel)
        SettingsPage.CallAlerts -> CallAlertsPage(navigator, viewModel)
        SettingsPage.Answering -> AnsweringPage(navigator, viewModel)
        SettingsPage.QuickDecline -> QuickDeclinePage(navigator, viewModel)
        SettingsPage.Contacts -> ContactSettingsPage(navigator, viewModel)
        SettingsPage.Appearance -> AppearancePage(navigator, viewModel)
        SettingsPage.Backup -> BackupPage(navigator, viewModel)
        SettingsPage.About -> AboutPage(navigator)
    }
}

@Composable
internal fun Page(
    title: Int,
    navigator: SettingsNavigator,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    LargeHeaderList(title = stringResource(title), navigationIcon = { BackButton(navigator::back) }) {
        content()
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun BlockNumbersPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val messenger = rememberMessenger()
    val number = rememberTextFieldState()
    val unblockedText = stringResource(R.string.feature_settings_unblocked)
    val undo = stringResource(R.string.feature_settings_undo)
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                val count = viewModel.importBlocked(it)
                val text = resources.getQuantityString(R.plurals.feature_settings_blocked_imported, count, count)
                messenger.show(text)
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let { scope.launch { viewModel.exportBlocked(it) } }
    }

    Page(R.string.feature_settings_block_numbers, navigator) {
        if (!state.isDefaultDialer) {
            item(key = "needs-default") {
                Text(
                    stringResource(R.string.feature_settings_block_needs_default),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
                )
            }
        }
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
        item(key = "add") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                    onKeyboardAction = { add() },
                )
                ParloIconButton(
                    icon = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.feature_settings_block_add),
                    onClick = ::add,
                    enabled = canAdd,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        animatedCard(
            "blocked",
            header = resources.getString(R.string.feature_settings_blocked_list),
            rows = state.blocked.ifEmpty { null }?.map { blocked ->
                CardRow(blocked.id) {
                    ParloRow(
                        title = blocked.number,
                        trailing = {
                            ParloIconButton(
                                icon = Icons.Filled.RemoveCircleOutline,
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
                CardRow("none") { ParloRow(title = stringResource(R.string.feature_settings_no_blocked)) },
            ),
        )
        item(key = "io") {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                ParloButton(
                    text = stringResource(R.string.feature_settings_block_import),
                    onClick = { importer.launch(arrayOf("text/plain")) },
                    style = ButtonStyle.Text,
                )
                ParloButton(
                    text = stringResource(R.string.feature_settings_block_export),
                    onClick = { exporter.launch("blocked-numbers.txt") },
                    style = ButtonStyle.Text,
                    enabled = state.blocked.isNotEmpty(),
                )
            }
        }
    }
}

/** One row of an [animatedCard]; [key] must stay the same for the same thing as the list changes. */
private class CardRow(val key: Any, val content: @Composable () -> Unit)

/**
 * A card group for rows that come and go. Unlike `cardGroup` its rows are keyed by identity, so
 * a removed row animates away and the corners of its neighbours morph.
 */
private fun LazyListScope.animatedCard(key: String, header: String? = null, rows: List<CardRow>) {
    if (rows.isEmpty()) return
    if (header != null) stickySection(key = "$key-header") { header }
    rows.forEachIndexed { index, row ->
        val first = index == 0
        val last = index == rows.lastIndex
        item(key = row.key, contentType = if (last) CARD_END else null) {
            Column(Modifier.animateItem().groupedItem(roundTop = first, roundBottom = last)) {
                row.content()
                AnimatedVisibility(
                    visible = !last,
                    enter = fadeIn(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()),
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = ParloSpacing.rowInset),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
    item(key = "$key-gap") { Spacer(Modifier.height(16.dp).animateItem()) }
}

@Composable
private fun CallDisplayPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Page(R.string.feature_settings_call_display, navigator) {
        item(key = "display") {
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
        item(key = "display-gap") { Spacer(Modifier.height(16.dp)) }
        item(key = "style") {
            IllustratedChoice(
                options = CallStyle.entries,
                selected = state.call.callStyle,
                onSelect = { style -> viewModel.updateCall { it.copy(callStyle = style) } },
                label = { style -> stringResource(style.label()) },
                description = stringResource(R.string.feature_settings_style_title),
            ) { style -> CallStylePreview(style) }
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
}

@Composable
private fun CallAlertsPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Page(R.string.feature_settings_call_alerts, navigator) {
        cardGroup(
            "ringtone",
            rows = listOf {
                Link(R.string.feature_settings_ringtone, R.string.feature_settings_ringtone_summary) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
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
private fun AnsweringPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_answering, navigator) {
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
                    SwitchRow(
                        stringResource(R.string.feature_settings_auto_answer),
                        state.call.autoAnswerOnHeadset,
                        { on -> viewModel.updateCall { it.copy(autoAnswerOnHeadset = on) } },
                        subtitle = stringResource(R.string.feature_settings_auto_answer_summary),
                    )
                },
                {
                    val seconds = state.call.autoAnswerDelaySeconds
                    androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(pluralStringResource(R.plurals.feature_settings_auto_answer_delay, seconds, seconds))
                        Slider(
                            value = seconds.toFloat(),
                            onValueChange = { value ->
                                viewModel.updateCall { it.copy(autoAnswerDelaySeconds = value.toInt()) }
                            },
                            valueRange = 2f..10f,
                            steps = 7,
                            enabled = state.call.autoAnswerOnHeadset,
                        )
                    }
                },
                {
                    Link(R.string.feature_settings_side_key_ends, R.string.feature_settings_side_key_summary) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    }
                },
            ),
        )
        cardGroup(
            "other",
            header = resources.getString(R.string.feature_settings_other),
            rows = listOf {
                SwitchRow(
                    stringResource(R.string.feature_settings_proximity),
                    state.call.proximityScreenOff,
                    { on -> viewModel.updateCall { it.copy(proximityScreenOff = on) } },
                    subtitle = stringResource(R.string.feature_settings_proximity_summary),
                )
            },
        )
    }
}

@Composable
private fun QuickDeclinePage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val messenger = rememberMessenger()
    val deletedText = stringResource(R.string.feature_settings_message_deleted)
    val undo = stringResource(R.string.feature_settings_undo)
    val messages = state.call.quickDeclineMessages
    // Identical messages get distinct keys, so each row keeps its identity as others come and go.
    val seen = mutableMapOf<String, Int>()
    val keyed = messages.mapIndexed { index, message ->
        val n = seen.merge(message, 1, Int::plus)
        Triple(index, message, "$message#$n")
    }
    Page(R.string.feature_settings_quick_decline, navigator) {
        animatedCard(
            "messages",
            rows = keyed.map { (index, message, key) ->
                CardRow(key) {
                    ParloRow(
                        title = message,
                        onClick = { editing = index },
                        trailing = {
                            ParloIconButton(
                                icon = Icons.Filled.RemoveCircleOutline,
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
        item(key = "add") {
            ParloButton(
                text = stringResource(R.string.feature_settings_add_message),
                onClick = { editing = messages.size },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = ButtonStyle.Text,
                icon = Icons.Filled.Add,
            )
        }
    }
    editing?.let { index ->
        val text = rememberTextFieldState(messages.getOrNull(index).orEmpty())
        val save = {
            val trimmed = text.text.toString().trim()
            if (trimmed.isNotEmpty()) {
                viewModel.updateCall { settings ->
                    val list = settings.quickDeclineMessages.toMutableList()
                    if (index < list.size) list[index] = trimmed else list += trimmed
                    settings.copy(quickDeclineMessages = list)
                }
                editing = null
            }
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            text = {
                ParloTextField(
                    state = text,
                    hint = stringResource(R.string.feature_settings_message_hint),
                    clearDescription = stringResource(R.string.feature_settings_clear),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { save() },
                )
            },
            confirmButton = {
                ParloButton(
                    text = stringResource(R.string.feature_settings_save),
                    onClick = save,
                    style = ButtonStyle.Text,
                    enabled = text.text.isNotBlank(),
                )
            },
            dismissButton = {
                ParloButton(
                    text = stringResource(R.string.feature_settings_cancel),
                    onClick = { editing = null },
                    style = ButtonStyle.Text,
                )
            },
        )
    }
}

@Composable
private fun ContactSettingsPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_contacts, navigator) {
        if (state.sources.size > 1) {
            cardGroup(
                "sources",
                header = resources.getString(R.string.feature_settings_contacts_to_display),
                rows = state.sources.map { source ->
                    {
                        val key = source.account.key
                        SwitchRow(
                            title = if (source.account.isDevice) {
                                stringResource(R.string.feature_settings_storage_phone)
                            } else {
                                source.account.label
                            },
                            subtitle = pluralStringResource(
                                R.plurals.feature_settings_contact_count,
                                source.contactCount,
                                source.contactCount,
                            ),
                            checked = key !in state.contacts.hiddenAccounts,
                            onCheckedChange = { show ->
                                viewModel.updateContacts {
                                    it.copy(
                                        hiddenAccounts = if (show) {
                                            it.hiddenAccounts - key
                                        } else {
                                            it.hiddenAccounts +
                                                key
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
        cardGroup(
            "sort",
            header = resources.getString(R.string.feature_settings_sort_by),
            rows = listOf(false, true).map { byFamily ->
                {
                    RadioRow(
                        title = stringResource(
                            pick(byFamily, R.string.feature_settings_last_name, R.string.feature_settings_first_name),
                        ),
                        selected = state.contacts.sortByFamilyName == byFamily,
                        onSelect = { viewModel.updateContacts { it.copy(sortByFamilyName = byFamily) } },
                    )
                }
            },
        )
        cardGroup(
            "format",
            header = resources.getString(R.string.feature_settings_name_format),
            rows = listOf(false, true).map { familyFirst ->
                {
                    RadioRow(
                        title = stringResource(
                            pick(
                                familyFirst,
                                R.string.feature_settings_last_name_first,
                                R.string.feature_settings_first_name_first,
                            ),
                        ),
                        selected = state.contacts.familyNameFirst == familyFirst,
                        onSelect = { viewModel.updateContacts { it.copy(familyNameFirst = familyFirst) } },
                    )
                }
            },
        )
        cardGroup(
            "storage",
            header = resources.getString(R.string.feature_settings_default_storage),
            rows = listOf<@Composable () -> Unit>({
                RadioRow(
                    title = stringResource(R.string.feature_settings_storage_ask),
                    selected = state.contacts.defaultAccount == null,
                    onSelect = { viewModel.updateContacts { it.copy(defaultAccount = null) } },
                )
            }) + state.accounts.map { account ->
                {
                    RadioRow(
                        title = if (account.isDevice) {
                            stringResource(
                                R.string.feature_settings_storage_phone,
                            )
                        } else {
                            account.label
                        },
                        subtitle = account.type,
                        selected = state.contacts.defaultAccount == account,
                        onSelect = { viewModel.updateContacts { it.copy(defaultAccount = account) } },
                    )
                }
            },
        )
    }
}

@Composable
private fun AppearancePage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_appearance, navigator) {
        cardGroup(
            "theme",
            header = resources.getString(R.string.feature_settings_theme),
            rows = ThemeStyle.entries.map { style ->
                {
                    RadioRow(
                        title = stringResource(
                            pick(
                                style == ThemeStyle.Classic,
                                R.string.feature_settings_theme_classic,
                                R.string.feature_settings_theme_adaptive,
                            ),
                        ),
                        subtitle = stringResource(
                            pick(
                                style == ThemeStyle.Classic,
                                R.string.feature_settings_theme_classic_summary,
                                R.string.feature_settings_theme_adaptive_summary,
                            ),
                        ),
                        selected = state.appearance.themeStyle == style,
                        onSelect = { viewModel.updateAppearance { it.copy(themeStyle = style) } },
                    )
                }
            },
        )
        cardGroup(
            "dark",
            header = resources.getString(R.string.feature_settings_dark_mode),
            rows = DarkMode.entries.map { mode ->
                {
                    RadioRow(
                        title = stringResource(
                            when (mode) {
                                DarkMode.System -> R.string.feature_settings_dark_system
                                DarkMode.Light -> R.string.feature_settings_dark_light
                                DarkMode.Dark -> R.string.feature_settings_dark_dark
                            },
                        ),
                        selected = state.appearance.darkMode == mode,
                        onSelect = { viewModel.updateAppearance { it.copy(darkMode = mode) } },
                    )
                }
            },
        )
    }
}

@Composable
private fun BackupPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val messenger = rememberMessenger()
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.feature_settings_backup_done)
    val restored = stringResource(R.string.feature_settings_restore_done)
    val failed = stringResource(R.string.feature_settings_restore_failed)
    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let {
                scope.launch {
                    viewModel.backup(it)
                    messenger.show(saved)
                }
            }
        }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                val message = if (viewModel.restore(it)) restored else failed
                messenger.show(message)
            }
        }
    }
    Page(R.string.feature_settings_backup, navigator) {
        cardGroup(
            "backup",
            rows = listOf(
                { Link(R.string.feature_settings_backup_export) { exporter.launch("parlo-settings.json") } },
                {
                    Link(R.string.feature_settings_backup_import) {
                        importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                },
            ),
        )
    }
}

@Composable
private fun AboutPage(navigator: SettingsNavigator) {
    val context = LocalContext.current
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()
    Page(R.string.feature_settings_about, navigator) {
        cardGroup(
            "about",
            rows = listOf(
                { ParloRow(title = stringResource(R.string.feature_settings_version), subtitle = version) },
                { Link(R.string.feature_settings_licence, R.string.feature_settings_licence_summary) {} },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_settings_source),
                        subtitle = SOURCE_URL,
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri())) }
                        },
                    )
                },
                { Link(R.string.feature_settings_notices, R.string.feature_settings_notices_summary) {} },
            ),
        )
    }
}

internal fun pick(condition: Boolean, whenTrue: Int, whenFalse: Int) = if (condition) whenTrue else whenFalse

private const val SOURCE_URL = "https://github.com/alok-debnath/Parlo"
