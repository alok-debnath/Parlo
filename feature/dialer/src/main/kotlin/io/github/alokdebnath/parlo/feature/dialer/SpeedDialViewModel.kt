package io.github.alokdebnath.parlo.feature.dialer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One assigned speed dial key: the saved number and the contact it belongs to, when there is one. */
data class SpeedDialEntry(val number: String, val contactName: String?)

/** The speed dial screen's own state, so it doesn't build the dialer's contact index. */
@HiltViewModel
class SpeedDialViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val callerInfo: CallerInfoRepository,
) : ViewModel() {
    /** Null until the first read, so the page doesn't flash every key as empty. */
    val entries: StateFlow<Map<Int, SpeedDialEntry>?> = settings.speedDial
        .mapLatest { saved ->
            saved.mapValues { (_, number) -> SpeedDialEntry(number, callerInfo.lookup(number).name) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun set(key: Int, number: String?) {
        viewModelScope.launch { settings.setSpeedDial(key, number) }
    }
}
