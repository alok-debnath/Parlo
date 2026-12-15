package io.github.alokdebnath.parlo.feature.messages

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDateAndTime
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.messaging.ScheduledMessage
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** A time a message can be scheduled for, offered as a one-tap choice. */
internal data class ScheduleChoice(val label: Int, val at: LocalDateTime)

/**
 * The quick choices from [now]: in an hour, this evening (while it is still ahead), tomorrow
 * morning, and next Monday morning.
 */
internal fun scheduleChoices(now: LocalDateTime): List<ScheduleChoice> = buildList {
    add(ScheduleChoice(R.string.feature_messages_schedule_hour, now.plusHours(1).withSecond(0).withNano(0)))
    val evening = now.toLocalDate().atTime(EVENING_HOUR, 0)
    if (evening.isAfter(
            now.plusMinutes(MIN_LEAD_MINUTES),
        )
    ) {
        add(ScheduleChoice(R.string.feature_messages_schedule_evening, evening))
    }
    add(
        ScheduleChoice(
            R.string.feature_messages_schedule_tomorrow,
            now.toLocalDate().plusDays(1).atTime(MORNING_HOUR, 0),
        ),
    )
    val monday = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(MORNING_HOUR, 0)
    if (monday.toLocalDate() !=
        now.toLocalDate().plusDays(1)
    ) {
        add(ScheduleChoice(R.string.feature_messages_schedule_monday, monday))
    }
}

internal fun LocalDateTime.toMillis(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Long-press on Send: when the message should go. */
@Composable
internal fun ScheduleSheet(onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val context = LocalContext.current
    val choices = remember { scheduleChoices(LocalDateTime.now()) }
    ParloSheet(onDismiss = onDismiss) { close ->
        Text(
            stringResource(R.string.feature_messages_schedule_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        choices.forEach { choice ->
            ParloRow(
                title = stringResource(choice.label),
                value = rememberDateAndTime(choice.at.toMillis()),
                leading = { Icon(ParloIcons.ClockCircle, contentDescription = null) },
                onClick = { close { onPick(choice.at.toMillis()) } },
            )
        }
        RowDivider()
        ParloRow(
            title = stringResource(R.string.feature_messages_schedule_pick),
            leading = { Icon(ParloIcons.Calendar, contentDescription = null) },
            onClick = {
                close {
                    val now = LocalDateTime.now()
                    DatePickerDialog(context, { _, year, month, day ->
                        TimePickerDialog(context, { _, hour, minute ->
                            val at = LocalDateTime.of(year, month + 1, day, hour, minute)
                            // A time already past sends as soon as it can.
                            onPick(at.toMillis().coerceAtLeast(System.currentTimeMillis()))
                        }, now.hour, now.minute, DateFormat.is24HourFormat(context)).show()
                    }, now.year, now.monthValue - 1, now.dayOfMonth).apply {
                        datePicker.minDate = System.currentTimeMillis()
                    }.show()
                }
            },
        )
    }
}

/** A message waiting for its time, shown at the end of the chat; tapping it offers Send now and Delete. */
@Composable
internal fun ScheduledBubble(message: ScheduledMessage, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = if (message.held) {
        stringResource(R.string.feature_messages_held)
    } else {
        stringResource(R.string.feature_messages_scheduled_for, rememberDateAndTime(message.sendAtMillis))
    }
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.End) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.colorOf(Backdrop.Highlight))
                .pressable(onClick = onClick, role = null, pressedScale = 0.97f)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (message.text.isNotEmpty()) {
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (message.attachments.isNotEmpty()) {
                Text(
                    stringResource(R.string.feature_messages_attachment),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                ParloIcons.ClockCircle,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Send now or delete a scheduled message. */
@Composable
internal fun ScheduledOptionsSheet(onDismiss: () -> Unit, onSendNow: () -> Unit, onDelete: () -> Unit) {
    ParloSheet(onDismiss = onDismiss) { close ->
        ParloRow(
            title = stringResource(R.string.feature_messages_send_now),
            leading = { Icon(ParloIcons.PaperPlaneRightFill, contentDescription = null) },
            onClick = { close(onSendNow) },
        )
        ParloRow(
            title = stringResource(R.string.feature_messages_delete),
            titleColor = MaterialTheme.colorScheme.error,
            leading = { Icon(ParloIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { close(onDelete) },
        )
    }
}

private const val EVENING_HOUR = 21
private const val MORNING_HOUR = 9
private const val MIN_LEAD_MINUTES = 30L
