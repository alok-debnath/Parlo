package io.github.alokdebnath.parlo.core.telecom

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Puts back a call volume that an older version of the call assistant lowered. The assistant no
 * longer lowers it: the recorder daemon mutes the call. But a phone that was updated mid-message,
 * or whose message ended after its call, may still hold the volume the user had in [pending].
 *
 * Android keeps one call-volume setting per output (the earpiece, the speaker and each headset
 * have their own), and [AudioManager.setStreamVolume] changes the one in use right now, so
 * [restore] must run while a call is on the earpiece. An app cannot name another output's step.
 */
@Singleton
class CallVolumeKeeper @Inject constructor(@ApplicationContext context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** True while a volume the user had is waiting to be put back. */
    val pending: Boolean @Synchronized get() = prefs.contains(KEY_SAVED)

    /** Puts the user's call volume back, if an older version lowered it. */
    @Synchronized
    fun restore() {
        if (!prefs.contains(KEY_SAVED)) return
        set(prefs.getInt(KEY_SAVED, audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)))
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
