package io.github.alokdebnath.parlo.core.model

/** A call Telecom has handed to Parlo, as the UI sees it. */
data class OngoingCall(val id: String, val number: String, val state: CallState, val direction: CallDirection)

enum class CallState { Ringing, Dialing, Connecting, Active, Holding, Disconnecting, Disconnected }
