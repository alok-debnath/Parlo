package io.github.alokdebnath.parlo.recorder.daemon

/** A running recording of a whole call. */
internal interface CaptureSession {
    val id: String
    val elapsedMillis: Long
    val peakLevel: Int

    fun stop(): StopResult
}

/** A running message session of the call assistant. */
internal interface AnswerSession {
    /** True from start until [stop]. */
    val isActive: Boolean

    fun status(): AnswerStatus

    /** Idempotent: later calls return the first result. */
    fun stop(): StopResult
}

/**
 * Which recording or message session the daemon has, and the rules between them: one at a time,
 * and a finished message session's result stays available to [stop] and [answerStatus] until the
 * next [start] or [answer]. Free of Android, so the rules are unit tested.
 */
internal class SessionManager(
    private val openCapture: (String) -> CaptureSession,
    private val openAnswer: (AnswerRequest) -> AnswerSession,
    private val routeProblem: (Byte) -> Fault = { Fault.None },
    /** Mutes or unmutes the call's playback; false when it could not be done. */
    private val setCallMuted: (Boolean) -> Boolean = { true },
) {
    private var capture: CaptureSession? = null
    private var answerer: AnswerSession? = null

    private var leaving = false
    private var finishing = false

    /** Whether this daemon has the call muted. Guarded by the monitor with every change to it. */
    private var muted = false

    /** Changes the mute only when it differs, so a normal call's audio is never touched. Needs the monitor. */
    private fun setMuted(want: Boolean): Boolean {
        if (muted == want) return true
        return setCallMuted(want).also { if (it) muted = want }
    }

    /**
     * Claims the daemon for a handover: [Fault.Busy] while a session runs, else [Fault.None], after
     * which [start] and [answer] refuse too, so nothing begins that the exit would cut off. Pair
     * with [cancelHandoff] if the handover does not happen.
     */
    @Synchronized
    fun beginHandoff(): Fault {
        if (leaving || isBusy) return Fault.Busy
        leaving = true
        return Fault.None
    }

    @Synchronized
    fun cancelHandoff() {
        leaving = false
    }

    /** True while a recording or message session runs; the heartbeat watcher uses it. */
    @get:Synchronized
    val isBusy: Boolean get() = capture != null || answerer?.isActive == true

    @Synchronized
    fun start(id: String): Fault {
        if (!Protocol.isValidId(id)) return Fault.BadRequest
        if (!finishing && capture?.id == id) return Fault.None
        if (leaving || isBusy) return Fault.Busy
        if (answerer != null) {
            answerer = null
            setMuted(false)
        }
        return runCatching { openCapture(id) }.fold(
            onSuccess = {
                capture = it
                Fault.None
            },
            onFailure = {
                DaemonLog.error("Could not start $id", it)
                it.toFault()
            },
        )
    }

    @Synchronized
    fun answer(request: AnswerRequest): Fault {
        if (!Protocol.isValidId(request.id)) return Fault.BadRequest
        if (leaving || isBusy) return Fault.Busy
        if (request.maxMillis !in MIN_MESSAGE_MILLIS..MAX_MESSAGE_MILLIS || request.silenceMillis < 1) {
            return Fault.BadRequest
        }
        routeProblem(request.route).let { if (it != Fault.None) return it }
        // Silent from the first word, before the greeting starts. A phone that refuses the mute
        // still takes the message.
        setMuted(true)
        return runCatching { openAnswer(request) }.fold(
            onSuccess = {
                answerer = it
                Fault.None
            },
            onFailure = {
                setMuted(false)
                it.toFault()
            },
        )
    }

    /**
     * Ends the recording or the message session, whichever ran last. Asking again after a message
     * session returns its result again. The slow part runs outside the lock, so status requests
     * are never held up.
     */
    fun stop(shouldStop: () -> Boolean = { true }): StopResult {
        val session: AnswerSession?
        val recording: CaptureSession?
        synchronized(this) {
            // Recheck the watchdog deadline while choosing the session, so a stale timeout
            // cannot stop a new call that started between the check and the lock.
            if (!shouldStop()) return StopResult(false, "", 0, 0, 0, Fault.NotRecording)
            session = answerer
            recording = capture.takeIf { session == null }
            if (recording != null) finishing = true
        }
        // Restored however the message ended, also when the app is gone. Under the monitor, and
        // only if no newer session took over meanwhile, so it can't undo that one's mute.
        return session?.stop()?.also { synchronized(this) { if (answerer === session) setMuted(false) } }
            ?: recording?.let {
                // Keep the slot through muxer finalization. A handoff exits the process.
                try {
                    it.stop()
                } finally {
                    synchronized(this) {
                        if (capture === it) {
                            capture = null
                            finishing = false
                        }
                    }
                }
            }
            ?: StopResult(false, "", 0, 0, 0, Fault.NotRecording)
    }

    /**
     * Plays the caller ([on]) or silences them again, while a message is being taken. The state is
     * checked and the mute changed under the same monitor as [stop]'s unmute, so a late "silence"
     * can't follow it. A message that is over (Done) stays unmuted.
     */
    @Synchronized
    fun listen(on: Boolean): Fault {
        val current = answerer
        if (current?.isActive != true || current.status().phase == AnswerPhase.Done) return Fault.NotRecording
        return if (setMuted(!on)) Fault.None else Fault.Failed
    }

    /** The message of [session] is over by itself: the call gets its sound back at once. */
    @Synchronized
    fun messageEnded(session: AnswerSession) {
        if (answerer === session) setMuted(false)
    }

    @Synchronized
    fun status(): DaemonStatus {
        val current = capture
        return DaemonStatus(current?.id, current?.elapsedMillis ?: 0, current?.peakLevel ?: 0)
    }

    fun answerStatus(): AnswerStatus {
        val current = synchronized(this) { answerer }
        return current?.status() ?: AnswerStatus.IDLE
    }

    companion object {
        const val MIN_MESSAGE_MILLIS = 1_000
        const val MAX_MESSAGE_MILLIS = 600_000
    }
}
