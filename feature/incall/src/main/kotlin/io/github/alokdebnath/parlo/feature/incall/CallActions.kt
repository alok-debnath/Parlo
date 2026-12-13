package io.github.alokdebnath.parlo.feature.incall

import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import kotlinx.coroutines.flow.Flow

/**
 * Everything the call screens can ask for. [InCallViewModel] does it for real; the design preview
 * (see [CallDesignPreviewScreen]) answers with its own stand-in, so the same screens can be shown
 * without a call.
 */
interface CallActions {
    /** Each new reason a recording failed to start or save. */
    val recordingErrors: Flow<RecordingProblem>

    fun answer(call: OngoingCall)

    fun decline(call: OngoingCall, message: String? = null)

    fun endAndAnswer(call: OngoingCall)

    /** Dials the number of a call that just ended. */
    fun callBack(call: OngoingCall)

    /** Dials what was typed during [call], on the same SIM. */
    fun callTyped(call: OngoingCall)

    fun hangUp(call: OngoingCall)

    fun toggleHold(call: OngoingCall)

    fun toggleMute(muted: Boolean)

    fun toggleSpeaker()

    fun setRoute(route: AudioRoute)

    fun playDtmf(call: OngoingCall, digit: Char)

    fun stopTone()

    fun typePlus(call: OngoingCall)

    /** Forgets everything typed, once the ended screen that offers it has gone. */
    fun clearTyped()

    /** Keeps [text] as the note of [call], shown with the call in Recents; blank removes it. */
    fun setNote(call: OngoingCall, text: String)

    fun continuePostDial(call: OngoingCall, proceed: Boolean)

    fun merge()

    fun swap()

    fun separate(child: OngoingCall)

    /** Opens the keypad in the main app to dial a second call; the current one goes on hold. */
    fun requestAddCall()

    fun selectAccount(call: OngoingCall, account: PhoneAccount, remember: Boolean)

    fun toggleRecording(call: OngoingCall)

    /** Sends the ringing call to the call assistant, which answers and takes a message. */
    fun sendToAssistant(call: OngoingCall)

    /** Takes the call back from the assistant. */
    fun takeOver(call: OngoingCall)

    /** While the assistant takes a message the phone is silent; this plays the caller live, or goes silent again. */
    fun setListening(call: OngoingCall, on: Boolean)
}
