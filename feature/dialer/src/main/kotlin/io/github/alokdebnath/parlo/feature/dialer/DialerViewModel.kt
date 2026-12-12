package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import androidx.annotation.RequiresPermission
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import javax.inject.Inject

@HiltViewModel
class DialerViewModel @Inject constructor(private val callPlacer: CallPlacer) : ViewModel() {
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun call(number: String) = callPlacer.placeCall(number)

    /** Returns true when [input] was a secret code and has been handled. */
    fun handleSecretCode(input: String): Boolean = callPlacer.handleSecretCode(input)
}
