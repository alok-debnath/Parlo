@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.alokdebnath.parlo.feature.contacts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.BottomActionBar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CheckRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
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
    // "Ask every time": the picker opens once the editor has loaded, a single time per editor.
    var askedForAccount by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.askForAccount) {
        if (state.askForAccount && !askedForAccount) {
            askedForAccount = true
            showAccounts = true
        }
    }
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

    // With the keyboard up the bar rides on it, so the form ends above the bar: a focused field
    // then scrolls into view clear of it, not under it.
    val barRoom by animateDpAsState(
        if (WindowInsets.isImeVisible) KEYBOARD_BAR_ROOM else 0.dp,
        ParloMotion.gentle(),
        label = "bar room",
    )
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().padding(bottom = barRoom.coerceAtLeast(0.dp))) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (state.isNew) {
                            stringResource(R.string.feature_contacts_new_contact)
                        } else {
                            stringResource(R.string.feature_contacts_edit_contact)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            AnimatedContent(
                targetState = state.loading,
                modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "edit loading",
            ) { loading ->
                if (loading) {
                    LazyColumn(Modifier.fillMaxSize(), userScrollEnabled = false) { skeletonCard("edit", rows = 4) }
                    return@AnimatedContent
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .fadeBottomEdge()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ParloSpacing.cardMargin)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
                                .pressable(onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                                }, pressedScale = PressScale.Button),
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
                                    ParloIcons.Camera,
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
                    Reveal(state.isNew && !draft.isProfile && state.accounts.size > 1) {
                        EditorCard {
                            ParloRow(
                                title = stringResource(R.string.feature_contacts_saved_in),
                                value = draft.account?.label ?: stringResource(R.string.feature_contacts_device),
                                onClick = { showAccounts = true },
                            )
                        }
                    }

                    SectionHeader(stringResource(R.string.feature_contacts_name))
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
                            if (moreFields) {
                                R.string.feature_contacts_fewer_fields
                            } else {
                                R.string.feature_contacts_more_fields
                            },
                        ),
                        style = ButtonStyle.Text,
                        icon = if (moreFields) ParloIcons.CaretUp else ParloIcons.CaretDown,
                        onClick = { moreFields = !moreFields },
                    )
                    AnimatedVisibility(
                        visible = moreFields,
                        enter = expandVertically(ParloMotion.standard()) +
                            fadeIn(ParloMotion.standard()),
                        exit = shrinkVertically(ParloMotion.standard()) +
                            fadeOut(ParloMotion.standard()),
                    ) { MoreFields(state, viewModel) }
                    // Room to scroll clear of the bottom bar.
                    Spacer(Modifier.height(112.dp))
                }
            }
        }
        BottomActionBar(
            visible = !state.loading,
            aboveKeyboard = true,
            actions = listOf(
                BottomAction(
                    ParloIcons.X,
                    stringResource(R.string.feature_contacts_cancel),
                    { if (state.changed) confirmDiscard = true else navigator.back() },
                    enabled = !state.saving,
                ),
                BottomAction(
                    ParloIcons.Check,
                    stringResource(
                        if (state.saving) R.string.feature_contacts_saving else R.string.feature_contacts_save,
                    ),
                    {
                        scope.launch {
                            val id = viewModel.save()
                            if (id != null) {
                                onSaved(id)
                            } else {
                                messenger.show(failedText)
                            }
                        }
                    },
                    enabled = !draft.isEmpty && !state.saving,
                ),
            ),
        )
    }

    if (showAccounts) {
        AccountPickerSheet(state.accounts, onPick = {
            showAccounts = false
            viewModel.setAccount(it)
        }, onDismiss = { showAccounts = false })
    }
    ParloDialog(
        visible = confirmDiscard,
        onDismiss = { confirmDiscard = false },
        confirmLabel = stringResource(R.string.feature_contacts_discard),
        onConfirm = navigator::back,
        dismissLabel = stringResource(R.string.feature_contacts_keep_editing),
        title = stringResource(R.string.feature_contacts_discard_title),
        destructive = true,
    )
}

@Composable
private fun NameFields(
    name: StructuredName,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (StructuredName) -> Unit,
) {
    EditorCard {
        Reveal(expanded) {
            Column {
                Field(name.prefix, R.string.feature_contacts_name_prefix) { onChange(name.copy(prefix = it)) }
                FieldDivider()
            }
        }
        Field(name.given, R.string.feature_contacts_name_first) { onChange(name.copy(given = it)) }
        Reveal(expanded) {
            Column {
                FieldDivider()
                Field(name.middle, R.string.feature_contacts_name_middle) { onChange(name.copy(middle = it)) }
            }
        }
        FieldDivider()
        Field(name.family, R.string.feature_contacts_name_last) { onChange(name.copy(family = it)) }
        Reveal(expanded) {
            Column {
                FieldDivider()
                Field(name.suffix, R.string.feature_contacts_name_suffix) { onChange(name.copy(suffix = it)) }
                // How the name is said gets its own small heading, apart from the name itself.
                Text(
                    stringResource(R.string.feature_contacts_phonetic_name),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = FIELD_INSET, top = 18.dp, bottom = 2.dp),
                )
                Field(name.phoneticGiven, R.string.feature_contacts_name_phonetic_first) {
                    onChange(name.copy(phoneticGiven = it))
                }
                FieldDivider()
                Field(name.phoneticFamily, R.string.feature_contacts_name_phonetic_last) {
                    onChange(name.copy(phoneticFamily = it))
                }
            }
        }
        FieldDivider()
        MoreNameFieldsRow(expanded, onToggle)
    }
}

/** The card's last row: shows or hides the rarer name fields, its arrow turning as it does. */
@Composable
private fun MoreNameFieldsRow(expanded: Boolean, onToggle: () -> Unit) {
    val expandedState = stringResource(R.string.feature_contacts_expanded)
    val collapsedState = stringResource(R.string.feature_contacts_collapsed)
    val turn by animateFloatAsState(
        if (expanded) 180f else 0f,
        ParloMotion.standard(),
        label = "name fields arrow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pressable(onClick = onToggle, highlight = true, pressedScale = 1f)
            .semantics(mergeDescendants = true) {
                stateDescription = if (expanded) expandedState else collapsedState
            }
            .padding(horizontal = FIELD_INSET),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = { fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard())) },
            modifier = Modifier.weight(1f),
            label = "name fields label",
        ) { open ->
            Text(
                stringResource(
                    if (open) {
                        R.string.feature_contacts_fewer_name_fields
                    } else {
                        R.string.feature_contacts_more_name_fields
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Icon(
            ParloIcons.CaretDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn },
        )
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
    ) { content() }
}

@Composable
private fun MoreFields(state: ContactEditUiState, viewModel: ContactEditViewModel) {
    val draft = state.draft
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorCard {
            Field(draft.nickname, R.string.feature_contacts_nickname) { value ->
                viewModel.update { it.copy(nickname = value) }
            }
        }
        SectionHeader(stringResource(R.string.feature_contacts_organization))
        EditorCard {
            Field(draft.organization.company, R.string.feature_contacts_company) { value ->
                viewModel.update { it.copy(organization = it.organization.copy(company = value)) }
            }
            FieldDivider()
            Field(draft.organization.title, R.string.feature_contacts_job_title) { value ->
                viewModel.update { it.copy(organization = it.organization.copy(title = value)) }
            }
            FieldDivider()
            Field(draft.organization.department, R.string.feature_contacts_department) { value ->
                viewModel.update { it.copy(organization = it.organization.copy(department = value)) }
            }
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
        EditorCard {
            ParloTextField(
                value = draft.note,
                onValueChange = { value -> viewModel.update { it.copy(note = value) } },
                hint = stringResource(R.string.feature_contacts_note),
                clearDescription = stringResource(R.string.feature_contacts_clear),
                singleLine = false,
                minLines = 3,
                container = Color.Transparent,
            )
        }
        Reveal(state.groups.isNotEmpty() && !draft.isProfile) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(stringResource(R.string.feature_contacts_groups))
                EditorCard {
                    state.groups.forEachIndexed { index, group ->
                        val member = group.id in draft.groupIds
                        CheckRow(
                            title = group.title,
                            checked = member,
                            onCheckedChange = { on ->
                                viewModel.update {
                                    it.copy(groupIds = if (on) it.groupIds + group.id else it.groupIds - group.id)
                                }
                            },
                        )
                        if (index < state.groups.size - 1) RowDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, label: Int, onChange: (String) -> Unit) {
    ParloTextField(
        value = value,
        onValueChange = onChange,
        hint = stringResource(label),
        clearDescription = stringResource(R.string.feature_contacts_clear),
        // A plain row in its card; the card and the lines between rows do the grouping.
        container = Color.Transparent,
    )
}

/**
 * The scrolling form fades out over its last few dp instead of ending in a hard line above the
 * bottom bar, matching the bar's own fade.
 */
private fun Modifier.fadeBottomEdge(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = FORM_FADE.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black,
                1f to Color.Transparent,
                startY = size.height - fade,
                endY = size.height,
            ),
            topLeft = Offset(0f, size.height - fade),
            size = Size(size.width, fade),
            blendMode = BlendMode.DstIn,
        )
    }

private val FORM_FADE = 28.dp

/** Room the bottom bar takes above the keyboard. */
private val KEYBOARD_BAR_ROOM = 88.dp
