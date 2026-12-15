package io.github.alokdebnath.parlo.core.messaging

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.MessageReminderEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A reminder set from a message: a bill to pay, a pack to recharge. */
data class MessageReminder(
    val id: Long,
    val threadId: Long,
    val title: String,
    val detail: String,
    val remindAtMillis: Long,
)

/** Reminders set from messages; each rings as a notification at its time, even after a restart. */
@Singleton
class MessageReminders @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val dao: MessagingDao,
    private val notifier: MessageNotifier,
) {
    fun observe(): Flow<List<MessageReminder>> = dao.observeReminders().map { rows -> rows.map { it.toModel() } }

    suspend fun add(threadId: Long, title: String, detail: String, remindAtMillis: Long): Long {
        val id = dao.insertReminder(
            MessageReminderEntity(threadId = threadId, title = title, detail = detail, remindAtMillis = remindAtMillis),
        )
        arm(id, remindAtMillis)
        return id
    }

    suspend fun remove(id: Long) {
        alarms()?.cancel(alarm(id))
        dao.deleteReminder(id)
    }

    /** The reminder's time came: show it, once. */
    suspend fun fire(id: Long) {
        val reminder = dao.reminder(id)?.toModel() ?: return
        // With notifications off it waits: the next start, or the next alarm, brings it.
        if (!notifier.canShowNotifications()) return
        if (dao.deleteReminder(id) == 1) notifier.notifyReminder(reminder)
    }

    /** Whether a reminder for [threadId] is already set for [at]. */
    suspend fun exists(threadId: Long, at: Long): Boolean =
        dao.reminders().any { it.threadId == threadId && it.remindAtMillis == at }

    /** Alarms don't survive a restart: sets them again, and shows any whose time passed meanwhile. */
    suspend fun rearm() {
        val now = System.currentTimeMillis()
        dao.reminders().forEach { if (it.remindAtMillis <= now) fire(it.id) else arm(it.id, it.remindAtMillis) }
    }

    private fun arm(id: Long, at: Long) {
        val alarms = alarms() ?: return
        // A reminder needn't be to the minute: an inexact alarm is fine and needs no permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(id))
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(id))
        }
    }

    private fun alarms() = context.getSystemService<AlarmManager>()

    private fun alarm(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(
            context,
            ReminderReceiver::class.java,
        ).setAction(ReminderReceiver.ACTION_REMIND).putExtra(ReminderReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun MessageReminderEntity.toModel() = MessageReminder(id, threadId, title, detail, remindAtMillis)
}
