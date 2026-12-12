package io.github.alokdebnath.parlo.core.model

/** A call Telecom has handed to Parlo, as the UI sees it. */
data class OngoingCall(
    val id: String,
    /** The number as Telecom reports it; empty for private numbers. */
    val number: String,
    /** How the number may be shown. */
    val presentation: NumberPresentation,
    val state: CallState,
    val direction: CallDirection,
    /** When the call connected, in epoch millis; null until it does. */
    val connectedAtMillis: Long?,
    val capabilities: Set<CallCapability>,
    /** True for the merged call that represents a conference. */
    val isConference: Boolean,
    /** For a conference, the ids of the calls in it. */
    val childIds: List<String>,
    /** For a call inside a conference, the conference's id. */
    val parentId: String?,
    /** The SIM or account the call uses, when the phone has more than one. */
    val account: PhoneAccount?,
    /** Digits waiting to be sent after the user confirms (a `;` in the dialled number). */
    val postDialWait: String?,
    /** Why the call ended, once it has. */
    val disconnectReason: DisconnectReason?,
    val isEmergency: Boolean,
)

enum class CallState { Ringing, Dialing, Connecting, SelectingAccount, Active, Holding, Disconnecting, Disconnected }

enum class NumberPresentation { Allowed, Restricted, Unknown, Payphone }

enum class CallCapability {
    Hold,
    Mute,
    MergeConference,
    SwapConference,
    SeparateFromConference,
    DisconnectFromConference,
    RespondViaText,
}

enum class DisconnectReason { Local, Remote, Missed, Rejected, Busy, Error, Other }

/** A SIM, or another account calls can go through. */
data class PhoneAccount(
    val id: String,
    val label: String,
    /** 0 for SIM 1, 1 for SIM 2; null when not a SIM. */
    val simSlot: Int?,
    /** ARGB colour Android assigns the SIM, when it does. */
    val color: Int?,
)

/** True for calls the user can still act on. */
val OngoingCall.isLive: Boolean
    get() = state != CallState.Disconnected && state != CallState.Disconnecting
