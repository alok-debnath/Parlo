package io.github.alokdebnath.parlo.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.telecom.CallRegistry
import javax.inject.Inject

/** Handles the Decline and Hang up buttons on call notifications. Answer opens the call screen instead. */
@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {
    @Inject lateinit var callRegistry: CallRegistry

    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: return
        when (intent.action) {
            ACTION_DECLINE -> callRegistry.reject(callId)
            ACTION_HANG_UP -> callRegistry.hangUp(callId)
        }
    }

    companion object {
        const val ACTION_DECLINE = "io.github.alokdebnath.parlo.action.DECLINE"
        const val ACTION_HANG_UP = "io.github.alokdebnath.parlo.action.HANG_UP"
        const val EXTRA_CALL_ID = "call_id"
    }
}
