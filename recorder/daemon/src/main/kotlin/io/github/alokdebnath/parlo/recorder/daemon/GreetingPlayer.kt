package io.github.alokdebnath.parlo.recorder.daemon

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock

/**
 * Plays audio into a call's uplink, so the caller hears it and the phone's own speaker does not.
 *
 * Only the shell user can do this. Two routes exist, and phones differ in which one reaches the
 * far end:
 *
 * - **In-call music**: an ordinary media track whose preferred device is the telephony output
 *   (`TYPE_TELEPHONY`). While a call is up, the audio policy gives such a track the in-call-music
 *   flag and the audio HAL mixes it into the uplink. Needs `MODIFY_PHONE_STATE`, which the shell
 *   holds and no app can be granted.
 * - **Call screening**: `AudioManager.getCallUplinkInjectionAudioTrack`, a system API (Android
 *   12+) that needs `CALL_AUDIO_INTERCEPTION`. Some HALs ignore it, others use it where in-call
 *   music is not mixed (calls that go through the mixer, such as Wi-Fi calling).
 *
 * Neither is audible locally. Both are refused here unless the audio mode says a call is up, so a
 * greeting can never blast out of the loudspeaker.
 */
internal class GreetingPlayer {
    @Volatile private var cancelled = false

    @Volatile private var track: AudioTrack? = null

    /** Stops playback early; [play] then returns false. Never blocks on the playing thread. */
    fun cancel() {
        cancelled = true
        // Stopping and releasing wakes a write that is waiting for buffer space.
        runCatching { track?.stop() }
        runCatching { track?.release() }
    }

    /**
     * Plays mono [parts] one after another and blocks until the last sample should have played.
     * Returns false if cancelled; throws if no route could be opened. A track that fails midway
     * is logged and not fatal: the caller can still leave a message.
     */
    fun play(route: Byte, parts: List<PcmAudio>): Boolean {
        val audio = ShellEnvironment.context.getSystemService(AudioManager::class.java)
        // Right after Telecom connects a call the audio mode takes a moment to change.
        val modeDeadline = SystemClock.elapsedRealtime() + MODE_WAIT_MILLIS
        while (!inCall(audio) && !cancelled && SystemClock.elapsedRealtime() < modeDeadline) {
            SystemClock.sleep(POLL_MILLIS)
        }
        if (cancelled) return false
        check(inCall(audio)) { "No call is up (audio mode ${audio.mode})" }
        val rate = parts.first().sampleRate
        require(parts.all { it.sampleRate == rate && it.channels == 1 }) { "Parts must be mono at one rate" }
        val (out, routeName) = openTrack(audio, route, rate)
        track = out
        try {
            val total = parts.sumOf { it.frames.toLong() }
            out.play()
            val started = SystemClock.elapsedRealtime()
            writeAll(out, parts)
            // The playback head often stands still on telephony tracks, so the clock decides.
            val end = started + total * 1000 / rate + TAIL_MILLIS
            while (!cancelled && SystemClock.elapsedRealtime() < end) SystemClock.sleep(POLL_MILLIS)
            DaemonLog.info("Greeting: $total frames at ${rate}Hz via $routeName, cancelled=$cancelled")
            return !cancelled
        } finally {
            track = null
            runCatching { out.release() }
        }
    }

    /** Writes without blocking, so [cancel] never waits for the buffer to drain. */
    private fun writeAll(out: AudioTrack, parts: List<PcmAudio>) {
        for (part in parts) {
            var offset = 0
            while (offset < part.samples.size && !cancelled) {
                val n = out.write(part.samples, offset, part.samples.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                if (n < 0) {
                    if (!cancelled) DaemonLog.warn("Greeting write failed ($n); carrying on")
                    return
                }
                offset += n
                if (n == 0) SystemClock.sleep(POLL_MILLIS)
            }
        }
    }

    private fun inCall(audio: AudioManager) =
        audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION

    private fun openTrack(audio: AudioManager, route: Byte, rate: Int): Pair<AudioTrack, String> {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(rate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        var last: Throwable? = null
        for (name in routesFor(route)) {
            val opened = runCatching {
                if (name == IN_CALL_MUSIC) musicTrack(audio, format) else screeningTrack(audio, format)
            }
                .onFailure {
                    last = it
                    DaemonLog.warn("Greeting route $name unavailable: $it")
                }
                .getOrNull()
            if (opened != null) return opened to name
        }
        throw IllegalStateException("No way to play into the call", last)
    }

    private fun musicTrack(audio: AudioManager, format: AudioFormat): AudioTrack {
        val uplink = telephonyOutput(audio) ?: error("No telephony output on this phone")
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (!track.setPreferredDevice(uplink)) {
            track.release()
            error("Could not aim the greeting at the call uplink")
        }
        return track
    }

    private fun screeningTrack(audio: AudioManager, format: AudioFormat): AudioTrack =
        AudioManager::class.java.getMethod("getCallUplinkInjectionAudioTrack", AudioFormat::class.java)
            .invoke(audio, format) as AudioTrack

    companion object {
        private const val IN_CALL_MUSIC = "in-call music"
        private const val CALL_SCREENING = "call screening"
        private const val TAIL_MILLIS = 300L
        private const val POLL_MILLIS = 20L
        private const val MODE_WAIT_MILLIS = 3_000L

        private fun routesFor(route: Byte) = when (route) {
            Protocol.ROUTE_IN_CALL_MUSIC -> listOf(IN_CALL_MUSIC)
            Protocol.ROUTE_CALL_SCREENING -> listOf(CALL_SCREENING)
            else -> listOf(IN_CALL_MUSIC, CALL_SCREENING)
        }

        private fun telephonyOutput(audio: AudioManager) =
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).lastOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }

        /**
         * A cheap check that [route] can work on this phone, run before any audio: null if it
         * can, else the reason. It does not need a call to be up yet.
         */
        fun routeProblem(route: Byte): String? {
            val audio = ShellEnvironment.context.getSystemService(AudioManager::class.java)
            val music = IN_CALL_MUSIC in routesFor(route) && telephonyOutput(audio) != null
            val screening = CALL_SCREENING in routesFor(route) && runCatching {
                AudioManager::class.java.getMethod("getCallUplinkInjectionAudioTrack", AudioFormat::class.java)
            }.isSuccess
            return if (music || screening) null else "This phone has no way to play into a call"
        }
    }
}
