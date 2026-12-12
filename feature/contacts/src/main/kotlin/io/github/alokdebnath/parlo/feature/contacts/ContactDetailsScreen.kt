package io.github.alokdebnath.parlo.feature.contacts

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.launch

@Composable
fun ContactDetailsScreen(
    contactId: Long,
    navigator: ContactsNavigator,
    viewModel: ContactDetailsViewModel = hiltViewModel<ContactDetailsViewModel, ContactDetailsViewModel.Factory>(
        key = "contact-$contactId",
    ) { it.create(contactId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val contact = state.contact
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmBlock by rememberSaveable { mutableStateOf(false) }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val picked: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            viewModel.setRingtone(picked?.toString())
        }
    }

    if (contact == null && !state.loading && !state.deleting) {
        // The contact was deleted (here or elsewhere) while open.
        LaunchedEffect(Unit) { navigator.back() }
    }
    val messenger = rememberMessenger()
    val undoLabel = stringResource(R.string.feature_contacts_undo)
    val deleteFailed = stringResource(R.string.feature_contacts_delete_failed)

    LargeHeaderList(
        title = contact?.displayName.orEmpty(),
        subtitle = stringResource(R.string.feature_contacts_blocked).takeIf { state.blocked },
        navigationIcon = {
            ParloIconButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.feature_contacts_back),
                onClick = navigator::back,
            )
        },
        actions = {
            if (contact == null) return@LargeHeaderList
            StarButton(starred = contact.starred, onToggle = viewModel::toggleStarred)
            ParloIconButton(
                Icons.Filled.Edit,
                stringResource(R.string.feature_contacts_edit),
                onClick = { navigator.editContact(ContactEditKey(contactId = contact.id)) },
            )
            DetailsMenu(
                blocked = state.blocked,
                canBlock = contact.phones.isNotEmpty(),
                onBlock = { if (state.blocked) viewModel.setBlocked(false) else confirmBlock = true },
                onShare = {
                    scope.launch {
                        viewModel.vCard()?.let { vcard ->
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(
                                        Intent.ACTION_SEND,
                                    ).setType("text/x-vcard").putExtra(Intent.EXTRA_TEXT, vcard),
                                    null,
                                ),
                            )
                        }
                    }
                },
                onRingtone = {
                    ringtonePicker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                contact.ringtoneUri?.let(Uri::parse),
                            ),
                    )
                },
                onDelete = { confirmDelete = true },
            )
        },
    ) {
        item(key = "avatar") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Avatar(
                    name = contact?.displayName,
                    photoUri = contact?.photoUri,
                    size = 112.dp,
                    modifier = Modifier.sharedTextAcrossScreens(SharedKeys.avatar("contact-$contactId")),
                )
            }
        }
        // The header above is there at once; everything below fades in when the contact arrives.
        if (contact != null) {
            item(key = "actions") { QuickActions(contact, viewModel, Modifier.animateItem()) }
            detailSections(contact, state.groups.map { it.title }, onCall = viewModel::call)
            item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (contact != null && confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(stringResource(R.string.feature_contacts_block_title, contact.displayName)) },
            text = { Text(stringResource(R.string.feature_contacts_block_explain)) },
            confirmButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_block),
                    style = ButtonStyle.Text,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        confirmBlock = false
                        viewModel.setBlocked(true)
                    },
                )
            },
            dismissButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_cancel),
                    style = ButtonStyle.Text,
                    onClick = { confirmBlock = false },
                )
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(resources.getQuantityString(R.plurals.feature_contacts_delete_confirm, 1, 1)) },
            text = { Text(stringResource(R.string.feature_contacts_delete_explain)) },
            confirmButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_delete),
                    style = ButtonStyle.Text,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        confirmDelete = false
                        viewModel.delete(
                            onDeleted = { undo ->
                                navigator.back()
                                messenger.show(
                                    resources.getQuantityString(R.plurals.feature_contacts_deleted, 1, 1),
                                    undoLabel,
                                    undo,
                                )
                            },
                            onFailed = { messenger.show(deleteFailed) },
                        )
                    },
                )
            },
            dismissButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_cancel),
                    style = ButtonStyle.Text,
                    onClick = { confirmDelete = false },
                )
            },
        )
    }
}

@Composable
private fun QuickActions(contact: ContactDetails, viewModel: ContactDetailsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phone = contact.phones.firstOrNull { it.isPrimary } ?: contact.phones.firstOrNull()
    val email = contact.emails.firstOrNull()
    Row(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        RoundAction(
            Icons.Filled.Call,
            stringResource(R.string.feature_contacts_call),
            { phone?.let { viewModel.call(it.value) } },
            enabled = phone != null,
            size = 56.dp,
        )
        RoundAction(
            Icons.AutoMirrored.Filled.Message,
            stringResource(R.string.feature_contacts_message),
            { phone?.let { ExternalActions.message(context, it.value) } },
            enabled = phone != null,
            size = 56.dp,
        )
        RoundAction(
            Icons.Filled.Email,
            stringResource(R.string.feature_contacts_email),
            { email?.let { context.startActivity(Intent(Intent.ACTION_SENDTO, ("mailto:" + it.value).toUri())) } },
            enabled = email != null,
            size = 56.dp,
        )
    }
}

private fun LazyListScope.detailSections(contact: ContactDetails, groups: List<String>, onCall: (String) -> Unit) {
    fun section(key: String, title: Int, rows: List<@Composable () -> Unit>) {
        if (rows.isEmpty()) return
        item(key = "$key-header") { SectionHeader(stringResource(title), Modifier.animateItem()) }
        rows.forEachIndexed { index, row ->
            item(key = "$key-$index", contentType = if (index == rows.size - 1) CARD_END else null) {
                Column(Modifier.groupedItem(index, rows.size).animateItem()) {
                    row()
                    if (index < rows.size - 1) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = ParloSpacing.rowInset),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }

    section(
        "phones",
        R.string.feature_contacts_phone_numbers,
        contact.phones.map { phone ->
            {
                val context = LocalContext.current
                DetailRow(phone.value, phone.label(FieldKind.Phone), onClick = { onCall(phone.value) }) {
                    ParloIconButton(
                        Icons.AutoMirrored.Filled.Message,
                        stringResource(R.string.feature_contacts_message),
                        onClick = { ExternalActions.message(context, phone.value) },
                    )
                }
            }
        },
    )
    section(
        "emails",
        R.string.feature_contacts_emails,
        contact.emails.map { email ->
            {
                val context = LocalContext.current
                DetailRow(email.value, email.label(FieldKind.Email), onClick = {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, ("mailto:" + email.value).toUri()))
                })
            }
        },
    )
    section(
        "addresses",
        R.string.feature_contacts_addresses,
        contact.addresses.map { address ->
            {
                val context = LocalContext.current
                DetailRow(address.value, address.label(FieldKind.Address), onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, ("geo:0,0?q=" + Uri.encode(address.value)).toUri()),
                        )
                    }
                })
            }
        },
    )
    section(
        "events",
        R.string.feature_contacts_events,
        contact.events.map { event ->
            { DetailRow(event.value, event.label(FieldKind.Event)) }
        },
    )
    if (!contact.organization.isEmpty) {
        section(
            "org",
            R.string.feature_contacts_organization,
            listOf {
                val org = contact.organization
                DetailRow(
                    org.company.ifBlank { org.title },
                    listOf(org.title, org.department).filter {
                        it.isNotBlank() && it != org.company
                    }.joinToString(" · ").ifBlank { null },
                )
            },
        )
    }
    section(
        "web",
        R.string.feature_contacts_websites,
        contact.websites.map { url ->
            {
                val context = LocalContext.current
                DetailRow(url, null, onClick = {
                    val full = if (url.startsWith("http")) url else "https://$url"
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, full.toUri())) }
                })
            }
        },
    )
    section(
        "relations",
        R.string.feature_contacts_relations,
        contact.relations.map { rel ->
            { DetailRow(rel.value, rel.label(FieldKind.Relation)) }
        },
    )
    if (contact.note.isNotBlank()) {
        section(
            "note",
            R.string.feature_contacts_notes,
            listOf {
                DetailRow(contact.note, null)
            },
        )
    }
    if (groups.isNotEmpty()) {
        section(
            "groups",
            R.string.feature_contacts_groups,
            listOf {
                DetailRow(groups.joinToString(", "), null)
            },
        )
    }
    section(
        "accounts",
        R.string.feature_contacts_saved_in,
        listOf {
            val device = stringResource(R.string.feature_contacts_device)
            DetailRow(
                contact.rawContacts.joinToString(", ") {
                    if (it.account.isDevice) device else it.account.label
                },
                null,
            )
        },
    )
}

@Composable
private fun DetailRow(
    value: String,
    label: String?,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick !=
                    null
                ) {
                    Modifier.pressable(onClick = onClick, pressedScale = 0.985f, highlight = true)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = ParloSpacing.rowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodyLarge)
            if (label !=
                null
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun DetailsMenu(
    blocked: Boolean,
    canBlock: Boolean,
    onShare: () -> Unit,
    onRingtone: () -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_contacts_more),
        entries = listOfNotNull(
            MenuEntry(stringResource(R.string.feature_contacts_share), onClick = onShare),
            MenuEntry(stringResource(R.string.feature_contacts_ringtone), onClick = onRingtone),
            MenuEntry(
                stringResource(if (blocked) R.string.feature_contacts_unblock else R.string.feature_contacts_block),
                onClick = onBlock,
            ).takeIf { canBlock },
            MenuEntry(stringResource(R.string.feature_contacts_delete), destructive = true, onClick = onDelete),
        ),
    )
}

/** The favourite star: the old and new star swap with a bounce, and the tap ticks on or off. */
@Composable
private fun StarButton(starred: Boolean, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    val label = stringResource(
        if (starred) R.string.feature_contacts_unfavourite else R.string.feature_contacts_favourite,
    )
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .pressable(
                onClick = {
                    haptics.toggle(!starred)
                    onToggle()
                },
                haptic = false,
                pressedScale = 0.86f,
                highlight = true,
                role = null,
            )
            .semantics {
                contentDescription = label
                role = Role.Switch
                toggleableState = ToggleableState(starred)
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = starred,
            transitionSpec = {
                (scaleIn(ParloMotion.bouncy(), initialScale = 0.3f) + fadeIn(ParloMotion.standard()))
                    .togetherWith(
                        scaleOut(ParloMotion.standard(), targetScale = 0.3f) + fadeOut(ParloMotion.standard()),
                    )
            },
            label = "favourite star",
        ) { on ->
            Icon(
                if (on) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                tint = if (on) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }
    }
}
