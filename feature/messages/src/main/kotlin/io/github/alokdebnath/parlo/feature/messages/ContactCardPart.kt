package io.github.alokdebnath.parlo.feature.messages

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.messaging.VCardContact
import io.github.alokdebnath.parlo.core.messaging.VCards
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A contact card (vCard) part in a bubble: the person's name and first number or address, and an
 * Add to contacts button that opens the phone's contacts app with the details filled in. Reads the
 * card itself, off the main thread; until it is read, or when it can't be, the card shows plainly.
 */
@Composable
internal fun ContactCardPart(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val contact by produceState<VCardContact?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    it.readUpTo(MAX_CARD_BYTES).toString(Charsets.UTF_8)
                }
            }.getOrNull()?.let(VCards::parse)
        }
    }
    // Opaque and apart from both kinds of bubble, so its text reads on either.
    Column(
        modifier
            .widthIn(min = 220.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
            .animateContentSize(ParloMotion.standard())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedContent(
            targetState = contact,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "contact card",
            modifier = Modifier.fillMaxWidth(),
        ) { card ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(card?.name, size = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        card?.name?.takeIf { it.isNotEmpty() }
                            ?: stringResource(R.string.feature_messages_contact_card_unreadable),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    (card?.numbers?.firstOrNull() ?: card?.emails?.firstOrNull())?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        contact?.let { card ->
            ParloButton(
                text = stringResource(R.string.feature_messages_contact_card_add),
                onClick = { addToContacts(context, card) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Tonal,
                icon = ParloIcons.UserPlus,
                backdrop = Backdrop.Overlay,
            )
        }
    }
}

private fun addToContacts(context: android.content.Context, card: VCardContact) {
    val intent = Intent(ContactsContract.Intents.Insert.ACTION, ContactsContract.Contacts.CONTENT_URI)
        .putExtra(ContactsContract.Intents.Insert.NAME, card.name)
        .putExtra(ContactsContract.Intents.Insert.PHONE, card.numbers.firstOrNull())
        .putExtra(ContactsContract.Intents.Insert.EMAIL, card.emails.firstOrNull())
        .putExtra("finishActivityOnSaveCompleted", true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    card.numbers.getOrNull(1)?.let { intent.putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No contacts app to receive it.
    }
}

private fun InputStream.readUpTo(max: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val chunk = ByteArray(CHUNK_BYTES)
    while (out.size() < max) {
        val read = read(chunk, 0, minOf(chunk.size, max - out.size()))
        if (read < 0) break
        out.write(chunk, 0, read)
    }
    return out.toByteArray()
}

private const val CHUNK_BYTES = 8192

/** A contact card is a few hundred bytes; anything much larger isn't one worth reading whole. */
private const val MAX_CARD_BYTES = 256 * 1024
