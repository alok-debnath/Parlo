package io.github.alokdebnath.parlo.recorder.daemon

import android.media.AudioManager

/**
 * Mutes the call's playback for the message session, which no app can do: the shell user may
 * adjust the voice-call stream with `ADJUST_MUTE` (`MODIFY_PHONE_STATE`), where an app can only
 * lower it to step 1. Recording is unaffected, since the call is captured before the volume.
 */
internal object CallMute {
    private val audio get() = ShellEnvironment.context.getSystemService(AudioManager::class.java)

    /** True while this process has muted the call. */
    @Volatile private var ours = false

    fun set(muted: Boolean): Boolean = runCatching {
        audio.adjustStreamVolume(
            AudioManager.STREAM_VOICE_CALL,
            if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
            0,
        )
        ours = muted
    }.onFailure { DaemonLog.warn("Could not ${if (muted) "mute" else "unmute"} the call: $it") }.isSuccess

    /** Unmutes if this process muted the call; for the shutdown hook. */
    fun releaseOwn() {
        if (ours) set(false)
    }

    /**
     * A daemon that was killed mid-message would have left the call muted. Called once this
     * daemon holds the port, so no other daemon can be in the middle of a message.
     */
    fun releaseLeftover() {
        runCatching {
            if (audio.isStreamMute(AudioManager.STREAM_VOICE_CALL)) {
                DaemonLog.info("Unmuting the call left muted by an earlier daemon")
                set(false)
            }
        }
    }
}
