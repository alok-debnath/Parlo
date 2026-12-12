package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.DisconnectReason
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import java.util.Locale
import kotlinx.coroutines.delay

/** The caller's name, or their number, or why there is no number. */
@Composable
internal fun callTitle(call: OngoingCall, caller: CallerInfo, conferenceSize: Int = 0): String = when {
    call.isConference -> stringResource(R.string.feature_incall_conference)
    caller.name != null -> caller.name!!
    call.presentation == NumberPresentation.Restricted -> stringResource(R.string.feature_incall_private_number)
    call.presentation == NumberPresentation.Payphone -> stringResource(R.string.feature_incall_payphone)
    call.number.isNotEmpty() -> call.number
    else -> stringResource(R.string.feature_incall_unknown_number)
}

/** The line under the name: number and its label when the caller is a contact. */
@Composable
internal fun callSubtitle(call: OngoingCall, caller: CallerInfo, conferenceSize: Int = 0): String? = when {
    call.isConference -> pluralStringResource(R.plurals.feature_incall_conference_count, conferenceSize, conferenceSize)
    caller.name != null -> listOfNotNull(caller.numberLabel, call.number).joinToString("  ")
    else -> null
}

/** What the call is doing right now: a running timer once connected. */
@Composable
internal fun callStatus(call: OngoingCall): String = when (call.state) {
    CallState.Ringing -> stringResource(R.string.feature_incall_state_ringing)

    CallState.Dialing -> stringResource(R.string.feature_incall_state_dialing)

    CallState.Connecting -> stringResource(R.string.feature_incall_state_connecting)

    CallState.SelectingAccount -> stringResource(R.string.feature_incall_state_selecting_account)

    CallState.Holding -> stringResource(R.string.feature_incall_state_holding)

    CallState.Active -> call.connectedAtMillis?.let { rememberElapsed(it) } ?: ""

    CallState.Disconnecting, CallState.Disconnected -> when (call.disconnectReason) {
        DisconnectReason.Busy -> stringResource(R.string.feature_incall_state_busy)
        DisconnectReason.Error -> stringResource(R.string.feature_incall_state_failed)
        else -> stringResource(R.string.feature_incall_state_ended)
    }
}

@Composable
internal fun rememberElapsed(sinceMillis: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sinceMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000 - now % 1_000)
        }
    }
    return formatElapsed(((now - sinceMillis) / 1_000).coerceAtLeast(0))
}

internal fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", m, s)
    }
}
