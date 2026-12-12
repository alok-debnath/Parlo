package io.github.alokdebnath.parlo.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import io.github.alokdebnath.parlo.core.recording.CallRecording
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.InCallAudio
import io.github.alokdebnath.parlo.feature.incall.InCallActivity
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Telecom binds this service while Parlo is the default phone app, and hands every call to it.
 *
 * It feeds [CallController], posts call notifications through [CallNotifier], and runs the call
 * alerts and auto-answer through [CallAlerts]. Telecom plays the ringtone.
 */
@AndroidEntryPoint
class ParloInCallService : InCallService() {
    @Inject lateinit var callController: CallController

    @Inject lateinit var callNotifier: CallNotifier

    @Inject lateinit var callAlerts: CallAlerts

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var callRecorder: CallRecording

    @Inject lateinit var callAssistance: CallAssistance

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio by lazy { InCallAudio(this) }

    override fun onCreate() {
        super.onCreate()
        callController.attach(audio)
        callRecorder.attach(scope)
        callAssistance.attach(scope)
        scope.launch {
            combine(callController.state, settings.callSettings) { calls, settings -> calls to settings }
                .collect { (calls, settings) -> callAlerts.onCallsChanged(calls, settings) }
        }
        scope.launch {
            combine(callController.state, callController.callScreenVisible, ::Pair)
                .collect { (calls, screenVisible) -> callNotifier.update(calls, screenVisible) }
        }
    }

    override fun onCallAdded(call: Call) {
        callController.onCallAdded(call)
        callController.onCanAddCallChanged(canAddCall())
        // Outgoing calls always open the call screen. Incoming calls open it too when the user chose
        // full screen; otherwise they show as a pop-up notification (full screen when locked).
        if (call.details.callDirection == Call.Details.DIRECTION_OUTGOING) {
            startActivity(InCallActivity.intent(this))
        } else {
            scope.launch {
                if (settings.callSettings.first().callDisplay == CallDisplay.FullScreen) {
                    startActivity(InCallActivity.intent(this@ParloInCallService))
                }
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        callController.onCallRemoved(call)
        callController.onCanAddCallChanged(canAddCall())
    }

    override fun onCanAddCallChanged(canAddCall: Boolean) {
        callController.onCanAddCallChanged(canAddCall)
    }

    @Deprecated("Replaced by call endpoints on Android 14")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            callController.onAudioChanged(audio.onCallAudioStateChanged(audioState))
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        callController.onAudioChanged(audio.onEndpointChanged(callEndpoint))
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        callController.onAudioChanged(audio.onAvailableEndpointsChanged(availableEndpoints))
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        callController.onAudioChanged(audio.onMuteChanged(isMuted))
    }

    override fun onDestroy() {
        callController.detach(audio)
        callNotifier.cancel()
        callAlerts.reset()
        scope.cancel()
        super.onDestroy()
    }
}
