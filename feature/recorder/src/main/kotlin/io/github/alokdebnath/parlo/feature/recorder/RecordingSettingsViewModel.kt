package io.github.alokdebnath.parlo.feature.recorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.recorder.RecorderAvailability
import io.github.alokdebnath.parlo.core.recorder.RecorderManager
import io.github.alokdebnath.parlo.core.recorder.RecorderRoute
import io.github.alokdebnath.parlo.core.recorder.RecorderState
import io.github.alokdebnath.parlo.core.recorder.RestoreRecordings
import io.github.alokdebnath.parlo.core.recorder.RestoreResult
import io.github.alokdebnath.parlo.core.recorder.RouteOption
import io.github.alokdebnath.parlo.core.recorder.SetupFacts
import io.github.alokdebnath.parlo.core.recorder.SetupPhase
import io.github.alokdebnath.parlo.core.recorder.SetupStep
import io.github.alokdebnath.parlo.core.recorder.routeOptions
import io.github.alokdebnath.parlo.core.recorder.setupPhase
import io.github.alokdebnath.parlo.core.recorder.shouldAutoStart
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RecordingSettingsUiState(
    val recorder: RecorderState = RecorderState(),
    val settings: RecordingSettings = RecordingSettings(),
    /** What the setup guide last read from the phone; null until the first read is in. */
    val facts: SetupFacts? = null,
    /** A step's own action is under way (waiting for the root app or Shizuku's prompt). */
    val busyStep: SetupStep? = null,
    /** The user opened the method picker over a working setup; nothing is changed until they pick one. */
    val changingRoute: Boolean = false,
    val assistantEnabled: Boolean = false,
    val assistantRingSeconds: Int = 0,
    val restore: RestoreStatus = RestoreStatus.Idle,
) {
    /** True while the recorder runs, started by the way chosen. */
    val running: Boolean
        get() = facts?.running == true && recorder.availability == RecorderAvailability.Running && recorder.setUp

    /** What the top of the page shows; null until the phone has been read, so nothing jumps. */
    val phase: SetupPhase?
        get() = facts?.let { setupPhase(recorder.route, it.copy(running = running)) }

    val routes: List<RouteOption> get() = facts?.let(::routeOptions).orEmpty()

    val starting: Boolean get() = recorder.availability == RecorderAvailability.Starting
}

sealed interface RestoreStatus {
    data object Idle : RestoreStatus

    data object Running : RestoreStatus

    /** [permanent]: the system will not ask again, only the app's settings page can grant it. */
    data class Denied(val permanent: Boolean) : RestoreStatus

    data object Failed : RestoreStatus

    data class Done(val result: RestoreResult) : RestoreStatus
}

/** What the guide reads from the phone, plus the step actions in progress. */
private data class GuideState(
    val facts: SetupFacts? = null,
    val busyStep: SetupStep? = null,
    val changingRoute: Boolean = false,
)

@HiltViewModel
class RecordingSettingsViewModel @Inject constructor(
    private val recorder: RecorderManager,
    private val settings: SettingsRepository,
    private val restoreRecordings: RestoreRecordings,
) : ViewModel() {
    private val guide = MutableStateFlow(GuideState())
    private val restore = MutableStateFlow<RestoreStatus>(RestoreStatus.Idle)
    private var watching: Job? = null

    val uiState: StateFlow<RecordingSettingsUiState> =
        combine(
            recorder.state,
            settings.recordingSettings,
            guide,
            settings.callAssistantSettings,
            restore,
        ) { recorderState, recording, guideState, assistant, restoreStatus ->
            RecordingSettingsUiState(
                recorder = recorderState,
                settings = recording,
                facts = guideState.facts,
                busyStep = guideState.busyStep,
                changingRoute = guideState.changingRoute,
                assistantEnabled = assistant.enabled,
                assistantRingSeconds = assistant.ringSeconds,
                restore = restoreStatus,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingSettingsUiState())

    init {
        // A problem belongs to the step it happened on: once that step is behind the user, it goes.
        viewModelScope.launch {
            uiState.map { (it.phase as? SetupPhase.Steps)?.current }.distinctUntilChanged().collect {
                recorder.clearProblem()
            }
        }
        // The last step needs no tap: start the recorder as soon as everything before it is done.
        viewModelScope.launch {
            uiState.collect { state ->
                val phase = state.phase ?: return@collect
                // Only while the page is on screen, from facts read just now.
                if (watching?.isActive != true) return@collect
                val failed = state.recorder.problem != null
                if (state.busyStep == null && !state.changingRoute && shouldAutoStart(phase, state.starting, failed)) {
                    startForSetup()
                }
            }
        }
    }

    /**
     * Reads the phone every few seconds while the page is on screen, so each step ticks itself off
     * as soon as the user has done it in system Settings or another app. [stop] ends it.
     */
    fun watch() {
        if (watching?.isActive == true) return
        watching = viewModelScope.launch {
            while (isActive) {
                readFacts()
                delay(WATCH_MILLIS)
            }
        }
    }

    fun stop() {
        watching?.cancel()
        watching = null
    }

    private suspend fun readFacts() {
        val facts = recorder.setupFacts()
        guide.update { it.copy(facts = facts) }
    }

    /** Opens the method picker. Nothing is saved, so closing it leaves the recorder as it was. */
    fun changeMethod() {
        guide.update { it.copy(changingRoute = true) }
    }

    /** Closes the method picker and keeps the current method. */
    fun keepMethod() {
        guide.update { it.copy(changingRoute = false) }
    }

    /** A method was picked: the current one just closes the picker, another one becomes the chosen way. */
    fun chooseRoute(route: RecorderRoute) {
        val changing = guide.value.changingRoute
        guide.update { it.copy(changingRoute = false) }
        if (changing && route == recorder.state.value.route) return
        viewModelScope.launch {
            recorder.chooseRoute(route)
            readFacts()
        }
    }

    /** The current step's main action, for the steps Parlo does itself (the rest open other screens). */
    fun runStep(step: SetupStep) {
        if (guide.value.busyStep != null) return
        guide.update { it.copy(busyStep = step) }
        viewModelScope.launch {
            try {
                when (step) {
                    SetupStep.AllowRoot -> recorder.requestRootAccess()
                    SetupStep.AllowShizuku -> recorder.requestShizukuPermission()
                    SetupStep.StartRecorder -> startForSetup()
                    else -> Unit
                }
                readFacts()
            } finally {
                guide.update { it.copy(busyStep = null) }
            }
        }
    }

    /** "Try again" after a failed start: forgets the failure so the start runs. */
    fun retry() {
        recorder.clearProblem()
        runStep(SetupStep.StartRecorder)
    }

    private suspend fun startForSetup() {
        recorder.startForSetup(settings.recordingSettings.first().mode == RecorderMode.KeepRunning)
        readFacts()
    }

    /** The audio permission was refused; [permanent] when the system will not ask again. */
    fun restoreDenied(permanent: Boolean) {
        restore.value = RestoreStatus.Denied(permanent)
    }

    /** Hides the result of the last restore. */
    fun clearRestore() {
        if (restore.value !is RestoreStatus.Running) restore.value = RestoreStatus.Idle
    }

    /** Adds back recordings and voice messages found in shared storage; needs the audio permission. */
    fun restore() {
        if (restore.value == RestoreStatus.Running) return
        restore.value = RestoreStatus.Running
        viewModelScope.launch {
            restore.value = try {
                RestoreStatus.Done(restoreRecordings())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RestoreStatus.Failed
            }
        }
    }

    fun update(transform: (RecordingSettings) -> RecordingSettings) {
        viewModelScope.launch { settings.updateRecordingSettings(transform) }
    }

    private companion object {
        /** Gentle enough to cost nothing, quick enough that a step seems to tick itself. */
        const val WATCH_MILLIS = 1_500L
    }
}
