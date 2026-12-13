package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Greeting
import io.github.alokdebnath.parlo.core.model.UplinkRoute
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.model.isLive
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.AssistancePhase
import io.github.alokdebnath.parlo.core.recording.AssistanceResult
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.recorder.daemon.AnswerPhase
import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the engine needs from Telecom; [CallController][io.github.alokdebnath.parlo.core.telecom.CallController]. */
internal interface AssistantCalls {
    val state: StateFlow<CallsState>

    fun answer(id: String)

    fun hangUp(id: String)

    fun setMuted(muted: Boolean)
}

/** What the engine needs from the recorder daemon. */
internal interface AssistantDaemon {
    suspend fun ensureRunning(): Boolean

    suspend fun start(request: AnswerRequest): String?

    suspend fun status(): AnswerStatus?

    suspend fun stop(): StopResult?

    suspend fun fetch(id: String, target: File): Boolean

    suspend fun discard(id: String)

    /** Ids of messages the daemon finished but the app never collected. */
    suspend fun leftovers(): List<String>
}

/**
 * The call assistant's state machine, free of Android so its timing is unit tested.
 *
 * Two scopes matter. Following calls and ring timers live in the scope given to [attach], which is
 * the InCallService's and ends when Telecom unbinds it. A message session runs in [sessionScope],
 * which outlives the service: Telecom unbinds as the call ends, exactly when the message still has
 * to be fetched and saved.
 */
internal class AssistantEngine(
    private val calls: AssistantCalls,
    private val daemon: AssistantDaemon,
    private val settings: Flow<CallAssistantSettings>,
    private val greeting: suspend (Greeting) -> ByteArray,
    private val callerInfo: suspend (String) -> CallerInfo,
    private val saveMessage: suspend (VoiceMessage) -> Long,
    private val knownPaths: suspend () -> Set<String>,
    /** Moves a finished message to shared storage; returns its new location, or the file's path if that failed. */
    private val publish: suspend (File, String, Instant) -> String = { file, _, _ -> file.path },
    private val directory: File,
    private val sessionScope: CoroutineScope,
    private val log: (String, Throwable?) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _active = MutableStateFlow<ActiveAssistance?>(null)
    val active: StateFlow<ActiveAssistance?> = _active.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastResult = MutableStateFlow<AssistanceResult?>(null)
    val lastResult: StateFlow<AssistanceResult?> = _lastResult.asStateFlow()

    private val lock = Mutex()
    private val waiting = mutableMapOf<String, Job>()
    private val fired = mutableSetOf<String>()
    private lateinit var followScope: CoroutineScope

    @Volatile private var handledCallId: String? = null

    @Volatile private var tookOver = false

    @Volatile private var session: Job? = null

    /** True while the assistant has [callId], so the call recorder leaves it alone. */
    fun isHandling(callId: String): Boolean = handledCallId == callId

    fun attach(scope: CoroutineScope) {
        followScope = scope
        scope.launch {
            guarded("collect leftovers") {
                lock.withLock { recoverFiles() }
            }
        }
        scope.launch { calls.state.collect(::onCallsChanged) }
    }

    fun sendToAssistant(callId: String) {
        sessionScope.launch { takeMessage(callId) }
    }

    /** The user takes the call back. Ignored once the message is being saved. */
    fun takeOver(callId: String) {
        if (handledCallId != callId || _active.value?.phase == AssistancePhase.Saving) return
        tookOver = true
        session?.cancel()
    }

    private fun onCallsChanged(state: CallsState) {
        val ringing = state.calls.filter { it.state == CallState.Ringing && it.isLive }.map { it.id }.toSet()
        waiting.keys.filter { it !in ringing }.forEach { waiting.remove(it)?.cancel() }
        fired.retainAll(state.calls.filter { it.isLive }.map { it.id }.toSet())
        state.calls.filter { it.id in ringing && it.id !in waiting && it.id !in fired }.forEach { call ->
            if (AssistantRules.isAnswerable(call, otherLiveCalls(state, call.id))) {
                waiting[call.id] = followScope.launch { guarded("ring timer") { waitThenAnswer(call.id) } }
            }
        }
    }

    private suspend fun waitThenAnswer(callId: String) {
        val config = settings.first()
        if (!config.enabled) {
            fired += callId
            return
        }
        // Get the recorder and greeting ready while the phone rings, so answering is instant.
        val number = calls.state.value.call(callId)?.number.orEmpty()
        val ready = followScope.launch { guarded("prepare") { prepare(config.greetingFor(isContact(number))) } }
        delay(config.ringSeconds * MILLIS)
        ready.join()
        val state = calls.state.value
        val call = state.call(callId) ?: return
        val current = settings.first()
        if (AssistantRules.shouldAnswer(current, call, isContact(call.number), otherLiveCalls(state, callId))) {
            // This timer is about to see the call go active; take it out of the map first so
            // onCallsChanged does not cancel the very job that is answering.
            fired += callId
            waiting.remove(callId)
            sessionScope.launch { takeMessage(callId) }
        } else {
            fired += callId
        }
    }

    private suspend fun prepare(forCaller: Greeting) {
        daemon.ensureRunning()
        greeting(forCaller)
    }

    private suspend fun isContact(number: String) = callerInfo(number).contactId != null

    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Assistant: $what failed", e)
            _lastError.value = e.message ?: e.toString()
        }
    }

    private fun otherLiveCalls(state: CallsState, callId: String) =
        state.calls.any { it.id != callId && it.isLive && it.parentId == null }

    private suspend fun takeMessage(callId: String) {
        lock.lock()
        val run = SessionRun(callId)
        tookOver = false
        session = currentCoroutineContext()[Job]
        try {
            runSession(run)
        } catch (e: CancellationException) {
            if (!tookOver) throw e
        } catch (e: Exception) {
            log("Assistant failed", e)
            _lastError.value = e.message ?: e.toString()
        } finally {
            withContext(NonCancellable) { cleanUp(run) }
            lock.unlock()
        }
    }

    /** Everything one session has to undo or finish, however it ended. */
    private class SessionRun(val callId: String) {
        var number = ""
        var answered = false
        var daemonRunning = false
        var id = ""
        var wasMuted = false
        var muteChanged = false
        var savedId: Long? = null
    }

    private suspend fun runSession(run: SessionRun) {
        val config = settings.first()
        val call = calls.state.value.call(run.callId) ?: return
        run.number = call.number
        if (!AssistantRules.isAnswerable(call, otherLiveCalls(calls.state.value, run.callId))) return
        _active.value = ActiveAssistance(run.callId, AssistancePhase.Answering, now())
        if (!daemon.ensureRunning()) {
            // Nothing is answered yet: the call keeps ringing.
            _lastError.value = "The recorder is not running"
            return
        }
        val words = greeting(config.greetingFor(isContact(call.number)))
        // Look again and answer with no suspension between, so a user who just picked up is not muted.
        val state = calls.state.value
        val ringing = state.call(run.callId)
        if (ringing?.state != CallState.Ringing || otherLiveCalls(state, run.callId)) return
        handledCallId = run.callId
        run.wasMuted = state.audio.muted
        calls.answer(run.callId)
        run.answered = true
        if (!awaitActive(run.callId)) return
        // Mute only once connected, and make sure it took: otherwise the caller hears the room.
        calls.setMuted(true)
        run.muteChanged = true
        if (!awaitMuted()) {
            _lastError.value = "The microphone could not be muted"
            return
        }
        run.id = "vm_${now()}"
        val error = daemon.start(
            AnswerRequest(
                id = run.id,
                maxMillis = config.maxMessageSeconds * MILLIS.toInt(),
                silenceMillis = SILENCE_MILLIS,
                route = config.uplinkRoute.code(),
                greeting = words,
            ),
        )
        if (error != null) {
            _lastError.value = error
            log("Assistant could not start: $error", null)
            return
        }
        run.daemonRunning = true
        val last = followMessage(run.callId, config)
        _active.value = ActiveAssistance(run.callId, AssistancePhase.Saving, _active.value?.startedAtMillis ?: now())
        finish(run, last)
    }

    private suspend fun awaitActive(callId: String): Boolean = withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) {
        while (calls.state.value.call(callId)?.state != CallState.Active) {
            if (calls.state.value.call(callId)?.isLive != true) return@withTimeoutOrNull false
            delay(POLL_MILLIS)
        }
        true
    } == true

    private suspend fun awaitMuted(): Boolean = withTimeoutOrNull(MUTE_TIMEOUT_MILLIS) {
        while (!calls.state.value.audio.muted) delay(MUTE_POLL_MILLIS)
        true
    } == true

    /** Polls the daemon until the message is over or the call ends; returns the last status seen. */
    private suspend fun followMessage(callId: String, config: CallAssistantSettings): AnswerStatus? {
        var last: AnswerStatus? = null
        val deadline = now() + (config.maxMessageSeconds + GREETING_ALLOWANCE_SECONDS) * MILLIS
        while (now() < deadline) {
            val state = calls.state.value
            // The user went on to another call: give the line back.
            if (state.call(callId)?.isLive != true || otherLiveCalls(state, callId)) break
            val status = daemon.status()
            if (status == null) {
                _lastError.value = "Lost contact with the recorder"
                break
            }
            last = status
            when (status.phase) {
                AnswerPhase.Greeting -> setPhase(callId, AssistancePhase.Greeting)
                AnswerPhase.Recording -> setPhase(callId, AssistancePhase.Recording)
                AnswerPhase.Done, AnswerPhase.Stopped, AnswerPhase.Idle -> break
            }
            delay(POLL_MILLIS)
        }
        return last
    }

    private fun setPhase(callId: String, phase: AssistancePhase) = _active.value?.let {
        if (it.callId == callId && it.phase != phase) _active.value = it.copy(phase = phase)
    }

    /** Closes the daemon's file and saves the message if the caller said something. */
    private suspend fun finish(run: SessionRun, seen: AnswerStatus?) {
        val result = daemon.stop()
        run.daemonRunning = false
        val status = daemon.status() ?: seen
        if (status != null && status.problem.isNotEmpty()) _lastError.value = status.problem
        val speech = status?.speechMillis ?: 0
        if (result == null || !AssistantRules.keepMessage(speech, result.ok)) {
            if (result?.ok == true) daemon.discard(run.id)
            return
        }
        val file = File(directory.apply { mkdirs() }, "${run.id}.m4a")
        if (!daemon.fetch(run.id, file)) {
            _lastError.value = "The message could not be copied from the recorder"
            return
        }
        run.savedId = store(file, run.number, run.id, result.durationMillis)
        if (run.savedId != null) _lastError.value = null
    }

    /**
     * Publishes [file] and saves a row for it. If the row cannot be saved the private copy goes,
     * so nothing is orphaned; a published copy stays in shared storage and Restore finds it.
     */
    private suspend fun store(file: File, number: String, id: String, durationMillis: Long): Long? = try {
        val receivedAt = Instant.fromEpochMilliseconds(id.removePrefix("vm_").toLongOrNull() ?: file.lastModified())
        val sizeBytes = file.length()
        saveMessage(
            VoiceMessage(
                id = 0,
                phoneNumber = number,
                contactName = callerInfo(number).name,
                receivedAt = receivedAt,
                duration = durationMillis.milliseconds,
                location = publish(file, number, receivedAt),
                sizeBytes = sizeBytes,
                isNew = true,
            ),
        )
    } catch (e: Exception) {
        log("Could not save the message", e)
        _lastError.value = "The message could not be saved"
        file.delete()
        null
    }

    /** Runs however a session ended, even when cancelled: stop the daemon, hang up, unmute. */
    private suspend fun cleanUp(run: SessionRun) {
        if (run.daemonRunning) {
            // Cancelled or failed mid-message: close the daemon's file so it does not run on.
            daemon.stop()
            daemon.discard(run.id)
        }
        if (run.answered && !tookOver && calls.state.value.call(run.callId)?.isLive == true) {
            calls.hangUp(run.callId)
        }
        if (run.muteChanged) calls.setMuted(run.wasMuted)
        if (run.answered && !tookOver) _lastResult.value = AssistanceResult(run.callId, run.number, run.savedId)
        _active.value = null
        handledCallId = null
        session = null
    }

    /**
     * Collects what an earlier session left behind: messages the daemon finished after the app
     * died, and files here with no database row. Callers and durations are unknown for these.
     */
    private suspend fun recoverFiles() {
        directory.mkdirs()
        daemon.leftovers().forEach { id ->
            val file = File(directory, "$id.m4a")
            if (!file.exists() && daemon.fetch(id, file)) log("Collected $id from the recorder", null)
        }
        val known = knownPaths()
        directory.listFiles().orEmpty().forEach { file ->
            when {
                file.extension == "part" -> file.delete()

                file.extension == "m4a" && file.path !in known ->
                    store(file, "", file.nameWithoutExtension, 0)
            }
        }
    }

    private companion object {
        const val MILLIS = 1_000L
        const val POLL_MILLIS = 500L
        const val MUTE_POLL_MILLIS = 100L
        const val MUTE_TIMEOUT_MILLIS = 1_500L
        const val ANSWER_TIMEOUT_MILLIS = 10_000L

        /** How long a caller may pause before the message counts as finished. */
        const val SILENCE_MILLIS = 3_000

        /** Time for the greeting and beep on top of the longest message. */
        const val GREETING_ALLOWANCE_SECONDS = 30
    }
}

internal fun UplinkRoute.code(): Byte = when (this) {
    UplinkRoute.Auto -> Protocol.ROUTE_AUTO
    UplinkRoute.InCallMusic -> Protocol.ROUTE_IN_CALL_MUSIC
    UplinkRoute.CallScreening -> Protocol.ROUTE_CALL_SCREENING
}
