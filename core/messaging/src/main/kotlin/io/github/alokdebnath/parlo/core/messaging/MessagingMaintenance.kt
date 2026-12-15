package io.github.alokdebnath.parlo.core.messaging

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.BaseMmsColumns
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.TextBasedSmsColumns
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.util.queryList
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory
import io.github.alokdebnath.parlo.core.messaging.insight.Sender
import io.github.alokdebnath.parlo.core.messaging.insight.categorize
import io.github.alokdebnath.parlo.core.messaging.insight.parseSender
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
    private val reminders: MessageReminders,
    private val settings: SettingsRepository,
    private val dao: MessagingDao,
    private val callers: CallerInfoRepository,
) {
    /** Runs this once a day in the background, so old codes and offers go even if the app isn't opened. */
    fun scheduleDaily() = MessagingUpkeepWorker.schedule(context)

    suspend fun run() {
        // Reminders don't depend on the SMS role.
        runCatching { reminders.rearm() }.onFailure { Log.w(TAG, "Reminders not re-armed", it) }
        if (!SmsRole.isHeld(context)) return
        runCatching { messages.emptyOldTrash() }.onFailure { Log.w(TAG, "Trash not emptied", it) }
        runCatching { scheduler.rearm() }.onFailure { Log.w(TAG, "Scheduled messages not re-armed", it) }
        runCatching { failStuckSends() }.onFailure { Log.w(TAG, "Stuck messages not cleared", it) }
    }

    /** The once-a-day part, run by the background worker: also deletes old codes and offers, and spare copies. */
    suspend fun runDaily() {
        run()
        if (!SmsRole.isHeld(context)) return
        runCatching { deleteExpired() }.onFailure { Log.w(TAG, "Old codes and offers not deleted", it) }
        runCatching { scheduler.sweepFiles() }.onFailure { Log.w(TAG, "Spare attachment copies not cleared", it) }
    }

    /**
     * Deletes one-time codes and offers older than the user's settings allow. Only from business
     * senders and short codes not saved as contacts, and never a starred message.
     */
    private suspend fun deleteExpired() = withContext(Dispatchers.IO) {
        val options = settings.messagingSettings.first()
        if (options.deleteCodesAfterHours == 0 && options.deleteOffersAfterDays == 0) return@withContext
        val now = System.currentTimeMillis()
        val codesBefore = now - options.deleteCodesAfterHours * HOUR_MILLIS
        val offersBefore = now - options.deleteOffersAfterDays * DAY_MILLIS
        val oldest = maxOf(
            if (options.deleteCodesAfterHours > 0) codesBefore else Long.MIN_VALUE,
            if (options.deleteOffersAfterDays > 0) offersBefore else Long.MIN_VALUE,
        )
        val starred = dao.starredSmsIds().toSet()
        val doomed = context.contentResolver.queryList(
            Sms.CONTENT_URI,
            arrayOf(Sms._ID, TextBasedSmsColumns.ADDRESS, TextBasedSmsColumns.BODY, TextBasedSmsColumns.DATE),
            "${TextBasedSmsColumns.TYPE} = ${TextBasedSmsColumns.MESSAGE_TYPE_INBOX} AND ${TextBasedSmsColumns.DATE} < ?",
            arrayOf("$oldest"),
        ) { cursor ->
            val address = cursor.getString(1).orEmpty()
            if (cursor.getLong(0) in starred || parseSender(address) is Sender.Phone) return@queryList null
            val date = cursor.getLong(3)
            val expired = when (categorize(address, cursor.getString(2).orEmpty(), fromContact = false)) {
                MessageCategory.OneTimeCode -> options.deleteCodesAfterHours > 0 && date < codesBefore
                MessageCategory.Promotion -> options.deleteOffersAfterDays > 0 && date < offersBefore
                else -> false
            }
            (cursor.getLong(0) to address).takeIf { expired }
        }.filterNotNull().filterNot { (_, address) -> callers.lookup(address).contactId != null }.map { it.first }
        doomed.chunked(MAX_SQL_ARGS).forEach { chunk ->
            context.contentResolver.delete(Sms.CONTENT_URI, "${Sms._ID} IN (${chunk.joinToString(",")})", null)
        }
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
        const val HOUR_MILLIS = 60 * 60 * 1000L
        const val DAY_MILLIS = 24 * HOUR_MILLIS
        const val MAX_SQL_ARGS = 500
    }
}
