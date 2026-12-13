package io.github.alokdebnath.parlo.feature.contacts

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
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
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.HeroHeader
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionBlue
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionWhatsApp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import io.github.alokdebnath.parlo.core.telecom.WhatsApp
import io.github.alokdebnath.parlo.core.telecom.rememberWhatsAppFor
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

    val blocked = stringResource(R.string.feature_contacts_blocked).takeIf { state.blocked }
    LargeHeaderList(
        title = contact?.displayName.orEmpty(),
        hero = true,
        navigationIcon = {
            ParloBackButton(navigator::back)
        },
        actions = {
            if (contact == null) return@LargeHeaderList
            StarButton(starred = contact.starred, onToggle = viewModel::toggleStarred)
            ParloIconButton(
                ParloIcons.PencilSimple,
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
            // One UI's contact page: the picture large and centred, the name under it.
            HeroHeader(title = contact?.displayName.orEmpty(), subtitle = blocked) {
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

    // The contact may drop out of state (deleted) while the dialog slides away; keep what it showed.
    val shownContact = rememberLastNonNull(contact)
    ParloDialog(
        visible = contact != null && confirmBlock,
        onDismiss = { confirmBlock = false },
        confirmLabel = stringResource(R.string.feature_contacts_block),
        onConfirm = { viewModel.setBlocked(true) },
        title = shownContact?.let { stringResource(R.string.feature_contacts_block_title, it.displayName) },
        text = stringResource(R.string.feature_contacts_block_explain),
        destructive = true,
    )
    ParloDialog(
        visible = confirmDelete,
        onDismiss = { confirmDelete = false },
        confirmLabel = stringResource(R.string.feature_contacts_delete),
        onConfirm = {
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
        title = resources.getQuantityString(R.plurals.feature_contacts_delete_confirm, 1, 1),
        text = stringResource(R.string.feature_contacts_delete_explain),
        destructive = true,
    )
}

@Composable
private fun QuickActions(contact: ContactDetails, viewModel: ContactDetailsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phone = contact.phones.firstOrNull { it.isPrimary } ?: contact.phones.firstOrNull()
    val email = contact.emails.firstOrNull()
    val whatsApp = rememberWhatsAppFor(phone?.value.orEmpty())
    Row(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        RoundAction(
            ParloIcons.PhoneFill,
            stringResource(R.string.feature_contacts_call),
            { phone?.let { viewModel.call(it.value) } },
            enabled = phone != null,
            size = 56.dp,
            contentColor = ParloGreen,
        )
        RoundAction(
            ParloIcons.ChatCircleDotsFill,
            stringResource(R.string.feature_contacts_message),
            { phone?.let { ExternalActions.message(context, it.value) } },
            enabled = phone != null,
            size = 56.dp,
            contentColor = ActionBlue,
        )
        AnimatedVisibility(
            visible = whatsApp.isNotEmpty(),
            enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
        ) {
            RoundAction(
                ParloIcons.WhatsappLogoFill,
                // Named for the app it opens, so a phone with only Business says so.
                stringResource(
                    if (whatsApp.firstOrNull()?.let(WhatsApp::isBusiness) == true) {
                        R.string.feature_contacts_whatsapp_business
                    } else {
                        R.string.feature_contacts_whatsapp
                    },
                ),
                { phone?.let { WhatsApp.open(context, it.value, whatsApp.firstOrNull() ?: return@RoundAction) } },
                size = 56.dp,
                contentColor = ActionWhatsApp,
            )
        }
        RoundAction(
            ParloIcons.EnvelopeSimple,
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
                        RowDivider()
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
                val whatsApp = rememberWhatsAppFor(phone.value)
                DetailRow(phone.value, phone.label(FieldKind.Phone), onClick = {
                    onCall(phone.value)
                }, copyable = true) {
                    // Both WhatsApp apps get a button when both are installed: a number may be on either.
                    WhatsApp.PACKAGES.forEach { pkg ->
                        val business = WhatsApp.isBusiness(pkg)
                        AnimatedVisibility(
                            visible = pkg in whatsApp,
                            enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
                            exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
                        ) {
                            ParloIconButton(
                                ParloIcons.WhatsappLogoFill,
                                stringResource(
                                    if (business) {
                                        R.string.feature_contacts_whatsapp_business_to
                                    } else {
                                        R.string.feature_contacts_whatsapp_to
                                    },
                                    phone.value,
                                ),
                                onClick = { WhatsApp.open(context, phone.value, pkg) },
                            )
                        }
                    }
                    ParloIconButton(
                        ParloIcons.ChatCircleDotsFill,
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
                }, copyable = true)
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
                val details = listOf(org.title, org.department).filter { it.isNotBlank() && it != org.company }
                DetailRow(
                    org.company.ifBlank { org.title },
                    when (details.size) {
                        0 -> null
                        1 -> details[0]
                        else -> stringResource(R.string.feature_contacts_org_details, details[0], details[1])
                    },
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
    /** A long press copies the value, with a haptic and a short confirmation. */
    copyable: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val copied = stringResource(R.string.feature_contacts_copied)
    val copyLabel = stringResource(R.string.feature_contacts_copy)
    val onCopy: (() -> Unit)? = if (copyable) {
        {
            ExternalActions.copy(context, label ?: "", value)
            // Android 13+ confirms a copy itself; a second message would sit under its preview.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) messenger.show(copied)
        }
    } else {
        null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onCopy != null) {
                    Modifier.pressable(
                        onClick = onClick,
                        onLongClick = onCopy,
                        onLongClickLabel = copyLabel.takeIf { onCopy != null },
                        pressedScale = PressScale.Row,
                        highlight = true,
                    )
                } else {
                    Modifier
                },
            )
            // One height for every row, so a one-line row is no thinner than a two-line one.
            .heightIn(min = 72.dp)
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
                pressedScale = PressScale.Icon,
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
                if (on) ParloIcons.StarFill else ParloIcons.Star,
                contentDescription = null,
                tint = if (on) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }
    }
}
