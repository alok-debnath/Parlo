package io.github.alokdebnath.parlo.feature.recents

import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

internal val CallType.icon: ImageVector
    get() = when (this) {
        CallType.Incoming -> CallArrows.incoming
        CallType.Outgoing -> CallArrows.outgoing
        CallType.Missed -> CallArrows.missed
        CallType.Rejected -> Icons.Filled.CallEnd
        CallType.Blocked -> Icons.Filled.Block
        CallType.Voicemail -> Icons.Filled.Voicemail
        CallType.AnsweredElsewhere -> Icons.Filled.PhoneForwarded
    }

@Composable
internal fun CallType.label(): String = stringResource(
    when (this) {
        CallType.Incoming -> R.string.feature_recents_type_incoming
        CallType.Outgoing -> R.string.feature_recents_type_outgoing
        CallType.Missed -> R.string.feature_recents_type_missed
        CallType.Rejected -> R.string.feature_recents_type_rejected
        CallType.Blocked -> R.string.feature_recents_type_blocked
        CallType.Voicemail -> R.string.feature_recents_type_voicemail
        CallType.AnsweredElsewhere -> R.string.feature_recents_type_elsewhere
    },
)

/** The contact name, or the number, or why there is none. */
@Composable
internal fun CallLogEntry.displayName(resolvedName: String?): String = when {
    resolvedName != null -> resolvedName
    cachedName != null -> cachedName!!
    presentation == NumberPresentation.Restricted -> stringResource(R.string.feature_recents_private)
    presentation == NumberPresentation.Payphone -> stringResource(R.string.feature_recents_payphone)
    number.isNotEmpty() -> number
    else -> stringResource(R.string.feature_recents_unknown)
}

@Composable
internal fun dayLabel(day: LocalDate): String {
    val today = remember { LocalDate.now() }
    val locale = LocalConfiguration.current.locales[0]
    val weekday = remember(locale) { DateTimeFormatter.ofPattern("EEEE", locale) }
    val dayMonth = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale)
    }
    val full = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    return when {
        day == today -> stringResource(R.string.feature_recents_today)
        day == today.minusDays(1) -> stringResource(R.string.feature_recents_yesterday)
        day.isAfter(today.minusDays(7)) -> day.format(weekday)
        day.year == today.year -> day.format(dayMonth)
        else -> day.format(full)
    }
}

/** The time of day, in the user's 12- or 24-hour format. */
@Composable
internal fun timeOfDay(millis: Long): String {
    val context = LocalContext.current
    val format = remember(context, LocalConfiguration.current) { DateFormat.getTimeFormat(context) }
    return remember(format, millis) { format.format(Date(millis)) }
}

@Composable
internal fun dateAndTime(millis: Long): String {
    val context = LocalContext.current
    val date = Date(millis)
    return DateFormat.getMediumDateFormat(context).format(date) + "  " + DateFormat.getTimeFormat(context).format(date)
}

internal fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return when {
        h > 0 -> "${h}h ${m}m ${s}s"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}

/** "Outgoing call", "Missed call"…, for an expanded call. */
@Composable
internal fun CallType.callKind(): String = stringResource(
    when (this) {
        CallType.Incoming -> R.string.feature_recents_kind_incoming
        CallType.Outgoing -> R.string.feature_recents_kind_outgoing
        CallType.Missed -> R.string.feature_recents_kind_missed
        CallType.Rejected -> R.string.feature_recents_kind_rejected
        CallType.Blocked -> R.string.feature_recents_kind_blocked
        CallType.Voicemail -> R.string.feature_recents_kind_voicemail
        CallType.AnsweredElsewhere -> R.string.feature_recents_kind_elsewhere
    },
)

/**
 * The call-direction arrows, drawn as strokes a little bolder than Material's so they read at
 * a glance, as One UI's do. Incoming points down-left, outgoing up-right, missed is the
 * bounced arrow.
 */
private object CallArrows {
    private fun arrow(name: String, vararg lines: List<Pair<Float, Float>>): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = true).apply {
            lines.forEach { points ->
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2.4f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    moveTo(points.first().first, points.first().second)
                    points.drop(1).forEach { (x, y) -> lineTo(x, y) }
                }
            }
        }.build()

    val incoming = arrow(
        "incoming",
        listOf(18f to 6f, 6.5f to 17.5f),
        listOf(6.5f to 9.5f, 6.5f to 17.5f, 14.5f to 17.5f),
    )
    val outgoing = arrow(
        "outgoing",
        listOf(6f to 18f, 17.5f to 6.5f),
        listOf(9.5f to 6.5f, 17.5f to 6.5f, 17.5f to 14.5f),
    )
    val missed = arrow(
        "missed",
        listOf(20f to 8f, 12.5f to 15.5f, 5.5f to 8.5f),
        listOf(5.5f to 13.5f, 5.5f to 8.5f, 10.5f to 8.5f),
    )
}
