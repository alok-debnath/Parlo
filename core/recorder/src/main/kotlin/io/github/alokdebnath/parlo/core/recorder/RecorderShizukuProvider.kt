package io.github.alokdebnath.parlo.core.recorder

import java.util.concurrent.atomic.AtomicBoolean
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider

/**
 * Shizuku's provider, through which its service hands Parlo its binder: when Parlo starts while
 * Shizuku runs, and whenever Shizuku starts (after a restart, say), even with Parlo closed. For
 * people who chose Shizuku, that is the moment to start the recorder again, without a tap.
 */
class RecorderShizukuProvider : ShizukuProvider() {
    override fun onCreate(): Boolean {
        val created = super.onCreate()
        val context = context?.applicationContext ?: return created
        if (listening.compareAndSet(false, true)) {
            // Only people who allowed Parlo in Shizuku get its binder; the work checks the rest off
            // the main thread and does nothing unless Shizuku is the chosen way.
            Shizuku.addBinderReceivedListener { StartRecorderWorker.enqueue(context, quiet = true) }
        }
        return created
    }

    private companion object {
        val listening = AtomicBoolean(false)
    }
}
