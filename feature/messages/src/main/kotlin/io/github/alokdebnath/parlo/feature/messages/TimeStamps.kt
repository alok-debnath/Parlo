package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.runtime.Composable
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDayLabel
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The time for a message from today, otherwise its day ("Yesterday", a weekday, a date). */
@Composable
internal fun rememberShortStamp(millis: Long): String {
    val day = millis.toLocalDate()
    return if (day == LocalDate.now()) rememberTimeOfDay(millis) else rememberDayLabel(day)
}

internal fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
