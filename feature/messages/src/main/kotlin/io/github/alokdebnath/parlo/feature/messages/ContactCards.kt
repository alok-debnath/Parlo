package io.github.alokdebnath.parlo.feature.messages

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.alokdebnath.parlo.core.messaging.CaptureFiles
import io.github.alokdebnath.parlo.core.messaging.VCards

/** Turns a contact picked from the phone's contacts into a vCard file ready to attach. */
internal object ContactCards {
    /** The card's file for the contact at [contact] (a picked contact's URI), or null when it can't be read. */
    fun fileFor(context: Context, contact: Uri): Uri? = runCatching {
        val resolver = context.contentResolver
        val name = resolver.query(contact, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.takeIf { it.isNotBlank() } ?: return null
        val numbers = values(resolver, contact, Phone.CONTENT_ITEM_TYPE)
        val emails = values(resolver, contact, Email.CONTENT_ITEM_TYPE)
        if (numbers.isEmpty() && emails.isEmpty()) return null
        val file = CaptureFiles.create(context, "contact", "vcf")
        file.writeText(VCards.build(name, numbers, emails), Charsets.UTF_8)
        CaptureFiles.uriOf(context, file)
    }.getOrNull()

    /** The contact's numbers or addresses of one kind, each once. */
    private fun values(resolver: ContentResolver, contact: Uri, mimeType: String): List<String> = resolver.query(
        Uri.withAppendedPath(contact, ContactsContract.Contacts.Data.CONTENT_DIRECTORY),
        arrayOf(ContactsContract.Data.DATA1),
        "${ContactsContract.Data.MIMETYPE} = ?",
        arrayOf(mimeType),
        null,
    )?.use { cursor ->
        buildList { while (cursor.moveToNext()) cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(::add) }
    }.orEmpty().distinct()
}
