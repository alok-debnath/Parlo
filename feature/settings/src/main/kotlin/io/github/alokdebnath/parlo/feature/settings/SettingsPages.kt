package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SliderRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallStyle
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        SettingsPage.Licence -> LegalTextPage(R.string.feature_settings_licence, "legal/LICENSE", navigator)
        SettingsPage.Notices -> LegalTextPage(R.string.feature_settings_notices, "legal/NOTICE.md", navigator)
    }
}

@Composable
internal fun Page(
    title: Int,
    navigator: SettingsNavigator,
    loaded: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    LargeHeaderList(title = stringResource(title), navigationIcon = { BackButton(navigator::back) }) {
        // Placeholders until the saved settings are read, so switches never flip from defaults.
        if (loaded) content() else skeletonCard("loading", rows = 3)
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

    Page(R.string.feature_settings_block_numbers, navigator, loaded = state.loaded) {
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
                        icon = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.feature_settings_block_add),
                        onClick = ::add,
                        enabled = canAdd,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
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
        cardGroup(
            "io",
            rows = listOf(
                { Link(R.string.feature_settings_block_import) { importer.launch(arrayOf("text/plain")) } },
                {
                    val canExport = state.blocked.isNotEmpty()
                    ParloRow(
                        title = stringResource(R.string.feature_settings_block_export),
                        subtitle = if (canExport) {
                            null
                        } else {
                            stringResource(
                                R.string.feature_settings_block_export_empty,
                            )
                        },
                        modifier = Modifier.dimmed(!canExport),
                        onClick = if (canExport) ({ exporter.launch("blocked-numbers.txt") }) else null,
                    )
                },
            ),
        )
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
    Page(R.string.feature_settings_call_display, navigator, loaded = state.loaded) {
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
private fun AnsweringPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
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
    val keyed = remember(messages) {
        val seen = mutableMapOf<String, Int>()
        messages.mapIndexed { index, message ->
            val n = seen.merge(message, 1, Int::plus)
            Triple(index, message, "$message#$n")
        }
    }
    Page(R.string.feature_settings_quick_decline, navigator, loaded = state.loaded) {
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
        item(key = "add") {
            ParloButton(
                text = stringResource(R.string.feature_settings_add_message),
                onClick = { editing = messages.size },
                // The button's own 22dp padding is counted, so its icon starts where the card text does.
                modifier = Modifier.animateItem().padding(
                    start = ParloSpacing.textStart - 22.dp,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
                style = ButtonStyle.Text,
                icon = Icons.Filled.Add,
            )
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
        dismissLabel = stringResource(R.string.feature_settings_cancel),
    ) {
        ParloTextField(
            state = text,
            hint = stringResource(R.string.feature_settings_message_hint),
            clearDescription = stringResource(R.string.feature_settings_clear),
            modifier = Modifier.padding(horizontal = 24.dp),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
        )
    }
}

@Composable
private fun ContactSettingsPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_contacts, navigator, loaded = state.loaded) {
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
    val resources = LocalResources.current
    Page(R.string.feature_settings_appearance, navigator, loaded = state.loaded) {
        item(key = "theme") {
            IllustratedChoice(
                options = ThemeStyle.entries,
                selected = state.appearance.themeStyle,
                onSelect = { style -> viewModel.updateAppearance { it.copy(themeStyle = style) } },
                label = { style -> stringResource(style.label()) },
                description = resources.getString(R.string.feature_settings_theme),
                modifier = Modifier.animateItem(),
            ) { style -> ThemeStylePreview(style) }
        }
        item(key = "theme-gap") { Spacer(Modifier.height(16.dp)) }
        item(key = "dark") {
            IllustratedChoice(
                options = DarkMode.entries,
                selected = state.appearance.darkMode,
                onSelect = { mode -> viewModel.updateAppearance { it.copy(darkMode = mode) } },
                label = { mode -> stringResource(mode.label()) },
                description = resources.getString(R.string.feature_settings_dark_mode),
                modifier = Modifier.animateItem(),
            ) { mode -> DarkModePreview(mode) }
        }
    }
}

internal fun ThemeStyle.label() = when (this) {
    ThemeStyle.Classic -> R.string.feature_settings_theme_classic
    ThemeStyle.Adaptive -> R.string.feature_settings_theme_adaptive
}

internal fun DarkMode.label() = when (this) {
    DarkMode.System -> R.string.feature_settings_dark_system
    DarkMode.Light -> R.string.feature_settings_dark_light
    DarkMode.Dark -> R.string.feature_settings_dark_dark
}

@Composable
private fun BackupPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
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

/** Fades to the disabled look and tells TalkBack the row is disabled. */
@Composable
private fun Modifier.dimmed(disabled: Boolean): Modifier {
    val alpha by animateFloatAsState(if (disabled) DISABLED_ALPHA else 1f, ParloMotion.standard(), label = "dim")
    return graphicsLayer { this.alpha = alpha }.then(if (disabled) Modifier.semantics { disabled() } else Modifier)
}

@Composable
private fun AboutPage(navigator: SettingsNavigator) {
    val context = LocalContext.current
    val open = rememberIntentLauncher()
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Page(R.string.feature_settings_about, navigator) {
        cardGroup(
            "about",
            rows = listOf(
                { ParloRow(title = stringResource(R.string.feature_settings_version), value = version) },
                {
                    Link(R.string.feature_settings_licence, R.string.feature_settings_licence_summary) {
                        navigator.open(SettingsPage.Licence)
                    }
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_settings_source),
                        subtitle = SOURCE_URL,
                        onClick = { open(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri())) },
                    )
                },
                {
                    Link(R.string.feature_settings_notices, R.string.feature_settings_notices_summary) {
                        navigator.open(SettingsPage.Notices)
                    }
                },
            ),
        )
    }
}

private const val DISABLED_ALPHA = 0.5f

internal fun pick(condition: Boolean, whenTrue: Int, whenFalse: Int) = if (condition) whenTrue else whenFalse

private const val SOURCE_URL = "https://github.com/alok-debnath/Parlo"

/**
 * A bundled text file (the licence, the notices), read off the main thread and shown paragraph
 * by paragraph in one card, so even the long licence scrolls smoothly.
 */
@Composable
private fun LegalTextPage(title: Int, asset: String, navigator: SettingsNavigator) {
    val context = LocalContext.current
    val unreadable = stringResource(R.string.feature_settings_legal_unreadable)
    val paragraphs by produceState<List<String>?>(null, asset) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(asset).bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n"))
                    .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() }.trim() }
                    .filter { it.isNotEmpty() }
            }.getOrElse { listOf(unreadable) }
        }
    }
    Page(title, navigator, loaded = paragraphs != null) {
        val shown = paragraphs.orEmpty()
        shown.forEachIndexed { index, text ->
            item(key = "p$index", contentType = if (index == shown.size - 1) CARD_END else "paragraph") {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .animateItem()
                        .groupedItem(roundTop = index == 0, roundBottom = index == shown.size - 1)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
    }
}
