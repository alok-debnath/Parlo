package io.github.alokdebnath.parlo.navigation

import android.content.Intent
import android.provider.ContactsContract
import io.github.alokdebnath.parlo.MainActivity
import io.github.alokdebnath.parlo.core.messaging.MessagingLaunch
import io.github.alokdebnath.parlo.core.recording.LaunchActions
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey

/** Where an intent asked the app to open. */
sealed interface StartDestination {
    data class Keypad(val number: String) : StartDestination
    data object Recents : StartDestination
    data object Contacts : StartDestination
    data class ViewContact(val contactId: Long) : StartDestination
    data class EditContact(val key: ContactEditKey) : StartDestination
    data object Messages : StartDestination

    /** A conversation, from a notification or an sms: link; [draft] fills the text field. */
    data class Conversation(val threadId: Long, val draft: String? = null) : StartDestination

    /** A new message with no one chosen yet: an sms: link without a number, or something shared into Parlo. */
    data class NewMessage(val draft: String? = null, val attachments: List<String> = emptyList()) : StartDestination

    /** Record calls settings, from the "Voicemail is paused" notification (full build only). */
    data object RecorderSettings : StartDestination
}

/** Whether this is a plain launch or a request for the Recents, Contacts or Messages tab. */
fun StartDestination?.isTab(): Boolean = this == null ||
    this == StartDestination.Recents ||
    this == StartDestination.Contacts ||
    this == StartDestination.Messages

/**
 * Where this intent asks the app to go, or null for one the app doesn't handle. A contact URI
 * (view or edit) and an sms: link are not covered: their contact or conversation has to be looked
 * up first.
 */
fun Intent.toStartDestination(): StartDestination? = when (action) {
    MainActivity.ACTION_SHOW_CONTACTS -> StartDestination.Contacts

    LaunchActions.SHOW_RECENTS -> StartDestination.Recents

    LaunchActions.SHOW_RECORDER_SETTINGS -> StartDestination.RecorderSettings

    MessagingLaunch.ACTION_SHOW_MESSAGES -> StartDestination.Messages

    MessagingLaunch.ACTION_SHOW_CONVERSATION -> getLongExtra(MessagingLaunch.EXTRA_THREAD_ID, -1)
        .takeIf { it >= 0 }
        ?.let { StartDestination.Conversation(it) }

    Intent.ACTION_INSERT, Intent.ACTION_INSERT_OR_EDIT -> StartDestination.EditContact(
        ContactEditKey(
            phone = getStringExtra(ContactsContract.Intents.Insert.PHONE),
            name = getStringExtra(ContactsContract.Intents.Insert.NAME),
            email = getStringExtra(ContactsContract.Intents.Insert.EMAIL),
        ),
    )

    Intent.ACTION_DIAL, Intent.ACTION_VIEW -> StartDestination.Keypad(data?.schemeSpecificPart.orEmpty())

    else -> null
}
