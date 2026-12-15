package io.github.alokdebnath.parlo.core.messaging

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.BaseMmsColumns
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.TextBasedSmsColumns
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Upkeep run when the app starts and after a restart: empties trash older than 30 days, sets
 * scheduled messages' alarms again, and marks as failed any message left "Sending" for long, which
 * happens when the app is stopped mid-send.
 */
@Singleton
class MessagingMaintenance @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messages: MessagesRepository,
    private val scheduler: MessageScheduler,
) {
    suspend fun run() {
        if (!SmsRole.isHeld(context)) return
        runCatching { messages.emptyOldTrash() }.onFailure { Log.w(TAG, "Trash not emptied", it) }
        runCatching { scheduler.rearm() }.onFailure { Log.w(TAG, "Scheduled messages not re-armed", it) }
        runCatching { failStuckSends() }.onFailure { Log.w(TAG, "Stuck messages not cleared", it) }
    }

    private suspend fun failStuckSends() = withContext(Dispatchers.IO) {
        val before = System.currentTimeMillis() - STUCK_AFTER_MILLIS
        context.contentResolver.update(
            Sms.CONTENT_URI,
            ContentValues().apply { put(TextBasedSmsColumns.TYPE, TextBasedSmsColumns.MESSAGE_TYPE_FAILED) },
            "(${TextBasedSmsColumns.TYPE} = ${TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX} OR " +
                "${TextBasedSmsColumns.TYPE} = ${TextBasedSmsColumns.MESSAGE_TYPE_QUEUED}) AND " +
                "${TextBasedSmsColumns.DATE} < ?",
            arrayOf("$before"),
        )
        context.contentResolver.update(
            Mms.CONTENT_URI,
            ContentValues().apply { put(BaseMmsColumns.MESSAGE_BOX, BaseMmsColumns.MESSAGE_BOX_FAILED) },
            "${BaseMmsColumns.MESSAGE_BOX} = ${BaseMmsColumns.MESSAGE_BOX_OUTBOX} AND ${BaseMmsColumns.DATE} < ?",
            arrayOf("${before / 1000}"),
        )
    }

    private companion object {
        const val TAG = "MessagingMaintenance"

        /** A send the radio hasn't answered in this long is not coming back. */
        const val STUCK_AFTER_MILLIS = 15 * 60 * 1000L
    }
}
