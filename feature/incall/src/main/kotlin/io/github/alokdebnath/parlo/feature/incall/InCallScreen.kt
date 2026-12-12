package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall

private val DeclineRed = Color(0xFFD32F2F)
private val AnswerGreen = Color(0xFF2E7D32)

@Composable
internal fun InCallScreen(viewModel: InCallViewModel = hiltViewModel()) {
    val calls by viewModel.calls.collectAsStateWithLifecycle()
    val call = calls.lastOrNull() ?: return
    InCallContent(
        call = call,
        onAnswer = { viewModel.answer(call) },
        onReject = { viewModel.reject(call) },
        onHangUp = { viewModel.hangUp(call) },
    )
}

@Composable
private fun InCallContent(call: OngoingCall, onAnswer: () -> Unit, onReject: () -> Unit, onHangUp: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = call.number.ifEmpty { stringResource(R.string.feature_incall_unknown_number) },
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    text = stringResource(call.state.label()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (call.state == CallState.Ringing) {
                    CallButton(DeclineRed, Icons.Filled.CallEnd, R.string.feature_incall_decline, onReject)
                    CallButton(AnswerGreen, Icons.Filled.Call, R.string.feature_incall_answer, onAnswer)
                } else {
                    CallButton(DeclineRed, Icons.Filled.CallEnd, R.string.feature_incall_hang_up, onHangUp)
                }
            }
        }
    }
}

@Composable
private fun CallButton(
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(72.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White),
    ) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

private fun CallState.label(): Int = when (this) {
    CallState.Ringing -> R.string.feature_incall_state_ringing
    CallState.Dialing -> R.string.feature_incall_state_dialing
    CallState.Connecting -> R.string.feature_incall_state_connecting
    CallState.Active -> R.string.feature_incall_state_active
    CallState.Holding -> R.string.feature_incall_state_holding
    CallState.Disconnecting, CallState.Disconnected -> R.string.feature_incall_state_ended
}

@Preview
@Composable
private fun IncomingPreview() {
    ParloTheme(dynamicColor = false) {
        InCallContent(
            call = OngoingCall("1", "+91 98765 43210", CallState.Ringing, CallDirection.Incoming),
            onAnswer = {},
            onReject = {},
            onHangUp = {},
        )
    }
}
