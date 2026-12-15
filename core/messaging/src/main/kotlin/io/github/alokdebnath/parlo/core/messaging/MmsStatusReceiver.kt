package io.github.alokdebnath.parlo.core.messaging

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.BaseMmsColumns
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.mms.MmsBox
import io.github.alokdebnath.parlo.core.mms.PduPersister
import io.github.alokdebnath.parlo.core.mms.pdu.NotifyRespInd
import io.github.alokdebnath.parlo.core.mms.pdu.PduHeaders
import io.github.alokdebnath.parlo.core.mms.pdu.PduParser
import io.github.alokdebnath.parlo.core.mms.pdu.RetrieveConf
import io.github.alokdebnath.parlo.core.mms.pdu.SendConf
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The system MMS service's answers: a message sent (or not), a download finished (or not). */
@AndroidEntryPoint
class MmsStatusReceiver : BroadcastReceiver() {
    @Inject internal lateinit var notifier: MessageNotifier

    @Inject internal lateinit var sender: MmsSender

    @Inject internal lateinit var sims: MessagingSims

    @Inject internal lateinit var blockRules: BlockRules

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val result = resultCode
        val file = intent.getStringExtra(EXTRA_FILE)
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_SENT -> intent.data?.let { onSent(context, it, result, intent) }
                    ACTION_DOWNLOADED -> intent.data?.let { onDownloaded(context, it, result, file, intent) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not handle the MMS result", e)
            } finally {
                file?.let { MmsFileProvider.file(context, it).delete() }
                pending.finish()
            }
        }
    }

    private suspend fun onSent(context: Context, message: Uri, result: Int, intent: Intent) {
        if (result != Activity.RESULT_OK) {
            MmsSender.markFailed(context, message)
            notifier.notifySendFailed(message)
            return
        }
        val stored = PduPersister(context).move(message, MmsBox.SENT)
        // The carrier's receipt carries the message id, which later delivery reports refer to.
        val confirmation = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)?.let {
            PduParser(it).parse()
        } as? SendConf
        confirmation?.messageId?.let { id ->
            context.contentResolver.update(
                stored,
                ContentValues().apply {
                    put(BaseMmsColumns.MESSAGE_ID, id)
                },
                null,
                null,
            )
        }
    }

    private suspend fun onDownloaded(context: Context, notification: Uri, result: Int, file: String?, intent: Intent) {
        val bytes = file?.let { MmsFileProvider.file(context, it) }?.takeIf { it.exists() }?.readBytes()
        val message = bytes?.takeIf { result == Activity.RESULT_OK }?.let { PduParser(it).parse() } as? RetrieveConf
        if (message == null) {
            // The announcement stays, with "Tap to download", and the notification says it is waiting.
            Log.w(TAG, "MMS download failed: $result")
            notifier.notifyIncoming(notification)
            return
        }
        val subId = intent.getIntExtra(EXTRA_SUBSCRIPTION, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val stored = PduPersister(context).persist(message, MmsBox.INBOX, subId, sims.ownNumbers())
        context.contentResolver.delete(notification, null, null)
        message.transactionId?.let {
            sender.respond(NotifyRespInd(message.mmsVersion, it, PduHeaders.STATUS_RETRIEVED), subId)
        }
        val from = message.from?.text.orEmpty()
        val text = message.body?.parts?.filter { it.contentType == "text/plain" }?.joinToString("\n") {
            it.data?.decodeToString().orEmpty()
        }.orEmpty()
        if (blockRules.blocks(from, text)) blockRules.quiet(context, stored) else notifier.notifyIncoming(stored)
    }

    companion object {
        internal const val ACTION_SENT = "io.github.alokdebnath.parlo.action.MMS_SENT"
        internal const val ACTION_DOWNLOADED = "io.github.alokdebnath.parlo.action.MMS_DOWNLOADED"
        internal const val ACTION_RESPONDED = "io.github.alokdebnath.parlo.action.MMS_RESPONDED"
        internal const val EXTRA_FILE = "file"
        internal const val EXTRA_SUBSCRIPTION = "subscription"
        private const val TAG = "MmsStatusReceiver"
    }
}
