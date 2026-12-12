package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioRouteSheet(audio: CallAudio, onSelect: (AudioRoute) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SectionHeader(stringResource(R.string.feature_incall_audio_title))
        audio.available.forEach { route ->
            val (icon, label) = route.iconAndLabel()
            ParloRow(
                title = label,
                onClick = {
                    onSelect(route)
                    onDismiss()
                },
                leading = { Icon(icon, contentDescription = null) },
                trailing = {
                    if (route == audio.route) Icon(Icons.Filled.Check, contentDescription = null)
                },
            )
        }
        Row(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {}
    }
}

@Composable
internal fun AudioRoute.iconAndLabel(): Pair<ImageVector, String> = when (this) {
    AudioRoute.Earpiece -> Icons.Filled.PhoneAndroid to stringResource(R.string.feature_incall_route_earpiece)

    AudioRoute.Speaker -> Icons.AutoMirrored.Filled.VolumeUp to stringResource(R.string.feature_incall_route_speaker)

    AudioRoute.WiredHeadset -> Icons.Filled.Headset to stringResource(R.string.feature_incall_route_wired)

    AudioRoute.Streaming -> Icons.Filled.Cast to stringResource(R.string.feature_incall_route_streaming)

    is AudioRoute.Bluetooth ->
        Icons.Filled.Bluetooth to
            (name ?: stringResource(R.string.feature_incall_route_bluetooth))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickDeclineSheet(messages: List<String>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SectionHeader(stringResource(R.string.feature_incall_decline_with_message))
        messages.forEach { message ->
            ParloRow(title = message, onClick = { onSend(message) })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = custom,
                onValueChange = { custom = it },
                placeholder = { Text(stringResource(R.string.feature_incall_write_message)) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
            )
            IconButton(onClick = { onSend(custom) }, enabled = custom.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.feature_incall_send))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountSheet(
    accounts: List<PhoneAccount>,
    onSelect: (PhoneAccount, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var remember by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SectionHeader(stringResource(R.string.feature_incall_choose_sim))
        accounts.forEach { account ->
            ParloRow(
                title = account.label,
                subtitle = account.simSlot?.let { stringResource(R.string.feature_incall_sim_slot, it + 1) },
                onClick = { onSelect(account, remember) },
                leading = {
                    Icon(
                        Icons.Filled.SimCard,
                        contentDescription = null,
                        tint = account.color?.let(::Color) ?: MaterialTheme.colorScheme.onSurface,
                    )
                },
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 8.dp).navigationBarsPadding().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = remember, onCheckedChange = { remember = it })
            Text(stringResource(R.string.feature_incall_remember_sim))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConferenceSheet(
    children: List<OngoingCall>,
    callerOf: (OngoingCall) -> CallerInfo,
    onSeparate: (OngoingCall) -> Unit,
    onRemove: (OngoingCall) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SectionHeader(stringResource(R.string.feature_incall_conference_title))
        children.forEach { child ->
            val caller = callerOf(child)
            ParloRow(
                title = callTitle(child, caller),
                subtitle = callSubtitle(child, caller),
                leading = { Avatar(name = caller.name, photoUri = caller.photoUri) },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (CallCapability.SeparateFromConference in child.capabilities) {
                            OutlinedButton(onClick = { onSeparate(child) }) {
                                Text(stringResource(R.string.feature_incall_private))
                            }
                        }
                        if (CallCapability.DisconnectFromConference in child.capabilities) {
                            OutlinedButton(onClick = { onRemove(child) }) {
                                Text(stringResource(R.string.feature_incall_remove))
                            }
                        }
                    }
                },
            )
        }
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {}
    }
}

@Composable
internal fun PostDialDialog(digits: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text(stringResource(R.string.feature_incall_post_dial_title)) },
        text = { Text(digits, style = MaterialTheme.typography.headlineSmall) },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.feature_incall_post_dial_yes)) }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.feature_incall_post_dial_no)) }
        },
    )
}
