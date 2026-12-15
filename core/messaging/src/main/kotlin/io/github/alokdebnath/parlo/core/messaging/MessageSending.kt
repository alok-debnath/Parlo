package io.github.alokdebnath.parlo.core.messaging

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.model.MessageKind
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Sends messages, choosing SMS or MMS the way the message and the settings call for. */
interface MessageSending {
    /**
     * Sends [text] and [attachments] to [addresses] and returns the conversation it went to; throws
     * [MessageNotSent] when it could not be sent.
     * [threadId] is the conversation it was written in, when there is one. With no
     * [subscriptionId], it goes from the SIM the conversation last used, or the default SMS SIM.
     */
    suspend fun send(
        threadId: Long?,
        addresses: List<String>,
        text: String,
        attachments: List<Uri> = emptyList(),
        subscriptionId: Int? = null,
    ): Long

    /** Tries a failed message again. */
    suspend fun resend(key: MessageKey)

    /** Downloads an MMS that was announced but not fetched (automatic download off, or it failed). */
    suspend fun download(key: MessageKey)
}

@Singleton
internal class DefaultMessageSending @Inject constructor(
    private val messages: TelephonyMessagesRepository,
    private val sms: SmsSender,
    private val mms: MmsSender,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context,
) : MessageSending {

    override suspend fun send(
        threadId: Long?,
        addresses: List<String>,
        text: String,
        attachments: List<Uri>,
        subscriptionId: Int?,
    ): Long {
        val people = addresses.map(String::trim).filter(String::isNotEmpty).distinct()
        require(people.isNotEmpty()) { "A message needs someone to go to" }
        if (!SmsRole.isHeld(context)) throw MessageNotSent(MessageNotSent.Reason.NotDefaultApp)
        val options = settings.messagingSettings.first()
        val conversation = threadId ?: runCatching { messages.threadIdFor(people) }
            .getOrElse { throw MessageNotSent(MessageNotSent.Reason.NotDefaultApp, it) }
        // Writing in a conversation brings it back from Archived or the trash.
        messages.restoreConversations(listOf(conversation))
        messages.setArchived(listOf(conversation), false)
        val sim = subscriptionId ?: messages.recent(conversation, 1).lastOrNull()?.subscriptionId
        // Some carriers turn group MMS off; then everyone gets their own text.
        val asGroup = people.size > 1 && options.groupAsMms && MmsLimits.of(context, sim).groupMmsEnabled
        if (attachments.isNotEmpty() || asGroup) {
            mms.send(people, text, attachments, sim)
        } else {
            // One text each: every person gets their own copy, filed in their own conversation.
            people.forEach { sms.send(it, text, sim, options.deliveryReports) }
        }
        return conversation
    }

    override suspend fun resend(key: MessageKey) {
        when (key.kind) {
            MessageKind.Sms -> sms.resend(
                ContentUris.withAppendedId(Sms.CONTENT_URI, key.id),
                settings.messagingSettings.first().deliveryReports,
            )

            MessageKind.Mms -> mms.resend(ContentUris.withAppendedId(Mms.CONTENT_URI, key.id))
        }
    }

    override suspend fun download(key: MessageKey) {
        if (key.kind == MessageKind.Mms) mms.download(ContentUris.withAppendedId(Mms.CONTENT_URI, key.id))
    }
}
