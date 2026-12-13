package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.archive.RecordingArchive
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.ArchiveKind
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.AssistanceResult
import io.github.alokdebnath.parlo.core.recording.CallAssistance
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.CallVolumeKeeper
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The call assistant: answers a call the user let ring (or sent to it), has the recorder daemon
 * play a greeting and a beep into the call and record the caller, ends the call and saves the
 * message under `filesDir/voicemail`, then publishes it to shared storage. The logic is in
 * [AssistantEngine]; this wires it to Parlo.
 *
 * Parlo is the InCallService, so it answers through Telecom; the daemon only plays and records
 * audio. The microphone is muted for the whole exchange so the caller never hears the room.
 *
 * Message sessions run in an application-wide scope, not the InCallService's, because Telecom
 * unbinds the service when the call ends, while the message still has to be saved.
 */
@Singleton
class CallAssistant @Inject constructor(
    @ApplicationContext context: Context,
    calls: CallController,
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
    callerInfo: CallerInfoRepository,
    messages: VoiceMessagesRepository,
    archive: RecordingArchive,
    greetings: GreetingSource,
    notifier: VoiceMessageNotifier,
    voicemailStatus: VoicemailStatusNotifier,
    callVolume: CallVolumeKeeper,
) : CallAssistance {
    private val sessionScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, error -> Log.e(TAG, "Assistant job failed", error) },
    )

    private val engine = AssistantEngine(
        calls = object : AssistantCalls {
            override val state: StateFlow<CallsState> = calls.state

            override fun answer(id: String) = calls.answer(id)

            override fun hangUp(id: String) = calls.hangUp(id)

            override fun setMuted(muted: Boolean) = calls.setMuted(muted)

            override fun setRoute(route: AudioRoute) = calls.setRoute(route)
        },
        daemon = object : AssistantDaemon {
            override suspend fun ensureRunning(): Boolean = recorder.ensureRunning(
                keepRunning = settings.recordingSettings.first().mode == RecorderMode.KeepRunning,
            )

            override suspend fun start(request: AnswerRequest): String? = recorder.startAnswering(request)

            override suspend fun status(): AnswerStatus? = recorder.answerStatus()

            override suspend fun stop(): StopResult? = recorder.stopRecording()

            override suspend fun fetch(id: String, target: File): Boolean = recorder.fetch(id, target)

            override suspend fun discard(id: String) {
                recorder.discard(id)
            }

            override suspend fun leftovers(): List<String> =
                if (recorder.refresh()) recorder.leftovers().filter { it.startsWith("vm_") } else emptyList()
        },
        settings = settings.callAssistantSettings,
        greeting = greetings::load,
        callerInfo = callerInfo::lookup,
        saveMessage = messages::add,
        knownPaths = { messages.knownLocations() },
        publish = { file, number, at ->
            archive.publish(file, ArchiveKind.Voicemail, ArchiveFileName(at, number, CallDirection.Incoming))
        },
        directory = File(context.filesDir, "voicemail"),
        sessionScope = sessionScope,
        volume = object : AssistantVolume {
            override val pending get() = callVolume.pending

            override fun lower() = callVolume.lower()

            override fun restore() = callVolume.restore()
        },
        log = { message, error -> Log.w(TAG, message, error) },
    )

    init {
        voicemailStatus.start(sessionScope)
        sessionScope.launch {
            engine.lastResult.filterNotNull().collect { result ->
                try {
                    notifier.notify(result)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not post the voice message notification", e)
                }
            }
        }
    }

    override val isSupported = true
    override val enabled: Flow<Boolean> = settings.callAssistantSettings.map { it.enabled }.distinctUntilChanged()
    override val carrierBackupOff: Flow<Boolean> = recorder.carrierBackupOff
    override val active: StateFlow<ActiveAssistance?> get() = engine.active
    override val lastError: StateFlow<String?> get() = engine.lastError
    override val lastResult: StateFlow<AssistanceResult?> get() = engine.lastResult

    /** True while the assistant has [callId], so the call recorder leaves it alone. */
    fun isHandling(callId: String): Boolean = engine.isHandling(callId)

    override fun attach(scope: CoroutineScope) = engine.attach(scope)

    override fun sendToAssistant(callId: String) = engine.sendToAssistant(callId)

    override fun takeOver(callId: String) = engine.takeOver(callId)

    override fun setListening(callId: String, on: Boolean) = engine.setListening(callId, on)

    private companion object {
        const val TAG = "CallAssistant"
    }
}
