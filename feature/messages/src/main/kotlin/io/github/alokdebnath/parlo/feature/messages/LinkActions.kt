package io.github.alokdebnath.parlo.feature.messages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.net.toUri
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * Opens what a tapped link in a message stands for: a web page, a new email, the dialer with the
 * number filled in (nothing is called until the user presses call), or the calendar with a new event
 * at the date. [note] is the message, which becomes the event's title and description.
 */
internal fun openLink(context: Context, target: LinkTarget, note: String) {
    val intent = when (target) {
        is LinkTarget.Web -> Intent(Intent.ACTION_VIEW, target.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        is LinkTarget.Email -> Intent(Intent.ACTION_SENDTO, "mailto:${target.address}".toUri())
        is LinkTarget.Phone -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", target.number, null))
        is LinkTarget.Date -> calendarEvent(target, note)
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No app handles this kind of link.
    }
}

private fun calendarEvent(date: LinkTarget.Date, note: String): Intent {
    // An all-day event is dated in UTC, whatever the phone's zone; a timed one in the phone's.
    val begin = if (date.allDay) {
        date.start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    } else {
        date.start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val length = if (date.allDay) TimeUnit.DAYS.toMillis(1) else TimeUnit.HOURS.toMillis(1)
    return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + length)
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, date.allDay)
        .putExtra(CalendarContract.Events.TITLE, note.lineSequence().first().take(TITLE_LENGTH))
        .putExtra(CalendarContract.Events.DESCRIPTION, note)
}

private const val TITLE_LENGTH = 80
