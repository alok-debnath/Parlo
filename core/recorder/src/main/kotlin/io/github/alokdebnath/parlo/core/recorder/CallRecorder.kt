package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.archive.RecordingArchive
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.ArchiveKind
import io.github.alokdebnath.parlo.core.model.AutoRecord
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.model.isLive
import io.github.alokdebnath.parlo.core.model.samePhoneNumber
import io.github.alokdebnath.parlo.core.recording.ActiveRecording
import io.github.alokdebnath.parlo.core.recording.CallRecording
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.core.recording.ResumeAction
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Records calls: starts the daemon recording when a call connects and the user's rules (or the
 * Record button) say so, stops when that call ends, then collects the file into app storage,
 * publishes it to shared storage (see [RecordingArchive]) and adds it to the recordings library.
 *
 * Runs for as long as [ParloInCallService][attach] is bound, which is for every call.
 */
@Singleton
class CallRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val calls: CallController,
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
    private val callerInfo: CallerInfoRepository,
    private val recordings: RecordingsRepository,
    private val archive: RecordingArchive,
    private val assistant: CallAssistant,
) : CallRecording {
    override val isSupported = true

    private val _active = MutableStateFlow<ActiveRecording?>(null)
    override val active: StateFlow<ActiveRecording?> = _active.asStateFlow()

    private val _lastError = MutableStateFlow<RecordingProblem?>(null)

    /** Why the last recording could not start or be saved; null once one succeeds. */
    override val lastError: StateFlow<RecordingProblem?> = _lastError.asStateFlow()

    override val paused: Flow<Boolean> =
        recorder.state.map { it.availability.isPaused }.distinctUntilChanged()

    override val resumeAction: Flow<ResumeAction> =
        combine(recorder.state, recorder.shizukuRunning) { state, shizuku ->
            resumeAction(state.route, shizuku, state.selfRecovers)
        }
            .distinctUntilChanged()

    override suspend fun refreshStatus() {
        recorder.refresh()
    }

    override suspend fun resume(): Boolean = recorder.ensureRunning()

    private val lock = Mutex()
    private val transfers = Mutex()
    private var recordedCall: OngoingCall? = null

    @Volatile private var recordingId: String? = null
    private val decided = mutableSetOf<String>()
    private var heartbeat: Job? = null
    private lateinit var scope: CoroutineScope

    private val directory by lazy { File(context.filesDir, "recordings").apply { mkdirs() } }

    private val pendingCalls by lazy { PendingCalls(directory) }

    private suspend fun remember(id: String, call: OngoingCall) = withContext(Dispatchers.IO) {
        val time = checkNotNull(call.connectedAtMillis)
        pendingCalls.remember(id, ArchiveFileName(Instant.fromEpochMilliseconds(time), call.number, call.direction))
    }

    /** Starts following calls in [scope]; call from the InCallService. */
    override fun attach(scope: CoroutineScope) {
        this.scope = scope
        scope.launch(Dispatchers.IO) {
            guarded {
                // Start an already authorised route during ringing or dialling. Only START
                // opens audio, and that still requires an active call and a recording decision.
                if (settings.recordingSettings.first().autoRecord == AutoRecord.AllCalls && recorder.wantsAutoStart()) {
                    recorder.recoverInBackground()
                    collectLeftovers(recorder.state.value.availability == RecorderAvailability.Running)
                } else {
                    collectLeftovers(recorder.refresh())
                }
            }
        }
        scope.launch {
            try {
                calls.state.collect { state -> guarded { onCallsChanged(state) } }
            } finally {
                // Telecom can unbind before we observe the final disconnected snapshot.
                withContext(NonCancellable) {
                    if (this@CallRecorder.scope === scope) guarded { stop() }
                }
            }
        }
    }

    private suspend fun guarded(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Recording operation failed", e)
            _lastError.value = RecordingProblem.CouldNotFinish
        }
    }

    /** The Record button: starts or stops recording [callId]. */
    override fun toggle(callId: String) {
        scope.launch {
            guarded {
                if (_active.value?.callId == callId) {
                    stop()
                } else {
                    calls.state.value.call(callId)?.let { start(it) }
                }
            }
        }
    }

    private suspend fun onCallsChanged(state: CallsState) {
        val recorded = recordedCall
        if (recorded != null && state.call(recorded.id)?.isLive != true) {
            stop()
        }
        val live = state.calls.filter { it.isLive }.map { it.id }.toSet()
        decided.retainAll(live)
        val call = state.foreground ?: return
        if (call.state != CallState.Active || call.id in decided || recordedCall != null) return
        decided += call.id
        if (shouldAutoRecord(call, settings.recordingSettings.first())) start(call)
    }

    private suspend fun shouldAutoRecord(call: OngoingCall, rules: RecordingSettings): Boolean =
        when (rules.autoRecord) {
            AutoRecord.Off -> false
            AutoRecord.AllCalls -> true
            AutoRecord.UnsavedNumbers -> callerInfo.lookup(call.number).contactId == null
            AutoRecord.SelectedNumbers -> rules.selectedNumbers.any { samePhoneNumber(it, call.number) }
        }

    private suspend fun start(request: OngoingCall) = lock.withLock {
        val call = request.copy(connectedAtMillis = request.connectedAtMillis ?: System.currentTimeMillis())
        fun eligible(): Boolean {
            val current = calls.state.value.call(call.id) ?: return false
            return current.state == CallState.Active && !current.isEmergency && !assistant.isHandling(call.id)
        }
        if (recordedCall != null) return@withLock
        val id = "call_${System.currentTimeMillis()}"
        if (!eligible()) return@withLock
        var prepared = false
        val fault = startCapture(
            eligible = ::eligible,
            ensureRunning = recorder::ensureRunning,
            send = {
                if (!prepared) {
                    remember(id, call)
                    prepared = true
                }
                if (eligible()) recorder.startRecording(id) else Fault.NotRecording
            },
            ownsSession = { recorder.status()?.recordingId == id },
        )
        if (fault != Fault.None) {
            if (fault != null) withContext(Dispatchers.IO) { pendingCalls.forget(id) }
            if (!eligible()) return@withLock
            _lastError.value = fault.toStartProblem()
            Log.w(TAG, "Recording didn't start: $fault")
            return@withLock
        }
        recordedCall = call
        recordingId = id
        // A manual start runs beside the call observer, which may already have seen hangup.
        if (calls.state.value.call(call.id)?.isLive != true) {
            withContext(NonCancellable) { finish() }
            return@withLock
        }
        _active.value = ActiveRecording(call.id, System.currentTimeMillis())
        _lastError.value = null
        heartbeat = scope.launch {
            try {
                guarded { monitor(id, call, ::eligible) }
            } finally {
                if (isActive && recordedCall === call) {
                    lock.withLock {
                        if (recordedCall === call) {
                            recordingId = null
                            recordedCall = null
                            _active.value = null
                            _lastError.value = RecordingProblem.RecorderNotRunning
                        }
                    }
                }
            }
        }
    }

    private suspend fun monitor(first: String, call: OngoingCall, eligible: () -> Boolean) {
        var id = first
        var attempts = 0
        while (recordingId == id) {
            delay(HEARTBEAT_MILLIS)
            val status = confirmedStatus(recorder::status)
            if (status?.recordingId == id) continue
            if (!eligible()) continue
            var resumed = false
            while (canResumePart(status, attempts, recordingId == id && eligible())) {
                attempts++
                if (recorder.state.value.workingRoute == null) break
                if (!recorder.ensureRunning()) {
                    delay(1_000)
                    continue
                }
                val current = recorder.status() ?: continue
                if (current.recordingId == id) {
                    resumed = true
                    break
                }
                if (current.recordingId != null || recordingId != id || !eligible()) break
                val next = "call_${System.currentTimeMillis()}"
                remember(next, call)
                val result = startCapture(
                    eligible = { recordingId == id && eligible() },
                    ensureRunning = recorder::ensureRunning,
                    send = {
                        lock.withLock {
                            if (recordingId != id || !eligible()) return@withLock Fault.NotRecording
                            val reply = recorder.startRecording(next)
                            if (reply == Fault.None || (reply == null && recorder.status()?.recordingId == next)) {
                                recordingId = next
                                Fault.None
                            } else {
                                reply
                            }
                        }
                    },
                    ownsSession = { false },
                )
                if (result == Fault.None) {
                    id = next
                    resumed = true
                    scope.launch(Dispatchers.IO) { guarded { collectLeftovers(true) } }
                    break
                }
                if (result != null) withContext(Dispatchers.IO) { pendingCalls.forget(next) }
            }
            if (!resumed) return
        }
    }

    private suspend fun stop() = withContext(NonCancellable) {
        lock.withLock { finish() }
    }

    private suspend fun finish() {
        val call = recordedCall ?: return
        val id = recordingId ?: return
        recordedCall = null
        _active.value = null
        heartbeat?.cancel()
        try {
            withContext(Dispatchers.IO) {
                val result = recorder.stopRecording()
                if (result == null || !result.ok || result.id != id) {
                    _lastError.value = result?.fault.toFinishProblem()
                    return@withContext
                }
                if (result.peakLevel == 0) {
                    _lastError.value = RecordingProblem.Silent
                } else if (result.fault != Fault.None) {
                    _lastError.value = result.fault.toFinishProblem()
                }
                transfers.withLock { save(id, call, result.durationMillis) }
            }
        } finally {
            recordingId = null
        }
    }

    private suspend fun save(id: String, call: OngoingCall, durationMillis: Long) {
        val file = File(directory, "$id.m4a")
        if (!recorder.fetch(id, file)) {
            _lastError.value = RecordingProblem.CouldNotCopy
            return
        }
        val startedAt = pendingCalls.read(id)?.startedAt ?: Instant.fromEpochMilliseconds(
            call.connectedAtMillis ?: (file.lastModified() - durationMillis),
        )
        store(
            file,
            startedAt,
            durationMillis.milliseconds,
            call.number,
            call.direction,
            callerInfo.lookup(call.number).name,
        )
    }

    /** Publishes the collected [file] to shared storage and adds it to the recordings library. */
    private suspend fun store(
        file: File,
        startedAt: Instant,
        duration: Duration,
        number: String,
        direction: CallDirection,
        contactName: String?,
    ) {
        val sizeBytes = file.length()
        val location = archive.publish(file, ArchiveKind.Call, ArchiveFileName(startedAt, number, direction))
        recordings.add(
            Recording(
                id = 0,
                phoneNumber = number,
                contactName = contactName,
                direction = direction,
                startedAt = startedAt,
                duration = duration,
                location = location,
                sizeBytes = sizeBytes,
            ),
        )
        pendingCalls.forget(file.nameWithoutExtension)
    }

    /**
     * Files the daemon finished while Parlo was not around to collect them (the app was killed
     * mid-call and the daemon's heartbeat timeout closed the recording).
     */
    private suspend fun collectLeftovers(ready: Boolean) = transfers.withLock {
        val files = directory.listFiles().orEmpty()
        val pending = files.filter {
            it.isFile && it.extension == "m4a" && it.name.startsWith("call_")
        }
        val known = if (pending.isEmpty()) emptySet() else recordings.knownLocations()
        val remote = if (ready) recorder.leftovers().filterTo(mutableSetOf()) { it.startsWith("call_") } else emptySet()
        // A lost START reply can leave metadata without an audio file.
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        files.filter {
            it.extension == "pending" && it.lastModified() < cutoff && it.nameWithoutExtension !in remote &&
                it.nameWithoutExtension != recordingId && !File(directory, "${it.nameWithoutExtension}.m4a").exists()
        }.forEach { it.delete() }
        val local = pending.filter { it.path !in known }.map { it.nameWithoutExtension }
        for (id in (local + remote).distinct()) {
            val file = File(directory, "$id.m4a")
            if (id == recordingId || file.path in known) continue
            if (id in remote && !recorder.fetch(id, file)) continue
            val started = id.removePrefix("call_").toLongOrNull() ?: file.lastModified()
            val metadata = pendingCalls.read(id)
            val startedAt = metadata?.startedAt ?: Instant.fromEpochMilliseconds(started)
            // A transfer timestamps the copy now, potentially days after the call.
            val duration = runCatching {
                MediaMetadataRetriever().use {
                    it.setDataSource(file.path)
                    it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                }
            }.getOrNull() ?: 0L
            val number = metadata?.phoneNumber.orEmpty()
            store(
                file,
                startedAt,
                duration.milliseconds,
                number,
                metadata?.direction ?: CallDirection.Incoming,
                callerInfo.lookup(number).name,
            )
        }
    }

    private companion object {
        const val TAG = "CallRecorder"
        const val HEARTBEAT_MILLIS = 5_000L
    }
}

/** Recheck the call after every launch. A handoff can refuse START or lose its reply. */
internal suspend fun startCapture(
    eligible: () -> Boolean,
    ensureRunning: suspend () -> Boolean,
    send: suspend () -> Fault?,
    ownsSession: suspend () -> Boolean,
): Fault? {
    if (!eligible() || !ensureRunning()) return null
    val started = kotlin.time.TimeSource.Monotonic.markNow()
    var retries = 0
    while (eligible()) {
        // Once sent, finish the exchange even if the service is unbound during the reply.
        val fault = withContext(NonCancellable) {
            send() ?: if (ownsSession()) Fault.None else null
        }
        if (fault != Fault.Busy && (fault != null || retries > 0)) return fault
        if (retries++ >= 18) return fault
        val remaining = 18_000L - started.elapsedNow().inWholeMilliseconds
        val ready = withTimeoutOrNull(remaining) {
            repeat(4) {
                if (!eligible()) return@withTimeoutOrNull false
                delay(250)
            }
            eligible() && ensureRunning()
        }
        if (ready != true) return if (eligible()) fault else null
    }
    return null
}
