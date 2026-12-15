package io.github.alokdebnath.parlo.core.messaging

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import android.provider.Telephony.TextBasedSmsColumns
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Incoming texts. Android delivers them only to the default SMS app, which must store them itself:
 * nothing else will. A long text arrives as several parts in one broadcast and is joined here.
 */
@AndroidEntryPoint
class SmsDeliverReceiver : BroadcastReceiver() {
    @Inject internal lateinit var notifier: MessageNotifier

    @Inject internal lateinit var blockRules: BlockRules

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = runCatching { Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()?.filterNotNull().orEmpty()
        if (parts.isEmpty()) return
        val first = parts.first()
        val address = first.displayOriginatingAddress ?: first.originatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody.orEmpty() }
        val flash = first.messageClass == SmsMessage.MessageClass.CLASS_0
        val subscriptionId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra(LEGACY_SUBSCRIPTION_EXTRA, SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
        val values = ContentValues().apply {
            put(TextBasedSmsColumns.ADDRESS, address)
            put(TextBasedSmsColumns.BODY, body)
            put(TextBasedSmsColumns.DATE, System.currentTimeMillis())
            put(TextBasedSmsColumns.DATE_SENT, first.timestampMillis)
            put(TextBasedSmsColumns.READ, 0)
            put(TextBasedSmsColumns.SEEN, 0)
            put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_INBOX)
            put(TextBasedSmsColumns.PROTOCOL, first.protocolIdentifier)
            put(TextBasedSmsColumns.REPLY_PATH_PRESENT, first.isReplyPathPresent)
            first.serviceCenterAddress?.let { put(TextBasedSmsColumns.SERVICE_CENTER, it) }
            first.pseudoSubject?.takeIf { it.isNotEmpty() }?.let { put(TextBasedSmsColumns.SUBJECT, it) }
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                put(TextBasedSmsColumns.SUBSCRIPTION_ID, subscriptionId)
            }
        }
        val pending = goAsync()
        scope.launch {
            try {
                // Stored first, whatever the rules say: the message is never lost to a rule.
                // The store files it under the sender's conversation, creating one if needed.
                val uri = context.contentResolver.insert(Sms.Inbox.CONTENT_URI, values) ?: return@launch
                // A message the user's rules block stays, but quietly: read, and no notification.
                when {
                    blockRules.blocks(address, body) -> blockRules.quiet(context, uri)
                    flash -> notifier.notifyFlash(uri, address, body)
                    else -> notifier.notifyIncoming(uri)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not store an incoming message", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SmsDeliverReceiver"

        /** Where Android 10 and some vendors put the SIM's subscription id. */
        const val LEGACY_SUBSCRIPTION_EXTRA = "subscription"
    }
}
