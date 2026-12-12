package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.isLive

/** When the call assistant picks up by itself, and when a recorded message is worth keeping. */
internal object AssistantRules {
    /** A message with less speech than this is a caller who hung up or said nothing. */
    const val MIN_SPEECH_MILLIS = 700L

    /**
     * Whether a call that has rung long enough should be answered. [otherLiveCalls] is true when
     * the user is on another call: the assistant never takes a call-waiting call.
     */
    fun shouldAnswer(
        settings: CallAssistantSettings,
        call: OngoingCall,
        callerIsContact: Boolean,
        otherLiveCalls: Boolean,
    ): Boolean = settings.enabled &&
        isAnswerable(call, otherLiveCalls) &&
        !(settings.skipContacts && callerIsContact)

    /** Whether the assistant may take [call] at all, even when the user asks for it. */
    fun isAnswerable(call: OngoingCall, otherLiveCalls: Boolean): Boolean = call.direction == CallDirection.Incoming &&
        call.state == CallState.Ringing &&
        call.isLive &&
        !call.isEmergency &&
        !call.isConference &&
        call.parentId == null &&
        !otherLiveCalls

    fun keepMessage(speechMillis: Long, fileOk: Boolean): Boolean = fileOk && speechMillis >= MIN_SPEECH_MILLIS
}
