package io.github.alokdebnath.parlo.feature.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.model.Recording
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class RecordingsViewModel @Inject constructor(repository: RecordingsRepository) : ViewModel() {
    val uiState: StateFlow<RecordingsUiState> = repository.observeRecordings()
        .map(RecordingsUiState::Loaded)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingsUiState.Loading)
}

sealed interface RecordingsUiState {
    data object Loading : RecordingsUiState
    data class Loaded(val recordings: List<Recording>) : RecordingsUiState
}
