package io.github.alokdebnath.parlo.feature.incall

import android.content.Context
import android.os.PowerManager
import androidx.core.content.getSystemService

/** Turns the screen off while the phone is held to the ear, as every phone app does. */
internal class ProximityLock(context: Context) {
    private val lock: PowerManager.WakeLock? = context.getSystemService<PowerManager>()
        ?.takeIf { it.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) }
        ?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Parlo:proximity")
        ?.apply { setReferenceCounted(false) }

    fun hold(enabled: Boolean) {
        val lock = lock ?: return
        if (enabled && !lock.isHeld) {
            lock.acquire(MAX_HOLD_MILLIS)
        } else if (!enabled && lock.isHeld) {
            // Wait for the sensor to clear, so the screen does not flash on against the cheek.
            lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
        }
    }

    private companion object {
        /** A safety cap; the lock is released when the call ends long before this. */
        const val MAX_HOLD_MILLIS = 4 * 60 * 60 * 1000L
    }
}
