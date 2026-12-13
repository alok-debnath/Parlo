package io.github.alokdebnath.parlo.feature.recorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.recorder.ForwardingState
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CarrierVoicemailUiState(
    /** Null until the first answer. */
    val forwarding: ForwardingState? = null,
    /** True while a read or a change is in flight. */
    val busy: Boolean = false,
    /** The last change the carrier or phone refused; cleared by the next attempt. */
    val failed: Boolean = false,
)

@HiltViewModel
class CarrierVoicemailViewModel @Inject constructor(
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CarrierVoicemailUiState())
    val uiState: StateFlow<CarrierVoicemailUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() = act { }

    /** Starts the recorder if needed (it alone may read the carrier's setting), then asks again. */
    fun startAndRefresh() = act {
        val keep = settings.recordingSettings.first().mode == RecorderMode.KeepRunning
        recorder.ensureRunning(keep)
    }

    fun setTimer(seconds: Int) = act { if (!recorder.setNoReplyTimer(seconds)) markFailed() }

    fun turnOff() = act { if (!recorder.disableNoReplyForwarding()) markFailed() }

    /** Has the assistant answer after [seconds] instead of changing the carrier's side. */
    fun setRingSeconds(seconds: Int) = act {
        settings.updateCallAssistantSettings { it.copy(ringSeconds = seconds) }
    }

    private fun markFailed() = _uiState.update { it.copy(failed = true) }

    /** Runs [change], then reads the carrier's state again so the card shows what is true now. */
    private fun act(change: suspend () -> Unit) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            try {
                change()
                val state = recorder.carrierNoReplyForwarding()
                _uiState.update { it.copy(forwarding = state) }
            } finally {
                _uiState.update { it.copy(busy = false) }
            }
        }
    }
}
