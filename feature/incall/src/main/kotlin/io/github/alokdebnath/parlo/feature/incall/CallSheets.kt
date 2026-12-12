package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount

/** The call screen's sheet: the shared [ParloSheet] on an opaque container (the screen's own are see-through). */
@Composable
private fun CallSheet(
    onDismiss: () -> Unit,
    onHidden: () -> Unit = onDismiss,
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    ParloSheet(
        onDismiss = onDismiss,
        onHidden = onHidden,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        content = content,
    )
}

@Composable
internal fun AudioRouteSheet(audio: CallAudio, onSelect: (AudioRoute) -> Unit, onDismiss: () -> Unit) {
    CallSheet(onDismiss) { close ->
        SectionHeader(stringResource(R.string.feature_incall_audio_title))
        audio.available.forEach { route ->
            val (icon, label) = route.iconAndLabel()
            ParloRow(
                title = label,
                onClick = { close { onSelect(route) } },
                leading = { Icon(icon, contentDescription = null) },
                trailing = {
                    if (route == audio.route) Icon(Icons.Filled.Check, contentDescription = null)
                },
            )
        }
        SheetBottomInset()
    }
}

@Composable
private fun SheetBottomInset() {
    Spacer(Modifier.navigationBarsPadding().height(16.dp))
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

@Composable
internal fun QuickDeclineSheet(messages: List<String>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val custom = rememberTextFieldState()
    CallSheet(onDismiss) { close ->
        SectionHeader(stringResource(R.string.feature_incall_decline_with_message))
        messages.forEach { message ->
            ParloRow(title = message, onClick = { close { onSend(message) } })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ParloTextField(
                state = custom,
                hint = stringResource(R.string.feature_incall_write_message),
                clearDescription = stringResource(R.string.feature_incall_clear),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                onKeyboardAction = {
                    val text = custom.text.toString()
                    if (text.isNotBlank()) close { onSend(text) }
                },
            )
            ParloIconButton(
                icon = Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.feature_incall_send),
                onClick = { close { onSend(custom.text.toString()) } },
                enabled = custom.text.isNotBlank(),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun AccountSheet(
    accounts: List<PhoneAccount>,
    onSelect: (PhoneAccount, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var remember by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    // Dismissing without choosing hangs up; choosing a SIM must not, so it only hides the sheet.
    CallSheet(onDismiss, onHidden = {}) { close ->
        SectionHeader(stringResource(R.string.feature_incall_choose_sim))
        accounts.forEach { account ->
            ParloRow(
                title = account.label,
                subtitle = account.simSlot?.let { stringResource(R.string.feature_incall_sim_slot, it + 1) },
                onClick = { close { onSelect(account, remember) } },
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
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = remember,
                    interactionSource = null,
                    indication = null,
                    role = Role.Checkbox,
                    onValueChange = {
                        haptics.toggle(it)
                        remember = it
                    },
                )
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = remember, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {})
            Text(stringResource(R.string.feature_incall_remember_sim))
        }
    }
}

/**
 * The people in a conference. It stays open while you split people off, and slides away by
 * itself once the conference is gone ([conferenceActive] false).
 */
@Composable
internal fun ConferenceSheet(
    children: List<OngoingCall>,
    callerOf: (OngoingCall) -> CallerInfo,
    conferenceActive: Boolean,
    onSeparate: (OngoingCall) -> Unit,
    onRemove: (OngoingCall) -> Unit,
    onDismiss: () -> Unit,
) {
    CallSheet(onDismiss) { close ->
        LaunchedEffect(conferenceActive) { if (!conferenceActive) close {} }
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
                            ParloButton(
                                text = stringResource(R.string.feature_incall_private),
                                onClick = { onSeparate(child) },
                                style = ButtonStyle.Tonal,
                                contentPadding = ChipPadding,
                            )
                        }
                        if (CallCapability.DisconnectFromConference in child.capabilities) {
                            ParloButton(
                                text = stringResource(R.string.feature_incall_remove),
                                onClick = { onRemove(child) },
                                style = ButtonStyle.Tonal,
                                contentPadding = ChipPadding,
                            )
                        }
                    }
                },
            )
        }
        SheetBottomInset()
    }
}

private val ChipPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@Composable
internal fun PostDialDialog(digits: String?, onAnswer: (Boolean) -> Unit) {
    // The digits stay on show while the dialog slides away after an answer.
    val shown = rememberLastNonNull(digits)
    ParloDialog(
        visible = digits != null,
        // Visibility follows the call's wait state, so hiding needs nothing; No is an answer.
        onDismiss = {},
        onCancel = { onAnswer(false) },
        confirmLabel = stringResource(R.string.feature_incall_post_dial_yes),
        onConfirm = { onAnswer(true) },
        dismissLabel = stringResource(R.string.feature_incall_post_dial_no),
        title = stringResource(R.string.feature_incall_post_dial_title),
    ) {
        Text(
            shown.orEmpty(),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}
