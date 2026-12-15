package io.github.alokdebnath.parlo.core.messaging

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.TextBasedSmsColumns
import android.telephony.SmsMessage
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The radio's answers for an outgoing SMS: each part sent (or not), and the delivery report. */
@AndroidEntryPoint
class SmsStatusReceiver : BroadcastReceiver() {
    @Inject internal lateinit var notifier: MessageNotifier

    @Inject @ApplicationScope
    internal lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val result = resultCode
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_SENT -> onSent(context, uri, intent, result)
                    ACTION_DELIVERED -> onDelivered(context, uri, intent)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun onSent(context: Context, uri: Uri, intent: Intent, result: Int) {
        if (result != Activity.RESULT_OK) {
            // Any part failing fails the message; the error code says why (no service, radio off...).
            // A long text fails part by part: only the first failure notifies.
            if (markFailed(context, uri, intent.getIntExtra(EXTRA_ERROR_CODE, result))) notifier.notifySendFailed(uri)
            return
        }
        val last = intent.getIntExtra(EXTRA_PART, 0) == intent.getIntExtra(EXTRA_PARTS, 1) - 1
        if (!last) return
        // Only a message still in the outbox moves on: a part that failed earlier keeps it Failed.
        update(
            context,
            uri,
            ContentValues().apply { put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_SENT) },
            "${TextBasedSmsColumns.TYPE} = ${TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX}",
        )
    }

    private fun onDelivered(context: Context, uri: Uri, intent: Intent) {
        val pdu = intent.getByteArrayExtra("pdu") ?: return
        val report =
            runCatching { SmsMessage.createFromPdu(pdu, intent.getStringExtra("format")) }.getOrNull() ?: return
        val status = report.status
        val stored = when {
            status == STATUS_COMPLETE -> TextBasedSmsColumns.STATUS_COMPLETE
            status >= TP_STATUS_FAILED_FROM -> TextBasedSmsColumns.STATUS_FAILED
            else -> TextBasedSmsColumns.STATUS_PENDING
        }
        update(context, uri, ContentValues().apply { put(TextBasedSmsColumns.STATUS, stored) }, null)
    }

    companion object {
        internal const val ACTION_SENT = "io.github.alokdebnath.parlo.action.SMS_SENT"
        internal const val ACTION_DELIVERED = "io.github.alokdebnath.parlo.action.SMS_DELIVERED"
        internal const val EXTRA_PART = "part"
        internal const val EXTRA_PARTS = "parts"
        private const val EXTRA_ERROR_CODE = "errorCode"

        /** TP-Status (3GPP TS 23.040): 0 delivered, 0x20-0x3F still trying, 0x40 and up given up. */
        private const val STATUS_COMPLETE = 0
        private const val TP_STATUS_FAILED_FROM = 0x40

        /** Marks the message failed; true if it wasn't already. */
        internal fun markFailed(context: Context, uri: Uri, errorCode: Int): Boolean = update(
            context,
            uri,
            ContentValues().apply {
                put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_FAILED)
                put(TextBasedSmsColumns.ERROR_CODE, errorCode)
            },
            "${TextBasedSmsColumns.TYPE} != ${TextBasedSmsColumns.MESSAGE_TYPE_FAILED}",
        ) > 0

        private fun update(context: Context, uri: Uri, values: ContentValues, where: String?): Int {
            return try {
                context.contentResolver.update(uri, values, where, null)
            } catch (e: Exception) {
                Log.w("SmsStatus", "Could not update the message's status", e)
                0
            }
        }
    }
}
