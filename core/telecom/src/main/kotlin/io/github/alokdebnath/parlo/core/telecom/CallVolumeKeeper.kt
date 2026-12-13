package io.github.alokdebnath.parlo.core.telecom

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the call volume down to its lowest step while the call assistant takes a message, and
 * puts the user's volume back afterwards.
 *
 * Android keeps one call-volume setting per output (the earpiece, the speaker and each headset
 * have their own), and [AudioManager.setStreamVolume] changes the one in use right now. So
 * [lower] must run while the call is on the earpiece, and [restore] must run while it still is.
 *
 * The volume the user had is written to disk before it is lowered. If the process dies mid-call
 * the next start finds it ([pending]) and puts it back.
 *
 * Honest limit: on almost every phone the lowest step of the call stream is 1, not 0, so this is
 * "barely audible against the ear", not silence. Android does not let an app mute a call stream.
 */
@Singleton
class CallVolumeKeeper @Inject constructor(@ApplicationContext context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** True while a volume the user had is waiting to be put back. */
    val pending: Boolean @Synchronized get() = prefs.contains(KEY_SAVED)

    /** The lowest call volume step: 0 or 1 depending on the phone. */
    val lowestStep: Int get() = audio.getStreamMinVolume(AudioManager.STREAM_VOICE_CALL)

    /** Remembers the current call volume (once) and sets the lowest step. Safe to repeat. */
    @Synchronized
    fun lower() {
        if (!prefs.contains(KEY_SAVED)) {
            // Committed before the change, so a crash right after still leaves a way back.
            prefs.edit(commit = true) { putInt(KEY_SAVED, audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)) }
        }
        set(lowestStep)
    }

    /** Puts the user's call volume back, if [lower] changed it. */
    @Synchronized
    fun restore() {
        if (!prefs.contains(KEY_SAVED)) return
        set(prefs.getInt(KEY_SAVED, lowestStep))
        prefs.edit(commit = true) { remove(KEY_SAVED) }
    }

    private fun set(volume: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, volume, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not set the call volume", e)
        }
    }

    private companion object {
        const val TAG = "CallVolumeKeeper"
        const val PREFS = "call_volume_keeper"
        const val KEY_SAVED = "saved_voice_call_volume"
    }
}
