package io.github.alokdebnath.parlo.telecom

import android.telecom.Call
import android.telecom.InCallService
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.telecom.CallRegistry
import io.github.alokdebnath.parlo.feature.incall.InCallActivity
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Telecom binds this service while Parlo is the default phone app, and hands every call to it.
 *
 * Incoming calls show through [CallNotifier]: a full-screen call screen when the phone is locked,
 * a heads-up notification with Answer and Decline when it is in use. Telecom plays the ringtone.
 * Outgoing calls open the call screen straight away, since the user just placed them.
 */
@AndroidEntryPoint
class ParloInCallService : InCallService() {
    @Inject lateinit var callRegistry: CallRegistry

    @Inject lateinit var callNotifier: CallNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        scope.launch { callRegistry.calls.collect(callNotifier::update) }
    }

    override fun onCallAdded(call: Call) {
        callRegistry.onCallAdded(call)
        if (call.details.callDirection == Call.Details.DIRECTION_OUTGOING) {
            startActivity(InCallActivity.intent(this))
        }
    }

    override fun onCallRemoved(call: Call) {
        callRegistry.onCallRemoved(call)
    }

    override fun onDestroy() {
        callNotifier.update(emptyList())
        scope.cancel()
        super.onDestroy()
    }
}
