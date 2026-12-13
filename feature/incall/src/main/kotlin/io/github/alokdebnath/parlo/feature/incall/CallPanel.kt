package io.github.alokdebnath.parlo.feature.incall

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall

/** What the ⋮ menu lists: everything that isn't one of the six buttons. */
@Composable
internal fun callMenuEntries(
    call: OngoingCall,
    held: OngoingCall?,
    state: InCallUiState,
    onShowConference: () -> Unit,
    viewModel: InCallViewModel,
): List<MenuEntry> {
    val context = LocalContext.current
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val holding = call.state == CallState.Holding
    val recording = state.recordingCallId == call.id
    val contactId = state.caller(call).contactId
    val canRecord = state.canRecord
    val resources = LocalResources.current
    val showConference by rememberUpdatedState(onShowConference)
    // Rebuilt only when what it shows changes, not on every timer tick.
    val keys = arrayOf(call.id, call.state, call.capabilities, call.number, call.isConference, held?.id)
    return remember(*keys, canRecord, recording, contactId, resources) {
        buildList {
            if (canRecord) {
                add(
                    MenuEntry(
                        resources.getString(
                            if (recording) {
                                R.string.feature_incall_stop_recording_call
                            } else {
                                R.string.feature_incall_record_call
                            },
                        ),
                    ) { viewModel.toggleRecording(call) },
                )
            }
            if (canHold) {
                add(
                    MenuEntry(
                        resources.getString(
                            if (holding) R.string.feature_incall_resume_call else R.string.feature_incall_hold_call,
                        ),
                    ) { viewModel.toggleHold(call) },
                )
            }
            if (held != null) {
                add(MenuEntry(resources.getString(R.string.feature_incall_swap), onClick = viewModel::swap))
            }
            if (call.isConference) {
                val manage = resources.getString(R.string.feature_incall_manage)
                add(MenuEntry(manage, onClick = { showConference() }))
            }
            contactId?.let { contactId ->
                add(
                    MenuEntry(resources.getString(R.string.feature_incall_view_contact)) {
                        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                )
            }
            if (call.number.isNotEmpty() && !call.isConference) {
                add(
                    MenuEntry(resources.getString(R.string.feature_incall_send_message)) {
                        val uri = Uri.fromParts("smsto", call.number, null)
                        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, uri)) }
                    },
                )
            }
        }
    }
}

/** The ⋮ button at the top right; its menu is anchored lower, under the caller's name. */
@Composable
internal fun CallMenuButton(visible: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()),
    ) {
        ParloIconButton(
            icon = ParloIcons.DotsThreeVertical,
            contentDescription = stringResource(R.string.feature_incall_more),
            onClick = {
                haptics.tap()
                onClick()
            },
        )
    }
}

/**
 * One UI's call-screen button: an outlined icon in a subtle circle with a small label. A toggle
 * that is on gets a strong filled circle instead, which fades in.
 */
@Composable
private fun CallControl(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    enabled: Boolean = true,
    stateDescription: String? = null,
    glass: Boolean = LocalGlassControls.current,
) {
    val haptics = rememberHaptics()
    val toggle = stateDescription != null
    RoundAction(
        icon = icon,
        label = label,
        // A toggle answers with an on or off tick, so the hand feels which way it went.
        onClick = {
            if (toggle) haptics.toggle(!checked)
            onClick()
        },
        modifier = modifier.width(92.dp),
        checked = checked,
        enabled = enabled,
        size = 56.dp,
        // Every tile is a subtle circle; only a toggle that is on gets the strong fill.
        containerColor = when {
            checked -> null
            glass -> posterGlassFill()
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
        },
        stateDescription = stateDescription,
        haptic = !toggle,
        circleModifier = if (glass) Modifier.posterGlass() else Modifier,
    )
}

/**
 * The bottom panel, as One UI lays it out: six plain buttons in two rows (Add call or Merge,
 * Record or Hold, Bluetooth; Speaker, Mute, Keypad) and the red end button under them. With
 * [glass] (the Poster design) the buttons are frosted over the photo, with no card behind them,
 * and rise in one after another.
 */
@Composable
internal fun CallPanel(
    call: OngoingCall,
    state: InCallUiState,
    keypadShown: Boolean,
    onToggleKeypad: () -> Unit,
    onShowAudio: () -> Unit,
    viewModel: InCallViewModel,
    glass: Boolean = false,
) {
    val haptics = rememberHaptics()
    val audio = state.calls.audio
    val on = stringResource(R.string.feature_incall_on)
    val off = stringResource(R.string.feature_incall_off)
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val canMerge = state.calls.held?.takeIf { it.id != call.id } != null ||
        CallCapability.MergeConference in call.capabilities
    val holding = call.state == CallState.Holding
    val recording = state.recordingCallId == call.id
    val bluetooth = audio.available.filterIsInstance<AudioRoute.Bluetooth>()
    val onBluetooth = audio.route is AudioRoute.Bluetooth

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .then(
                if (glass) {
                    Modifier.padding(bottom = 10.dp)
                } else {
                    Modifier
                        .clip(RoundedCornerShape(32.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(top = 18.dp, bottom = 20.dp)
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CompositionLocalProvider(
            LocalGlassControls provides glass,
            LocalTextStyle provides if (glass) posterTextStyle() else LocalTextStyle.current,
        ) {
            ButtonRow(if (glass) Modifier.riseIn(0) else Modifier) {
                if (canMerge) {
                    CallControl(
                        ParloIcons.ArrowsMerge,
                        stringResource(R.string.feature_incall_merge),
                        viewModel::merge,
                    )
                } else {
                    CallControl(
                        ParloIcons.Plus,
                        stringResource(R.string.feature_incall_add_call),
                        onClick = { viewModel.requestAddCall() },
                        enabled = state.calls.canAddCall,
                    )
                }
                if (state.canRecord) {
                    CallControl(
                        icon = ParloIcons.Record,
                        label = stringResource(
                            if (recording) R.string.feature_incall_recording else R.string.feature_incall_record,
                        ),
                        onClick = { viewModel.toggleRecording(call) },
                        checked = recording,
                        stateDescription = if (recording) on else off,
                    )
                } else {
                    CallControl(
                        icon = if (holding) ParloIcons.Play else ParloIcons.Pause,
                        label = stringResource(
                            if (holding) R.string.feature_incall_resume else R.string.feature_incall_hold,
                        ),
                        onClick = { viewModel.toggleHold(call) },
                        checked = holding,
                        enabled = canHold,
                    )
                }
                // One tap moves the sound to the headset and back; with several headsets, it asks which.
                CallControl(
                    icon = ParloIcons.Bluetooth,
                    label = (audio.route as? AudioRoute.Bluetooth)?.name
                        ?: stringResource(R.string.feature_incall_route_bluetooth),
                    onClick = {
                        when {
                            onBluetooth -> viewModel.setRoute(AudioRoute.Earpiece)
                            bluetooth.size == 1 -> viewModel.setRoute(bluetooth.first())
                            else -> onShowAudio()
                        }
                    },
                    checked = onBluetooth,
                    enabled = bluetooth.isNotEmpty(),
                    stateDescription = if (onBluetooth) on else off,
                )
            }
            ButtonRow(if (glass) Modifier.riseIn(1) else Modifier) {
                CallControl(
                    icon = ParloIcons.SpeakerHigh,
                    label = stringResource(R.string.feature_incall_speaker),
                    onClick = viewModel::toggleSpeaker,
                    checked = audio.route == AudioRoute.Speaker,
                    stateDescription = if (audio.route == AudioRoute.Speaker) on else off,
                )
                CallControl(
                    icon = if (audio.muted) ParloIcons.MicrophoneSlash else ParloIcons.Microphone,
                    label = stringResource(R.string.feature_incall_mute),
                    onClick = { viewModel.toggleMute(audio.muted) },
                    checked = audio.muted,
                    enabled = CallCapability.Mute in call.capabilities || audio.muted,
                    stateDescription = if (audio.muted) on else off,
                )
                CallControl(
                    icon = ParloIcons.Keypad,
                    label = stringResource(
                        if (keypadShown) R.string.feature_incall_hide_keypad else R.string.feature_incall_keypad,
                    ),
                    onClick = onToggleKeypad,
                    checked = keypadShown,
                )
            }
            Spacer(Modifier.height(6.dp))
            RoundAction(
                modifier = if (glass) Modifier.riseIn(2) else Modifier,
                icon = ParloIcons.PhoneDisconnectFill,
                label = stringResource(R.string.feature_incall_hang_up),
                onClick = {
                    haptics.reject()
                    viewModel.hangUp(call)
                },
                containerColor = ParloRed,
                contentColor = Color.White,
                size = 64.dp,
                showLabel = false,
                haptic = false,
            )
        }
    }
}

@Composable
private fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.widthIn(max = 340.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
        content = content,
    )
}
