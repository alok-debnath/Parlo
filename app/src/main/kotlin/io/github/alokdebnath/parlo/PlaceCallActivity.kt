package io.github.alokdebnath.parlo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import javax.inject.Inject

/**
 * Handles CALL intents (for example "Call back" on a missed-call notification): places the call
 * and closes. Callers need CALL_PHONE, as for the system's own CALL handling.
 */
@AndroidEntryPoint
class PlaceCallActivity : ComponentActivity() {
    @Inject lateinit var callPlacer: CallPlacer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent.data?.schemeSpecificPart
        if (!number.isNullOrBlank() &&
            checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        ) {
            callPlacer.placeCall(number)
        }
        finish()
    }
}
