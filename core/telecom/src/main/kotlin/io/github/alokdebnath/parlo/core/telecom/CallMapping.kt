package io.github.alokdebnath.parlo.core.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.DisconnectCause
import android.telecom.TelecomManager
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.DisconnectReason
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount

internal fun Call.toOngoingCall(
    id: String,
    idOf: (Call) -> String?,
    postDialWait: String?,
    account: PhoneAccount?,
): OngoingCall {
    val details = details
    val state = currentState().toCallState()
    return OngoingCall(
        id = id,
        number = details.handle?.schemeSpecificPart.orEmpty(),
        presentation = details.handlePresentation.toPresentation(),
        state = state,
        direction = if (details.callDirection == Call.Details.DIRECTION_INCOMING) {
            CallDirection.Incoming
        } else {
            CallDirection.Outgoing
        },
        connectedAtMillis = details.connectTimeMillis.takeIf { it > 0 },
        capabilities = details.toCapabilities(),
        isConference = details.hasProperty(Call.Details.PROPERTY_CONFERENCE),
        childIds = children.mapNotNull(idOf),
        parentId = parent?.let(idOf),
        account = account,
        postDialWait = postDialWait,
        disconnectReason = if (state == CallState.Disconnected) details.disconnectCause?.toReason() else null,
        isEmergency = details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL),
    )
}

@Suppress("DEPRECATION") // Call.getState() is the only option below Android 12.
private fun Call.currentState(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) details.state else state

private fun Int.toCallState(): CallState = when (this) {
    Call.STATE_RINGING -> CallState.Ringing
    Call.STATE_DIALING -> CallState.Dialing
    Call.STATE_SELECT_PHONE_ACCOUNT -> CallState.SelectingAccount
    Call.STATE_CONNECTING, Call.STATE_NEW, Call.STATE_PULLING_CALL -> CallState.Connecting
    Call.STATE_ACTIVE -> CallState.Active
    Call.STATE_HOLDING -> CallState.Holding
    Call.STATE_DISCONNECTING -> CallState.Disconnecting
    else -> CallState.Disconnected
}

private fun Int.toPresentation(): NumberPresentation = when (this) {
    TelecomManager.PRESENTATION_ALLOWED -> NumberPresentation.Allowed
    TelecomManager.PRESENTATION_RESTRICTED -> NumberPresentation.Restricted
    TelecomManager.PRESENTATION_PAYPHONE -> NumberPresentation.Payphone
    else -> NumberPresentation.Unknown
}

private fun Call.Details.toCapabilities(): Set<CallCapability> = buildSet {
    if (can(Call.Details.CAPABILITY_HOLD) || can(Call.Details.CAPABILITY_SUPPORT_HOLD)) add(CallCapability.Hold)
    if (can(Call.Details.CAPABILITY_MUTE)) add(CallCapability.Mute)
    if (can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) add(CallCapability.MergeConference)
    if (can(Call.Details.CAPABILITY_SWAP_CONFERENCE)) add(CallCapability.SwapConference)
    if (can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)) add(CallCapability.SeparateFromConference)
    if (can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)) add(CallCapability.DisconnectFromConference)
    if (can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) add(CallCapability.RespondViaText)
}

private fun DisconnectCause.toReason(): DisconnectReason = when (code) {
    DisconnectCause.LOCAL -> DisconnectReason.Local
    DisconnectCause.REMOTE -> DisconnectReason.Remote
    DisconnectCause.MISSED -> DisconnectReason.Missed
    DisconnectCause.REJECTED -> DisconnectReason.Rejected
    DisconnectCause.BUSY -> DisconnectReason.Busy
    DisconnectCause.ERROR -> DisconnectReason.Error
    else -> DisconnectReason.Other
}
