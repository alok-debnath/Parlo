package io.github.alokdebnath.parlo.feature.incall

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.telecom.CallRegistry
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class InCallViewModel @Inject constructor(private val callRegistry: CallRegistry) : ViewModel() {
    val calls: StateFlow<List<OngoingCall>> = callRegistry.calls

    fun answer(call: OngoingCall) = callRegistry.answer(call.id)

    fun reject(call: OngoingCall) = callRegistry.reject(call.id)

    fun hangUp(call: OngoingCall) = callRegistry.hangUp(call.id)
}
