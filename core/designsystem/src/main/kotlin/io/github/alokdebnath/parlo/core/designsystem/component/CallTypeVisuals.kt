package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallType

/** The glyph for a kind of call, so the call log, search and recordings draw it alike. */
val CallType.icon: ImageVector
    get() = when (this) {
        CallType.Incoming -> CallArrows.incoming
        CallType.Outgoing -> CallArrows.outgoing
        CallType.Missed -> CallArrows.missed
        CallType.Rejected -> Icons.Filled.CallEnd
        CallType.Blocked -> Icons.Filled.Block
        CallType.Voicemail -> Icons.Filled.Voicemail
        CallType.AnsweredElsewhere -> Icons.Filled.PhoneForwarded
    }

/** The glyph for a recorded call's direction: the same arrows as the call log. */
val CallDirection.icon: ImageVector
    get() = when (this) {
        CallDirection.Incoming -> CallArrows.incoming
        CallDirection.Outgoing -> CallArrows.outgoing
    }

/** "Incoming", "Missed"…: the short name of a kind of call. */
@Composable
fun CallType.label(): String = stringResource(
    when (this) {
        CallType.Incoming -> R.string.core_designsystem_type_incoming
        CallType.Outgoing -> R.string.core_designsystem_type_outgoing
        CallType.Missed -> R.string.core_designsystem_type_missed
        CallType.Rejected -> R.string.core_designsystem_type_rejected
        CallType.Blocked -> R.string.core_designsystem_type_blocked
        CallType.Voicemail -> R.string.core_designsystem_type_voicemail
        CallType.AnsweredElsewhere -> R.string.core_designsystem_type_elsewhere
    },
)

/** "Outgoing call", "Missed call"…: the full name of a kind of call. */
@Composable
fun CallType.callKind(): String = stringResource(
    when (this) {
        CallType.Incoming -> R.string.core_designsystem_kind_incoming
        CallType.Outgoing -> R.string.core_designsystem_kind_outgoing
        CallType.Missed -> R.string.core_designsystem_kind_missed
        CallType.Rejected -> R.string.core_designsystem_kind_rejected
        CallType.Blocked -> R.string.core_designsystem_kind_blocked
        CallType.Voicemail -> R.string.core_designsystem_kind_voicemail
        CallType.AnsweredElsewhere -> R.string.core_designsystem_kind_elsewhere
    },
)

/** "Incoming call" or "Outgoing call", for a recorded call. */
@Composable
fun CallDirection.callKind(): String = when (this) {
    CallDirection.Incoming -> CallType.Incoming.callKind()
    CallDirection.Outgoing -> CallType.Outgoing.callKind()
}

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
