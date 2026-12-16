package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.BottomActionBar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.CheckRow
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateReason
import java.util.concurrent.TimeUnit

@Composable
fun ContactGroupsScreen(navigator: ContactsNavigator, viewModel: ContactGroupsViewModel = hiltViewModel()) {
    val groups by viewModel.groupList.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_groups),
        navigationIcon = { ParloBackButton(navigator::back) },
        actions = {
            ParloIconButton(
                ParloIcons.Plus,
                stringResource(R.string.feature_contacts_new_group),
                onClick = { creating = true },
            )
        },
    ) {
        val list = groups
        if (list == null) {
            skeletonCard("groups")
            return@LargeHeaderList
        }
        if (list.isEmpty()) {
            item {
                EmptyState(
                    ParloIcons.UsersThree,
                    stringResource(R.string.feature_contacts_no_groups),
                    null,
                    Modifier.animateItem().padding(top = 32.dp),
                )
            }
        }
        list.forEachIndexed { index, group ->
            item(key = group.id, contentType = if (index == list.size - 1) CARD_END else null) {
                Box(Modifier.animateItem().groupedItem(index, list.size)) {
                    ParloRow(
                        title = group.title,
                        subtitle = pluralStringResource(
                            R.plurals.feature_contacts_members,
                            group.memberCount,
                            group.memberCount,
                        ),
                        onClick = { navigator.openGroup(group.id, group.title) },
                        leading = { Icon(ParloIcons.UsersThree, contentDescription = null) },
                    )
                }
            }
        }
    }
    TextPrompt(
        visible = creating,
        title = stringResource(R.string.feature_contacts_new_group),
        initial = "",
        confirm = stringResource(R.string.feature_contacts_create),
        onConfirm = viewModel::create,
        onDismiss = { creating = false },
    )
}

@Composable
fun ContactGroupScreen(
    groupId: Long,
    title: String,
    navigator: ContactsNavigator,
    viewModel: ContactGroupViewModel =
        hiltViewModel<ContactGroupViewModel, ContactGroupViewModel.Factory>(key = "group-$groupId") {
            it.create(groupId)
        },
) {
    val members by viewModel.members.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var shownTitle by rememberSaveable { mutableStateOf(title) }

    Box(Modifier.fillMaxSize()) {
        LargeHeaderList(
            title = shownTitle,
            subtitle = members?.let { pluralStringResource(R.plurals.feature_contacts_members, it.size, it.size) },
            navigationIcon = { ParloBackButton(navigator::back) },
        ) {
            val list = members
            if (list == null) {
                skeletonCard("members")
                return@LargeHeaderList
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        ParloIcons.UsersThree,
                        stringResource(R.string.feature_contacts_no_members),
                        null,
                        Modifier.animateItem().padding(top = 32.dp),
                    )
                }
            }
            list.forEachIndexed { index, contact ->
                item(key = contact.id, contentType = if (index == list.size - 1) CARD_END else null) {
                    Box(Modifier.animateItem().groupedItem(index, list.size)) {
                        ContactRow(contact, contact.name, selecting = false, selected = false, onClick = {
                            navigator.openContact(contact.id)
                        }, onLongClick = {})
                    }
                }
            }
        }

        BottomActionBar(
            visible = true,
            actions = listOf(
                BottomAction(
                    ParloIcons.UserPlus,
                    stringResource(R.string.feature_contacts_add_members),
                    {
                        viewModel.loadEveryone()
                        picking = true
                    },
                    enabled = members != null,
                ),
                BottomAction(
                    ParloIcons.PencilSimple,
                    stringResource(R.string.feature_contacts_rename_group),
                    { renaming = true },
                ),
                BottomAction(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_contacts_delete_group),
                    { confirmDelete = true },
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }
    TextPrompt(
        visible = renaming,
        title = stringResource(R.string.feature_contacts_rename_group),
        initial = shownTitle,
        confirm = stringResource(R.string.feature_contacts_ok),
        onConfirm = {
            shownTitle = it
            viewModel.rename(it)
        },
        onDismiss = { renaming = false },
    )
    ParloDialog(
        visible = confirmDelete,
        onDismiss = { confirmDelete = false },
        confirmLabel = stringResource(R.string.feature_contacts_delete),
        onConfirm = { viewModel.delete(navigator::back) },
        title = stringResource(R.string.feature_contacts_delete_group),
        destructive = true,
    )
    MemberPicker(
        visible = picking,
        everyone = viewModel.everyone.collectAsStateWithLifecycle().value,
        current = members.orEmpty().map { it.id }.toSet(),
        onDismiss = { picking = false },
        onDone = viewModel::setMembers,
    )
}

@Composable
private fun MemberPicker(
    visible: Boolean,
    everyone: List<ContactSummary>?,
    current: Set<Long>,
    onDismiss: () -> Unit,
    onDone: (Set<Long>) -> Unit,
) {
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    // Each opening starts from the current members.
    LaunchedEffect(visible) { if (visible) chosen = current }
    ParloDialog(
        visible = visible,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.feature_contacts_done),
        onConfirm = { onDone(chosen) },
        title = stringResource(R.string.feature_contacts_add_members),
    ) {
        LazyColumn(Modifier.heightIn(max = 420.dp).padding(vertical = 8.dp)) {
            if (everyone == null) {
                skeletonCard("everyone", rows = 3)
            } else {
                items(everyone, key = { it.id }) { contact ->
                    CheckRow(
                        title = contact.name,
                        checked = contact.id in chosen,
                        onCheckedChange = { on -> chosen = if (on) chosen + contact.id else chosen - contact.id },
                        modifier = Modifier.animateItem(),
                        leading = { Avatar(name = contact.name, photoUri = contact.photoUri, size = 40.dp) },
                    )
                }
            }
        }
    }
}

@Composable
fun ContactTrashScreen(navigator: ContactsNavigator, viewModel: ContactTrashViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    // One reading of the clock for the page, not one per recomposition.
    val now = remember { System.currentTimeMillis() }
    var confirmEmpty by rememberSaveable { mutableStateOf(false) }
    var confirmForever by rememberSaveable { mutableStateOf<Long?>(null) }
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_trash),
        subtitle = items?.takeIf { it.isNotEmpty() }?.let {
            pluralStringResource(R.plurals.feature_contacts_count, it.size, it.size)
        },
        navigationIcon = { ParloBackButton(navigator::back) },
        actions = {
            if (!items.isNullOrEmpty()) {
                ParloIconButton(
                    ParloIcons.EmptyTrash,
                    stringResource(R.string.feature_contacts_empty_trash),
                    onClick = { confirmEmpty = true },
                )
            }
        },
    ) {
        val list = items
        if (list == null) {
            skeletonCard("trash")
            return@LargeHeaderList
        }
        if (list.isEmpty()) {
            item {
                EmptyState(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_contacts_trash_empty),
                    stringResource(R.string.feature_contacts_trash_explain),
                    Modifier.animateItem().padding(top = 32.dp),
                )
            }
        }
        if (list.isNotEmpty()) {
            // The rule lives here, not in the header, where a long line would be cut off.
            item(key = "explain") {
                Text(
                    stringResource(R.string.feature_contacts_trash_explain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.animateItem().padding(
                        start = ParloSpacing.textStart,
                        end = ParloSpacing.textStart,
                        top = 4.dp,
                        bottom = 12.dp,
                    ),
                )
            }
        }
        list.forEachIndexed { index, contact ->
            item(key = contact.id, contentType = if (index == list.size - 1) CARD_END else null) {
                val daysLeft = remember(contact.deletedAtMillis) {
                    (30 - TimeUnit.MILLISECONDS.toDays(now - contact.deletedAtMillis)).toInt().coerceAtLeast(0)
                }
                Column(Modifier.animateItem().groupedItem(index, list.size)) {
                    ParloRow(
                        title = contact.name,
                        subtitle = pluralStringResource(R.plurals.feature_contacts_days_left, daysLeft, daysLeft),
                        leading = { Avatar(name = contact.name) },
                        trailing = {
                            ParloButton(
                                text = stringResource(R.string.feature_contacts_restore),
                                style = ButtonStyle.Text,
                                onClick = { viewModel.restore(contact.id) },
                            )
                            ParloIconButton(
                                ParloIcons.Trash,
                                stringResource(R.string.feature_contacts_delete_forever),
                                onClick = { confirmForever = contact.id },
                            )
                        },
                    )
                }
            }
        }
    }
    ParloDialog(
        visible = confirmEmpty,
        onDismiss = { confirmEmpty = false },
        confirmLabel = stringResource(R.string.feature_contacts_empty_trash),
        onConfirm = viewModel::emptyTrash,
        title = stringResource(R.string.feature_contacts_empty_trash_title),
        text = stringResource(R.string.feature_contacts_delete_forever_explain),
        destructive = true,
    )
    val forever = rememberLastNonNull(confirmForever)
    ParloDialog(
        visible = confirmForever != null,
        onDismiss = { confirmForever = null },
        confirmLabel = stringResource(R.string.feature_contacts_delete_forever),
        onConfirm = { forever?.let(viewModel::deleteForever) },
        title = stringResource(R.string.feature_contacts_delete_forever_title),
        text = stringResource(R.string.feature_contacts_delete_forever_explain),
        destructive = true,
    )
}

@Composable
fun ContactDuplicatesScreen(navigator: ContactsNavigator, viewModel: ContactDuplicatesViewModel = hiltViewModel()) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    var confirmMergeAll by rememberSaveable { mutableStateOf(false) }
    val sameName = stringResource(R.string.feature_contacts_same_name)
    val sameNumber = stringResource(R.string.feature_contacts_same_number)
    Box(Modifier.fillMaxSize()) {
        LargeHeaderList(
            title = stringResource(R.string.feature_contacts_duplicates),
            navigationIcon = { ParloBackButton(navigator::back) },
        ) {
            val list = sets
            if (list == null) {
                skeletonCard("duplicates")
                return@LargeHeaderList
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        ParloIcons.ArrowsMerge,
                        stringResource(R.string.feature_contacts_no_duplicates),
                        stringResource(R.string.feature_contacts_no_duplicates_hint),
                        Modifier.animateItem().padding(top = 32.dp),
                    )
                }
            }
            list.forEach { set ->
                // Keyed by the contacts, so merging one set doesn't re-key the sets after it.
                val key = "set-" + set.contacts.joinToString("-") { it.id.toString() }
                val rows = set.contacts.map<_, @Composable () -> Unit> { contact ->
                    {
                        ParloRow(title = contact.name, leading = {
                            Avatar(name = contact.name, photoUri = contact.photoUri)
                        })
                    }
                } + {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                        ParloButton(
                            text = stringResource(R.string.feature_contacts_merge),
                            style = ButtonStyle.Text,
                            onClick = { viewModel.merge(set) },
                        )
                    }
                }
                cardGroup(key, if (set.reason == DuplicateReason.SameName) sameName else sameNumber, rows)
            }
        }
        BottomActionBar(
            visible = !sets.isNullOrEmpty(),
            actions = listOf(
                BottomAction(
                    ParloIcons.ArrowsMerge,
                    stringResource(R.string.feature_contacts_merge_all),
                    { confirmMergeAll = true },
                ),
            ),
        )
    }
    ParloDialog(
        visible = confirmMergeAll,
        onDismiss = { confirmMergeAll = false },
        confirmLabel = stringResource(R.string.feature_contacts_merge_all),
        onConfirm = viewModel::mergeAll,
        title = stringResource(R.string.feature_contacts_merge_all_title),
        text = stringResource(R.string.feature_contacts_merge_all_explain),
    )
}

@Composable
private fun TextPrompt(
    visible: Boolean,
    title: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val field = rememberTextFieldState(initial)
    LaunchedEffect(visible) { if (visible) field.setTextAndPlaceCursorAtEnd(initial) }
    val submit = {
        if (field.text.isNotBlank()) {
            onConfirm(field.text.toString().trim())
            onDismiss()
        }
    }
    ParloDialog(
        visible = visible,
        onDismiss = onDismiss,
        confirmLabel = confirm,
        onConfirm = { onConfirm(field.text.toString().trim()) },
        confirmEnabled = field.text.isNotBlank(),
        title = title,
    ) {
        ParloTextField(
            state = field,
            hint = stringResource(R.string.feature_contacts_group_name),
            clearDescription = stringResource(R.string.feature_contacts_clear),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            backdrop = Backdrop.Overlay,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}
