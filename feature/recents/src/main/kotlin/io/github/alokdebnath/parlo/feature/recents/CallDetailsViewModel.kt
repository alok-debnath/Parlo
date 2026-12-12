package io.github.alokdebnath.parlo.feature.recents

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CallDetailsUiState(
    val number: String,
    val caller: CallerInfo,
    val calls: List<CallLogEntry> = emptyList(),
    val blocked: Boolean = false,
)

@HiltViewModel(assistedFactory = CallDetailsViewModel.Factory::class)
class CallDetailsViewModel @dagger.assisted.AssistedInject constructor(
    @dagger.assisted.Assisted private val number: String,
    private val callLog: CallLogRepository,
    callerInfo: CallerInfoRepository,
    private val callPlacer: CallPlacer,
    private val blocking: BlockedNumbersRepository,
) : ViewModel() {
    val uiState: StateFlow<CallDetailsUiState> = combine(
        flow { emit(callerInfo.lookup(number)) },
        callLog.observeCallsWith(number),
        blocking.observeBlockedAmong(listOf(number)),
    ) { caller, calls, blocked -> CallDetailsUiState(number, caller, calls, blocked = number in blocked) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            CallDetailsUiState(number, CallerInfo.unknown(number)),
        )

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call() = callPlacer.placeCall(number)

    fun setBlocked(blocked: Boolean) {
        viewModelScope.launch { if (blocked) blocking.block(number) else blocking.unblock(number) }
    }

    fun deleteHistory() {
        viewModelScope.launch { callLog.delete(uiState.value.calls.map { it.id }) }
    }

    @dagger.assisted.AssistedFactory
    interface Factory {
        fun create(number: String): CallDetailsViewModel
    }
}
