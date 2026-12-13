package io.github.alokdebnath.parlo.recorder.daemon

import android.media.AudioFormat
import android.media.MediaRecorder
import java.io.File

/**
 * Takes one message from an answered call: greeting, beep, then the caller's side only.
 *
 * The app answers the call through Telecom and then hands it over with [Protocol.ANSWER]. This
 * plays the greeting into the uplink ([GreetingPlayer]), a beep, then records
 * [MediaRecorder.AudioSource.VOICE_DOWNLINK] (what the caller says, nothing of the phone's own
 * side) until [MessageEndDetector] says the message is over. If the phone refuses the downlink
 * source, or opens it but delivers only silence, it falls back to the whole call, mono; the
 * greeting is over by then, so it is not in it.
 *
 * Nothing here hangs up: the app watches [status] and ends the call. [stop] never waits on the
 * worker thread for long and holds no lock the server needs, so status requests stay answerable.
 */
internal class CallAnswerer(
    private val request: AnswerRequest,
    private val directory: File,
    /** Called when the message is over by itself (not by [stop]), so the call can get its sound back. */
    private val onDone: (AnswerSession) -> Unit = {},
) : AnswerSession {
    private val player = GreetingPlayer()
    private val stopLock = Any()
    private var thread: Thread? = null

    @Volatile private var capture: CallCapture? = null

    @Volatile private var detector: MessageEndDetector? = null

    @Volatile private var phase = AnswerPhase.Idle

    @Volatile private var problem = Fault.None

    @Volatile private var cancelled = false

    @Volatile private var finished: StopResult? = null

    val id: String get() = request.id

    /** True from [start] until [stop]. */
    override val isActive: Boolean get() = phase != AnswerPhase.Idle && phase != AnswerPhase.Stopped

    fun start() {
        phase = AnswerPhase.Greeting
        thread = Thread(::run, "answer-$id").apply { start() }
    }

    override fun status(): AnswerStatus {
        val current = capture
        val ended = detector
        return AnswerStatus(
            id = id,
            phase = phase,
            recordedMillis = current?.elapsedMillis?.takeIf { phase == AnswerPhase.Recording }
                ?: ended?.recordedMillis ?: 0,
            speechMillis = ended?.speechMillis ?: 0,
            peakLevel = current?.peakLevel ?: 0,
            endReason = current?.endReason ?: EndReason.None,
            fault = problem,
        )
    }

    /** Ends the session now and finishes the file; safe to call more than once, from any thread. */
    override fun stop(): StopResult = synchronized(stopLock) {
        finished?.let { return it }
        cancelled = true
        player.cancel()
        thread?.join(JOIN_MILLIS)
        // If the worker is late, it sees [cancelled] and closes a capture it opens afterwards.
        val result = capture?.stop()
            ?: StopResult(false, id, 0, 0, 0, problem.takeIf { it != Fault.None } ?: Fault.NotRecording)
        phase = AnswerPhase.Stopped
        result.also { finished = it }
    }

    private fun run() {
        try {
            if (playGreeting()) record()
        } catch (e: Throwable) {
            DaemonLog.error("Answering $id failed", e)
            problem = e.toFault()
        }
        // Done also covers a failure: the app reads [problem] and finishes the session with STOP.
        if (!cancelled) {
            phase = AnswerPhase.Done
            onDone(this)
        }
    }

    private fun record() {
        var source = MediaRecorder.AudioSource.VOICE_DOWNLINK
        var started = openCapture(source) ?: run {
            source = MediaRecorder.AudioSource.VOICE_CALL
            openCapture(source)
        } ?: return
        phase = AnswerPhase.Recording
        while (!cancelled && started.endReason == EndReason.None) {
            if (started.hasFailed) {
                problem = Fault.RecordingStopped
                return
            }
            if (source == MediaRecorder.AudioSource.VOICE_DOWNLINK && silentTooLong(started)) {
                DaemonLog.warn("Downlink is silent; retrying with the whole call")
                started.stop()
                discardFile()
                source = MediaRecorder.AudioSource.VOICE_CALL
                started = openCapture(source) ?: return
            }
            Thread.sleep(POLL_MILLIS)
        }
    }

    /** Removes the finished file of a capture that is not wanted. */
    private fun discardFile() {
        File(directory, "$id.${Protocol.FILE_EXTENSION}").delete()
    }

    /** A source that opens but delivers nothing at all in the first seconds is the wrong source. */
    private fun silentTooLong(current: CallCapture) = current.elapsedMillis > SILENT_SOURCE_MILLIS &&
        current.peakLevel == 0

    /** False when it was cancelled or could not play (then [problem] says why). */
    private fun playGreeting(): Boolean {
        val words = request.greeting.takeIf { it.isNotEmpty() }?.let { PcmAudio.parseWav(it)?.toMono() }
        if (request.greeting.isNotEmpty() && words == null) DaemonLog.warn("Greeting is not a usable WAV; beep only")
        val rate = words?.sampleRate ?: BEEP_RATE
        val parts = buildList {
            add(PcmAudio.silence(rate, LEAD_IN_MILLIS))
            if (words != null) {
                add(words)
                add(PcmAudio.silence(rate, GAP_MILLIS))
            }
            add(PcmAudio.tone(rate, BEEP_HZ, BEEP_MILLIS, BEEP_AMPLITUDE))
            add(PcmAudio.silence(rate, TAIL_MILLIS))
        }
        return try {
            player.play(request.route, parts)
        } catch (e: Throwable) {
            DaemonLog.error("Greeting for $id failed", e)
            problem = Fault.GreetingFailed
            false
        }
    }

    private fun openCapture(source: Int): CallCapture? {
        val ender = MessageEndDetector(request.maxMillis.toLong(), request.silenceMillis.toLong())
        val attempt = CallCapture(id, directory, source, listOf(AudioFormat.CHANNEL_IN_MONO), ender)
        val opened = runCatching { attempt.start() }
            .onFailure { DaemonLog.warn("Source $source unavailable: $it") }
            .isSuccess
        if (!opened) {
            if (source == MediaRecorder.AudioSource.VOICE_CALL) problem = Fault.AudioUnavailable
            return null
        }
        detector = ender
        capture = attempt
        if (cancelled) {
            // stop() gave up waiting for this thread; close what it could not see.
            attempt.stop()
            discardFile()
            return null
        }
        return attempt
    }

    private companion object {
        const val LEAD_IN_MILLIS = 1_000
        const val GAP_MILLIS = 400
        const val TAIL_MILLIS = 150
        const val BEEP_HZ = 1_000
        const val BEEP_MILLIS = 450

        /** About -18 dBFS, the level of speech: the uplink plays at full volume. */
        const val BEEP_AMPLITUDE = 4_000
        const val BEEP_RATE = 48_000
        const val POLL_MILLIS = 100L
        const val JOIN_MILLIS = 5_000L
        const val SILENT_SOURCE_MILLIS = 2_000L
    }
}
