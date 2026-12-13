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
) {
    private var capture: CaptureSession? = null
    private var answerer: AnswerSession? = null

    /** True while a recording or message session runs; the heartbeat watcher uses it. */
    @get:Synchronized
    val isBusy: Boolean get() = capture != null || answerer?.isActive == true

    @Synchronized
    fun start(id: String): Fault {
        if (!Protocol.isValidId(id)) return Fault.BadRequest
        if (capture != null || answerer?.isActive == true) return Fault.Busy
        answerer = null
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
        if (capture != null || answerer?.isActive == true) return Fault.Busy
        if (request.maxMillis !in MIN_MESSAGE_MILLIS..MAX_MESSAGE_MILLIS || request.silenceMillis < 1) {
            return Fault.BadRequest
        }
        routeProblem(request.route).let { if (it != Fault.None) return it }
        return runCatching { openAnswer(request) }.fold(
            onSuccess = {
                answerer = it
                Fault.None
            },
            onFailure = { it.toFault() },
        )
    }

    /**
     * Ends the recording or the message session, whichever ran last. Asking again after a message
     * session returns its result again. The slow part runs outside the lock, so status requests
     * are never held up.
     */
    fun stop(): StopResult {
        val session: AnswerSession?
        val recording: CaptureSession?
        synchronized(this) {
            session = answerer
            recording = capture.takeIf { session == null }
            if (recording != null) capture = null
        }
        return session?.stop()
            ?: recording?.stop()
            ?: StopResult(false, "", 0, 0, 0, Fault.NotRecording)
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
