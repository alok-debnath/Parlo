package io.github.alokdebnath.parlo.core.telecom

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

/** Hands work to other apps: messaging, and contacts until Parlo's own contacts screens open. */
object ExternalActions {
    fun message(context: Context, number: String) =
        start(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    /** Adds [number] to a new or existing contact. */
    fun addToContact(context: Context, number: String) = start(
        context,
        Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
            type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, number)
        },
    )

    fun viewContact(context: Context, contactId: Long) = start(
        context,
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)),
    )

    fun share(context: Context, text: String) = start(
        context,
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
    )

    /** Copies [text] to the clipboard. Android 13+ shows its own confirmation. */
    fun copy(context: Context, label: String, text: String) {
        context.getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
