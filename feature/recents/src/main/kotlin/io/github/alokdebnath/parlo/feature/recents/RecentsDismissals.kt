package io.github.alokdebnath.parlo.feature.recents

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Holds [Dismissals] across tab switches for the life of the process. */
@Singleton
class RecentsDismissals @Inject constructor() {
    private val _state = MutableStateFlow(Dismissals())
    val state: StateFlow<Dismissals> = _state.asStateFlow()

    fun dismiss(notice: RecentsNotice) = _state.update { it.dismiss(notice) }

    fun recorderPausedChanged(paused: Boolean) = _state.update { it.recorderPausedChanged(paused) }
}
