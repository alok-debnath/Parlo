package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private var recordedCall: OngoingCall? = null
    private var recordingId: String? = null
    private val decided = mutableSetOf<String>()
    private var heartbeat: Job? = null
    private lateinit var scope: CoroutineScope

    private val directory by lazy { File(context.filesDir, "recordings").apply { mkdirs() } }

    /** Starts following calls in [scope]; call from the InCallService. */
    override fun attach(scope: CoroutineScope) {
        this.scope = scope
        scope.launch { collectLeftovers() }
        scope.launch { calls.state.collect(::onCallsChanged) }
    }

    /** The Record button: starts or stops recording [callId]. */
    override fun toggle(callId: String) {
        scope.launch {
            if (_active.value?.callId == callId) {
                stop()
            } else {
                calls.state.value.call(callId)?.let { start(it) }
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

    private suspend fun start(call: OngoingCall) = lock.withLock {
        if (recordedCall != null || call.isEmergency || assistant.isHandling(call.id)) return@withLock
        if (!recorder.ensureRunning()) {
            _lastError.value = RecordingProblem.RecorderNotRunning
            return@withLock
        }
        val id = "call_${System.currentTimeMillis()}"
        var fault = recorder.startRecording(id)
        if (fault == Fault.Busy || fault == null) {
            // A daemon that is handing over to a newer build refuses, then goes: give it a moment.
            delay(HANDOVER_RETRY_MILLIS)
            if (recorder.ensureRunning()) fault = recorder.startRecording(id)
        }
        if (fault != Fault.None) {
            _lastError.value = fault.toStartProblem()
            Log.w(TAG, "Recording didn't start: $fault")
            return@withLock
        }
        recordedCall = call
        recordingId = id
        _active.value = ActiveRecording(call.id, System.currentTimeMillis())
        _lastError.value = null
        heartbeat = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_MILLIS)
                recorder.status()
            }
        }
    }

    private suspend fun stop() = lock.withLock {
        val call = recordedCall ?: return@withLock
        val id = recordingId ?: return@withLock
        recordedCall = null
        recordingId = null
        _active.value = null
        heartbeat?.cancel()
        val result = recorder.stopRecording()
        if (result == null || !result.ok) {
            _lastError.value = result?.fault.toFinishProblem()
            return@withLock
        }
        if (result.peakLevel == 0) _lastError.value = RecordingProblem.Silent
        save(id, call, result.durationMillis)
    }

    private suspend fun save(id: String, call: OngoingCall, durationMillis: Long) {
        val file = File(directory, "$id.m4a")
        if (!recorder.fetch(id, file)) {
            _lastError.value = RecordingProblem.CouldNotCopy
            return
        }
        val startedAt = Instant.fromEpochMilliseconds(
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
    }

    /**
     * Files the daemon finished while Parlo was not around to collect them (the app was killed
     * mid-call and the daemon's heartbeat timeout closed the recording).
     */
    private suspend fun collectLeftovers() {
        if (!recorder.refresh()) return
        // Only calls: messages left with the assistant (vm_…) are the assistant's to collect.
        recorder.leftovers().filter { it.startsWith("call_") }.forEach { id ->
            val file = File(directory, "$id.m4a")
            if (!recorder.fetch(id, file)) return@forEach
            val started = id.removePrefix("call_").toLongOrNull() ?: file.lastModified()
            val startedAt = Instant.fromEpochMilliseconds(started)
            val duration = (file.lastModified() - started).coerceAtLeast(0).milliseconds
            store(file, startedAt, duration, number = "", CallDirection.Incoming, contactName = null)
        }
    }

    private companion object {
        const val TAG = "CallRecorder"
        const val HEARTBEAT_MILLIS = 30_000L
        const val HANDOVER_RETRY_MILLIS = 1_500L
    }
}
