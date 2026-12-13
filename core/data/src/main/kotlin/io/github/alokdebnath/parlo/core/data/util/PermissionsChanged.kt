package io.github.alokdebnath.parlo.core.data.util

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Ticks whenever a permission may have been granted or revoked. Shared readers restart on a tick, so a
 * screen that stays open does not keep the empty list it read before the grant.
 */
@Singleton
class PermissionsChanged @Inject constructor() {
    private val ticks = MutableStateFlow(0)
    internal val changes: StateFlow<Int> get() = ticks

    fun invalidate() {
        ticks.value++
    }
}
