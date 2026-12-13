package io.github.alokdebnath.parlo.feature.incall

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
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
    onShowNote: () -> Unit,
    viewModel: CallActions,
): List<MenuEntry> {
    val context = LocalContext.current
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val holding = call.state == CallState.Holding
    val recording = state.recordingCallId == call.id
    val contactId = state.caller(call).contactId
    val canRecord = state.canRecord
    val resources = LocalResources.current
    val showConference by rememberUpdatedState(onShowConference)
    val showNote by rememberUpdatedState(onShowNote)
    val hasNote = state.note(call).isNotEmpty()
    // Rebuilt only when what it shows changes, not on every timer tick.
    val keys = arrayOf(call.id, call.state, call.capabilities, call.number, call.isConference, held?.id)
    return remember(*keys, canRecord, recording, contactId, hasNote, resources) {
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
            // Extras live here, not on the grid: the screen keeps to the core controls.
            add(
                MenuEntry(
                    resources.getString(
                        if (hasNote) R.string.feature_incall_note_edit else R.string.feature_incall_note_take,
                    ),
                ) { showNote() },
            )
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
 * A call-screen button: an icon on a frosted glass circle with a small label. A toggle that is on
 * gets a strong white fill instead, which fades in.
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
        size = 60.dp,
        // Every tile is glass; only a toggle that is on gets the strong fill.
        containerColor = if (checked) null else callGlassFill(),
        stateDescription = stateDescription,
        haptic = !toggle,
        circleModifier = Modifier.callGlass(),
    )
}

/**
 * The six controls in two rows of three: Add call or Merge, Record or Hold, Bluetooth (or Hold,
 * when there is no headset and Record took its place); Speaker, Mute, Keypad. Rarer actions live
 * in the ⋮ menu. [keypad] is the keypad's progress: as it opens the first row folds away one
 * control after another to make room for the keys, which rise above the second row. That row
 * stays, and its Keypad button, where the thumb just pressed it, becomes Hide: the same spot
 * that opened the keypad closes it. On the [poster] the rows rise in one after another.
 */
@Composable
internal fun CallControlGrid(
    call: OngoingCall,
    state: InCallUiState,
    onShowKeypad: () -> Unit,
    onShowAudio: () -> Unit,
    viewModel: CallActions,
    poster: Boolean,
    modifier: Modifier = Modifier,
    keypad: () -> Float = { 0f },
    keypadShown: Boolean = false,
    onHideKeypad: () -> Unit = {},
    /** Told the height of the second row, the one that stays while the keys are up. */
    onBottomRowHeight: (Int) -> Unit = {},
) {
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
    // A Bluetooth button that can't do anything is a wasted slot; Hold, otherwise only in the menu, takes it.
    val holdInBluetoothSlot = bluetooth.isEmpty() && !onBluetooth && state.canRecord && canHold

    @Composable
    fun Hold(modifier: Modifier) = CallControl(
        icon = if (holding) ParloIcons.Play else ParloIcons.Pause,
        label = stringResource(if (holding) R.string.feature_incall_resume else R.string.feature_incall_hold),
        onClick = { viewModel.toggleHold(call) },
        modifier = modifier,
        checked = holding,
        enabled = canHold,
    )

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Folded away behind the keys: out of reach for touch and TalkBack too.
        ButtonRow((if (poster) Modifier.riseIn(0) else Modifier).inert(keypadShown)) {
            if (canMerge) {
                CallControl(
                    ParloIcons.ArrowsMerge,
                    stringResource(R.string.feature_incall_merge),
                    viewModel::merge,
                    modifier = Modifier.morphOut(keypad, 0),
                )
            } else {
                CallControl(
                    ParloIcons.Plus,
                    stringResource(R.string.feature_incall_add_call),
                    onClick = { viewModel.requestAddCall() },
                    modifier = Modifier.morphOut(keypad, 0),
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
                    modifier = Modifier.morphOut(keypad, 1),
                    checked = recording,
                    stateDescription = if (recording) on else off,
                )
            } else {
                Hold(Modifier.morphOut(keypad, 1))
            }
            Crossfade(
                holdInBluetoothSlot,
                modifier = Modifier.morphOut(keypad, 2),
                animationSpec = ParloMotion.standard(),
                label = "third control",
            ) { hold ->
                if (hold) {
                    Hold(Modifier)
                } else {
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
            }
        }
        ButtonRow((if (poster) Modifier.riseIn(1) else Modifier).onSizeChanged { onBottomRowHeight(it.height) }) {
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
                icon = if (keypadShown) ParloIcons.X else ParloIcons.Keypad,
                label = stringResource(
                    if (keypadShown) R.string.feature_incall_hide else R.string.feature_incall_keypad,
                ),
                onClick = if (keypadShown) onHideKeypad else onShowKeypad,
                // Tones need an active call: not while it is on hold or still dialling. Hide is always there.
                enabled = keypadShown || call.state == CallState.Active,
            )
        }
    }
}

/** The bottom row: the red end button in the middle, solid so it never reads as one more control. */
@Composable
internal fun EndCallRow(onEnd: () -> Unit, poster: Boolean, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(
            modifier = if (poster) Modifier.riseIn(2) else Modifier,
            icon = ParloIcons.PhoneDisconnectFill,
            label = stringResource(R.string.feature_incall_hang_up),
            onClick = {
                haptics.reject()
                onEnd()
            },
            containerColor = ParloRed,
            contentColor = Color.White,
            size = 68.dp,
            showLabel = false,
            haptic = false,
        )
    }
}

/**
 * The controls and the end button together, as the live call lays them out: the ended screen
 * keeps an invisible copy so nothing moves when the call ends.
 */
@Composable
internal fun CallPanel(call: OngoingCall, state: InCallUiState, viewModel: CallActions, poster: Boolean) {
    Column {
        CallControlGrid(call, state, onShowKeypad = {}, onShowAudio = {}, viewModel = viewModel, poster = poster)
        EndCallRow(onEnd = {}, poster = poster)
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
