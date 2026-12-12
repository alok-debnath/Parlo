package io.github.alokdebnath.parlo.feature.contacts

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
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

    if (contact == null) {
        // The contact was deleted (here or elsewhere) while open.
        if (!state.loading) LaunchedEffect(Unit) { navigator.back() }
        return
    }

    LargeHeaderList(
        title = contact.displayName,
        subtitle = stringResource(R.string.feature_contacts_blocked).takeIf { state.blocked },
        navigationIcon = {
            IconButton(onClick = navigator::back) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.feature_contacts_back),
                )
            }
        },
        actions = {
            IconButton(onClick = viewModel::toggleStarred) {
                Icon(
                    if (contact.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = if (contact.starred) {
                        stringResource(R.string.feature_contacts_unfavourite)
                    } else {
                        stringResource(R.string.feature_contacts_favourite)
                    },
                )
            }
            IconButton(onClick = { navigator.editContact(ContactEditKey(contactId = contact.id)) }) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.feature_contacts_edit))
            }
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
                Avatar(name = contact.displayName, photoUri = contact.photoUri, size = 112.dp)
            }
        }
        item(key = "actions") { QuickActions(contact, viewModel) }
        detailSections(contact, state.groups.map { it.title }, onCall = viewModel::call)
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }

    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(stringResource(R.string.feature_contacts_block_title, contact.displayName)) },
            text = { Text(stringResource(R.string.feature_contacts_block_explain)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmBlock = false
                    viewModel.setBlocked(true)
                }) { Text(stringResource(R.string.feature_contacts_block)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmBlock = false
                }) { Text(stringResource(R.string.feature_contacts_cancel)) }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(resources.getQuantityString(R.plurals.feature_contacts_delete_confirm, 1, 1)) },
            text = { Text(stringResource(R.string.feature_contacts_delete_explain)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(navigator::back)
                }) { Text(stringResource(R.string.feature_contacts_delete)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                }) { Text(stringResource(R.string.feature_contacts_cancel)) }
            },
        )
    }
}

@Composable
private fun QuickActions(contact: ContactDetails, viewModel: ContactDetailsViewModel) {
    val context = LocalContext.current
    val phone = contact.phones.firstOrNull { it.isPrimary } ?: contact.phones.firstOrNull()
    val email = contact.emails.firstOrNull()
    Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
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

private fun androidx.compose.foundation.lazy.LazyListScope.detailSections(
    contact: ContactDetails,
    groups: List<String>,
    onCall: (String) -> Unit,
) {
    fun section(key: String, title: Int, rows: List<@Composable () -> Unit>) {
        if (rows.isEmpty()) return
        item(key = "$key-header") { SectionHeader(stringResource(title)) }
        rows.forEachIndexed { index, row ->
            item(key = "$key-$index") {
                Column(Modifier.groupedItem(index, rows.size)) {
                    row()
                    if (index < rows.size - 1) {
                        HorizontalDivider(
                            Modifier.padding(start = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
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
                    IconButton(onClick = { ExternalActions.message(context, phone.value) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Message,
                            contentDescription = stringResource(R.string.feature_contacts_message),
                        )
                    }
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
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.feature_contacts_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                R.string.feature_contacts_share to onShare,
                R.string.feature_contacts_ringtone to onRingtone,
                (if (blocked) R.string.feature_contacts_unblock else R.string.feature_contacts_block)
                    .takeIf { canBlock } to onBlock,
                R.string.feature_contacts_delete to onDelete,
            ).mapNotNull { (label, action) -> label?.let { it to action } }.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
}
