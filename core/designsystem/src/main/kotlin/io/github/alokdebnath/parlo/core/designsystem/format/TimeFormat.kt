package io.github.alokdebnath.parlo.core.designsystem.format

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.designsystem.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

/** "Today", "Yesterday", a weekday for the past week, then day and month, then the full date. */
@Composable
fun rememberDayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    val locale = LocalConfiguration.current.locales[0]
    val weekday = remember(locale) { DateTimeFormatter.ofPattern("EEEE", locale) }
    val dayMonth = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale)
    }
    val full = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    return when {
        day == today -> stringResource(R.string.core_designsystem_today)
        day == today.minusDays(1) -> stringResource(R.string.core_designsystem_yesterday)
        day.isAfter(today.minusDays(7)) -> day.format(weekday)
        day.year == today.year -> day.format(dayMonth)
        else -> day.format(full)
    }
}

/** The time of day, in the user's 12- or 24-hour format. */
@Composable
fun rememberTimeOfDay(millis: Long): String {
    val context = LocalContext.current
    val format = remember(context, LocalConfiguration.current) { DateFormat.getTimeFormat(context) }
    return remember(format, millis) { format.format(Date(millis)) }
}

/** The date and the time of day, in the user's formats. */
@Composable
fun rememberDateAndTime(millis: Long): String {
    val context = LocalContext.current
    val date = Date(millis)
    return DateFormat.getMediumDateFormat(context).format(date) + "  " + DateFormat.getTimeFormat(context).format(date)
}

/** "05:09" under an hour, "1:05:09" from an hour on: a running or finished call's clock. */
fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", m, s)
    }
}

/** A length of time in words for the user's language: "1h 5m 9s". */
@Composable
fun rememberDuration(seconds: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(seconds, locale) {
        val parts = buildList {
            if (seconds >= 3600) add(Measure(seconds / 3600, MeasureUnit.HOUR))
            if (seconds >= 60) add(Measure((seconds % 3600) / 60, MeasureUnit.MINUTE))
            add(Measure(seconds % 60, MeasureUnit.SECOND))
        }
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.NARROW).formatMeasures(*parts.toTypedArray())
    }
}
