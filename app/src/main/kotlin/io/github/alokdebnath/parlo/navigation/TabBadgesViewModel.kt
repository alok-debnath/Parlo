package io.github.alokdebnath.parlo.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Counts shown on the tabs: unread conversations on Messages (archived and muted ones aside). */
@HiltViewModel
class TabBadgesViewModel @Inject constructor(messages: MessagesRepository) : ViewModel() {
    val unreadConversations: StateFlow<Int> = messages.observeConversations()
        .map { all -> all.count { it.unreadCount > 0 && !it.archived && !it.muted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
