package io.github.alokdebnath.parlo.core.messaging

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import android.provider.Telephony.TextBasedSmsColumns
import android.provider.Telephony.Threads
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Sends text messages. Each one is written to the store's outbox first, so it shows at once as
 * "Sending", and [SmsStatusReceiver] moves it to Sent or Failed when the network answers.
 */
@Singleton
internal class SmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {

    /** Sends [message] to [address] and returns the stored message; throws [MessageNotSent] if the store refused it. */
    suspend fun send(address: String, message: String, subscriptionId: Int?, deliveryReport: Boolean): Uri =
        withContext(Dispatchers.IO) {
            // With "simple characters" on, what is stored and sent is the plain version.
            val text = if (settings.messagingSettings.first().simpleCharacters) {
                SimpleCharacters.simplify(message)
            } else {
                message
            }
            val thread = runCatching { Threads.getOrCreateThreadId(context, address) }
                .getOrElse { throw MessageNotSent(MessageNotSent.Reason.NotDefaultApp, it) }
            val values = ContentValues().apply {
                put(TextBasedSmsColumns.ADDRESS, address)
                put(TextBasedSmsColumns.BODY, text)
                put(TextBasedSmsColumns.DATE, System.currentTimeMillis())
                put(TextBasedSmsColumns.READ, 1)
                put(TextBasedSmsColumns.SEEN, 1)
                put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX)
                put(TextBasedSmsColumns.THREAD_ID, thread)
                put(
                    TextBasedSmsColumns.STATUS,
                    if (deliveryReport) TextBasedSmsColumns.STATUS_PENDING else TextBasedSmsColumns.STATUS_NONE,
                )
                subscriptionId?.let { put(TextBasedSmsColumns.SUBSCRIPTION_ID, it) }
            }
            val uri = runCatching { context.contentResolver.insert(Sms.CONTENT_URI, values) }
                .onFailure { Log.w(TAG, "Could not store the outgoing message", it) }
                .getOrNull() ?: throw MessageNotSent(MessageNotSent.Reason.Failed)
            transmit(uri, address, text, subscriptionId, deliveryReport)
            uri
        }

    /** Sends a stored message again: back to the outbox, then out. */
    suspend fun resend(uri: Uri, deliveryReport: Boolean) = withContext(Dispatchers.IO) {
        val row = context.contentResolver.query(
            uri,
            arrayOf(TextBasedSmsColumns.ADDRESS, TextBasedSmsColumns.BODY, TextBasedSmsColumns.SUBSCRIPTION_ID),
            null,
            null,
            null,
        )?.use { if (it.moveToFirst()) Triple(it.getString(0), it.getString(1), it.getInt(2)) else null }
            ?: return@withContext
        val (address, body, subId) = row
        if (address.isNullOrBlank() || body == null) return@withContext
        val values = ContentValues().apply {
            put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX)
            put(TextBasedSmsColumns.DATE, System.currentTimeMillis())
            put(
                TextBasedSmsColumns.STATUS,
                if (deliveryReport) TextBasedSmsColumns.STATUS_PENDING else TextBasedSmsColumns.STATUS_NONE,
            )
            put(TextBasedSmsColumns.ERROR_CODE, 0)
        }
        context.contentResolver.update(uri, values, null, null)
        transmit(uri, address, body, subId.takeIf { it >= 0 }, deliveryReport)
    }

    private fun transmit(uri: Uri, address: String, text: String, subscriptionId: Int?, deliveryReport: Boolean) {
        try {
            val manager = context.smsManager(subscriptionId)
            val parts = manager.divideMessage(text).ifEmpty { arrayListOf(text) }
            val sent = ArrayList(parts.indices.map { statusIntent(SmsStatusReceiver.ACTION_SENT, uri, it, parts.size) })
            // One delivery report for the whole message, on its last part.
            val delivered = ArrayList(
                parts.indices.map {
                    if (deliveryReport && it == parts.lastIndex) {
                        statusIntent(SmsStatusReceiver.ACTION_DELIVERED, uri, it, parts.size)
                    } else {
                        null
                    }
                },
            )
            if (parts.size == 1) {
                manager.sendTextMessage(address, null, parts[0], sent[0], delivered[0])
            } else {
                manager.sendMultipartTextMessage(address, null, parts, sent, delivered)
            }
        } catch (e: Exception) {
            // No SIM, no service, or a number the radio refuses: the message fails at once.
            Log.w(TAG, "Could not send the message", e)
            SmsStatusReceiver.markFailed(context, uri, errorCode = 0)
        }
    }

    /**
     * Mutable, so the radio can add its result extras. Each part has its own request code, so
     * the parts' intents stay separate rather than replacing one another.
     */
    private fun statusIntent(action: String, uri: Uri, part: Int, parts: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            part,
            Intent(action, uri, context, SmsStatusReceiver::class.java)
                .putExtra(SmsStatusReceiver.EXTRA_PART, part)
                .putExtra(SmsStatusReceiver.EXTRA_PARTS, parts),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private companion object {
        const val TAG = "SmsSender"
    }
}
