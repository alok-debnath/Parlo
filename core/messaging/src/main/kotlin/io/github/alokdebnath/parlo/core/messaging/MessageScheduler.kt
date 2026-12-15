package io.github.alokdebnath.parlo.core.messaging

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.ScheduledMessageEntity
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A message set to go at a later time. */
data class ScheduledMessage(
    val id: Long,
    val threadId: Long,
    val addresses: List<String>,
    val text: String,
    val attachments: List<Uri>,
    val subscriptionId: Int?,
    val sendAtMillis: Long,
)

/**
 * Sends messages at a chosen time. Each waits in Parlo's database with an alarm set for it; the
 * alarm is exact when Android allows it, otherwise it may be a few minutes late while the phone
 * sleeps. Attachments are copied into Parlo's own storage, as the picker's permission to read
 * them lapses.
 */
@Singleton
class MessageScheduler @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val dao: MessagingDao,
    private val sending: MessageSending,
    private val messages: MessagesRepository,
    private val notifier: MessageNotifier,
) {
    fun observe(): Flow<List<ScheduledMessage>> = dao.observeScheduled().map { rows -> rows.map { it.toModel() } }

    suspend fun schedule(
        threadId: Long,
        addresses: List<String>,
        text: String,
        attachments: List<Uri>,
        subscriptionId: Int?,
        sendAtMillis: Long,
    ): Long = withContext(Dispatchers.IO) {
        val kept = attachments.mapIndexedNotNull { index, uri -> keep(uri, "${System.nanoTime()}-$index") }
        val id = dao.insertScheduled(
            ScheduledMessageEntity(
                threadId = threadId,
                addresses = addresses.joinToString(ScheduledMessageEntity.SEPARATOR),
                text = text,
                attachments = kept.joinToString(ScheduledMessageEntity.SEPARATOR),
                subscriptionId = subscriptionId,
                sendAtMillis = sendAtMillis,
            ),
        )
        arm(id, sendAtMillis)
        id
    }

    /** Drops a scheduled message without sending it. */
    suspend fun cancel(id: Long) {
        val message = dao.scheduled(id) ?: return
        alarms()?.cancel(alarm(id))
        if (dao.deleteScheduled(id) == 1) forgetFiles(message)
    }

    /**
     * Sends a scheduled message now (its time came, or the user asked). Taking the row out first
     * claims it, so an alarm and a restart racing for the same message send it once. A message
     * that can't go comes back as the conversation's draft, with a notification saying so.
     */
    suspend fun sendNow(id: Long) {
        val message = dao.scheduled(id)?.toModel() ?: return
        if (dao.deleteScheduled(id) == 0) return
        alarms()?.cancel(alarm(id))
        try {
            sending.send(message.threadId, message.addresses, message.text, message.attachments, message.subscriptionId)
        } catch (e: Exception) {
            Log.w(TAG, "A scheduled message could not be sent", e)
            if (message.text.isNotBlank() && messages.draft(message.threadId).isNullOrBlank()) {
                messages.saveDraft(message.threadId, message.text)
            }
            notifier.notifyScheduledFailed(message.threadId)
        } finally {
            message.attachments.forEach { uri -> uri.path?.let { File(it).delete() } }
        }
    }

    /** Sets every alarm again: alarms don't survive a restart. One whose time passed is sent now. */
    suspend fun rearm() {
        val now = System.currentTimeMillis()
        dao.scheduled().forEach { if (it.sendAtMillis <= now) sendNow(it.id) else arm(it.id, it.sendAtMillis) }
    }

    private fun arm(id: Long, at: Long) {
        val alarms = alarms() ?: return
        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        try {
            if (canBeExact) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(id))
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(id))
            }
        } catch (e: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(id))
            Log.w(TAG, "Exact alarm refused; the message may go a little late", e)
        }
    }

    private fun alarms() = context.getSystemService<AlarmManager>()

    private fun alarm(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, ScheduledSendReceiver::class.java)
            .setAction(ScheduledSendReceiver.ACTION_SEND)
            .putExtra(ScheduledSendReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** A private copy of an attachment, readable later; null if it can't be read now. */
    private fun keep(uri: Uri, name: String): String? = runCatching {
        val folder = File(context.filesDir, "scheduled").apply { mkdirs() }
        val file = File(folder, name)
        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use(input::copyTo) }
            ?: return null
        file.toUri().toString()
    }.getOrNull()

    private fun forgetFiles(message: ScheduledMessageEntity) {
        message.attachments.split(ScheduledMessageEntity.SEPARATOR).filter { it.isNotBlank() }
            .forEach { it.toUri().path?.let { path -> File(path).delete() } }
    }

    private fun ScheduledMessageEntity.toModel() = ScheduledMessage(
        id = id,
        threadId = threadId,
        addresses = addresses.split(ScheduledMessageEntity.SEPARATOR).filter { it.isNotBlank() },
        text = text,
        attachments = attachments.split(ScheduledMessageEntity.SEPARATOR).filter { it.isNotBlank() }.map { it.toUri() },
        subscriptionId = subscriptionId,
        sendAtMillis = sendAtMillis,
    )

    private companion object {
        const val TAG = "MessageScheduler"
    }
}
