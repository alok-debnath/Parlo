package io.github.alokdebnath.parlo.feature.contacts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.model.StructuredName
import kotlinx.coroutines.launch

/** One UI's contact editor: photo, storage, name, phones and emails up front; the rest behind "More fields". */
@Composable
fun ContactEditScreen(
    key: ContactEditKey,
    navigator: ContactsNavigator,
    onSaved: (Long) -> Unit,
    viewModel: ContactEditViewModel =
        hiltViewModel<ContactEditViewModel, ContactEditViewModel.Factory>(key = key.toString()) {
            it.create(key)
        },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var moreFields by rememberSaveable { mutableStateOf(false) }
    var fullName by rememberSaveable { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::setPhoto)
    }
    val messenger = rememberMessenger()
    val failedText = stringResource(R.string.feature_contacts_save_failed)
    val draft = state.draft

    BackHandler(enabled = state.changed) { confirmDiscard = true }

    Column(Modifier.fillMaxSize().imePadding()) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_cancel),
                    style = ButtonStyle.Text,
                    onClick = { if (state.changed) confirmDiscard = true else navigator.back() },
                )
                Text(
                    if (state.isNew) {
                        stringResource(R.string.feature_contacts_new_contact)
                    } else {
                        stringResource(R.string.feature_contacts_edit_contact)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                ParloButton(
                    text = stringResource(R.string.feature_contacts_save),
                    style = ButtonStyle.Text,
                    enabled = !state.saving && !draft.isEmpty,
                    onClick = {
                        scope.launch {
                            val id = viewModel.save()
                            if (id != null) {
                                onSaved(id)
                            } else {
                                messenger.show(failedText)
                            }
                        }
                    },
                )
            }
        }
        if (state.loading) return@Column

        Column(
            Modifier.fillMaxWidth().verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .pressable(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        }, pressedScale = 0.94f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.photoPreview != null) {
                        AsyncImage(
                            model = state.photoPreview,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(112.dp),
                        )
                    } else {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = stringResource(R.string.feature_contacts_add_photo),
                        )
                    }
                }
            }
            Reveal(state.photoPreview != null, Modifier.align(Alignment.CenterHorizontally)) {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_remove_photo),
                    style = ButtonStyle.Text,
                    onClick = viewModel::removePhoto,
                )
            }
            if (state.isNew && !draft.isProfile && state.accounts.size > 1) {
                val device = stringResource(R.string.feature_contacts_device)
                AssistChip(
                    onClick = { showAccounts = true },
                    label = {
                        val where = draft.account?.label ?: device
                        Text(stringResource(R.string.feature_contacts_saved_in) + ": " + where)
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            SectionHeader(stringResource(R.string.feature_contacts_name), Modifier.padding(start = 0.dp))
            NameFields(draft.name, fullName, onToggle = { fullName = !fullName }) { name ->
                viewModel.update { it.copy(name = name) }
            }

            SectionHeader(stringResource(R.string.feature_contacts_phone_numbers))
            LabeledFieldList(
                kind = FieldKind.Phone,
                values = draft.phones,
                onChange = { list -> viewModel.update { it.copy(phones = list) } },
                placeholder = stringResource(R.string.feature_contacts_phone_numbers),
                addLabel = stringResource(R.string.feature_contacts_add_phone),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            SectionHeader(stringResource(R.string.feature_contacts_emails))
            LabeledFieldList(
                kind = FieldKind.Email,
                values = draft.emails,
                onChange = { list -> viewModel.update { it.copy(emails = list) } },
                placeholder = stringResource(R.string.feature_contacts_emails),
                addLabel = stringResource(R.string.feature_contacts_add_email),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
            )

            ParloButton(
                text = stringResource(
                    if (moreFields) R.string.feature_contacts_fewer_fields else R.string.feature_contacts_more_fields,
                ),
                style = ButtonStyle.Text,
                icon = if (moreFields) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                onClick = { moreFields = !moreFields },
            )
            AnimatedVisibility(
                visible = moreFields,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
            ) { MoreFields(state, viewModel) }
            Spacer(Modifier.height(48.dp))
        }
    }

    if (showAccounts) {
        AccountPickerSheet(state.accounts, onPick = {
            showAccounts = false
            viewModel.setAccount(it)
        }, onDismiss = { showAccounts = false })
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.feature_contacts_discard_title)) },
            confirmButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_discard),
                    style = ButtonStyle.Text,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        confirmDiscard = false
                        navigator.back()
                    },
                )
            },
            dismissButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_keep_editing),
                    style = ButtonStyle.Text,
                    onClick = { confirmDiscard = false },
                )
            },
        )
    }
}

@Composable
private fun NameFields(
    name: StructuredName,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (StructuredName) -> Unit,
) {
    Column {
        Reveal(expanded) {
            Field(name.prefix, R.string.feature_contacts_name_prefix) { onChange(name.copy(prefix = it)) }
        }
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Field(name.given, R.string.feature_contacts_name_first) { onChange(name.copy(given = it)) }
            }
            ParloIconButton(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                stringResource(R.string.feature_contacts_more_fields),
                onClick = onToggle,
            )
        }
        Reveal(expanded) {
            Field(name.middle, R.string.feature_contacts_name_middle) { onChange(name.copy(middle = it)) }
        }
        Field(name.family, R.string.feature_contacts_name_last) { onChange(name.copy(family = it)) }
        Reveal(expanded) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(name.suffix, R.string.feature_contacts_name_suffix) { onChange(name.copy(suffix = it)) }
                Field(name.phoneticGiven, R.string.feature_contacts_name_phonetic_first) {
                    onChange(name.copy(phoneticGiven = it))
                }
                Field(name.phoneticFamily, R.string.feature_contacts_name_phonetic_last) {
                    onChange(name.copy(phoneticFamily = it))
                }
            }
        }
    }
}

/** Fields that open and close with an expand and fade instead of popping in. */
@Composable
private fun Reveal(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Box(Modifier.padding(bottom = 8.dp)) { content() }
    }
}

@Composable
private fun MoreFields(state: ContactEditUiState, viewModel: ContactEditViewModel) {
    val draft = state.draft
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(draft.nickname, R.string.feature_contacts_nickname) { value ->
            viewModel.update { it.copy(nickname = value) }
        }
        SectionHeader(stringResource(R.string.feature_contacts_organization))
        Field(draft.organization.company, R.string.feature_contacts_company) { value ->
            viewModel.update { it.copy(organization = it.organization.copy(company = value)) }
        }
        Field(draft.organization.title, R.string.feature_contacts_job_title) { value ->
            viewModel.update { it.copy(organization = it.organization.copy(title = value)) }
        }
        Field(draft.organization.department, R.string.feature_contacts_department) { value ->
            viewModel.update { it.copy(organization = it.organization.copy(department = value)) }
        }
        SectionHeader(stringResource(R.string.feature_contacts_addresses))
        LabeledFieldList(
            kind = FieldKind.Address,
            values = draft.addresses,
            onChange = { list -> viewModel.update { it.copy(addresses = list) } },
            placeholder = stringResource(R.string.feature_contacts_addresses),
            addLabel = stringResource(R.string.feature_contacts_add_address),
            singleLine = false,
        )
        SectionHeader(stringResource(R.string.feature_contacts_events))
        LabeledFieldList(
            kind = FieldKind.Event,
            values = draft.events,
            onChange = { list -> viewModel.update { it.copy(events = list) } },
            placeholder = stringResource(R.string.feature_contacts_event_date_hint),
            addLabel = stringResource(R.string.feature_contacts_add_event),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        SectionHeader(stringResource(R.string.feature_contacts_websites))
        StringFieldList(
            values = draft.websites,
            onChange = { list -> viewModel.update { it.copy(websites = list) } },
            placeholder = stringResource(R.string.feature_contacts_website),
            addLabel = stringResource(R.string.feature_contacts_add_website),
        )
        SectionHeader(stringResource(R.string.feature_contacts_relations))
        LabeledFieldList(
            kind = FieldKind.Relation,
            values = draft.relations,
            onChange = { list -> viewModel.update { it.copy(relations = list) } },
            placeholder = stringResource(R.string.feature_contacts_name),
            addLabel = stringResource(R.string.feature_contacts_add_relation),
        )
        SectionHeader(stringResource(R.string.feature_contacts_notes))
        OutlinedTextField(
            value = draft.note,
            onValueChange = { value -> viewModel.update { it.copy(note = value) } },
            placeholder = { Text(stringResource(R.string.feature_contacts_note)) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        if (state.groups.isNotEmpty() && !draft.isProfile) {
            SectionHeader(stringResource(R.string.feature_contacts_groups))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.groups.forEach { group ->
                    val member = group.id in draft.groupIds
                    FilterChip(
                        selected = member,
                        onClick = {
                            viewModel.update {
                                it.copy(groupIds = if (member) it.groupIds - group.id else it.groupIds + group.id)
                            }
                        },
                        label = { Text(group.title) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}
