package io.github.alokdebnath.parlo.core.messaging

import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The conversation open on screen, if any. A message arriving there is already in view, so it is
 * marked read rather than announced with a notification.
 */
@Singleton
class ActiveConversation @Inject constructor() {
    private val open = AtomicLong(NONE)

    fun enter(threadId: Long) = open.set(threadId)

    /** Clears it only if [threadId] is still the open one, so a late leave can't clear a newer screen's. */
    fun leave(threadId: Long) {
        open.compareAndSet(threadId, NONE)
    }

    fun isOpen(threadId: Long): Boolean = open.get() == threadId

    private companion object {
        const val NONE = -1L
    }
}
