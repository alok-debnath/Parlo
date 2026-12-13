package io.github.alokdebnath.parlo.core.recorder

import androidx.annotation.StringRes
import io.github.alokdebnath.parlo.core.recording.AssistantProblem
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.recorder.daemon.Fault

/** What the user is told when the daemon refuses to start a recording; null is no answer from it. */
internal fun Fault?.toStartProblem(): RecordingProblem = when (this) {
    null -> RecordingProblem.RecorderNotRunning
    Fault.AudioUnavailable -> RecordingProblem.AudioUnavailable
    else -> RecordingProblem.CouldNotStart
}

/** What the user is told when a recording could not be finished; null is no answer from the daemon. */
internal fun Fault?.toFinishProblem(): RecordingProblem =
    if (this == Fault.AudioUnavailable) RecordingProblem.AudioUnavailable else RecordingProblem.CouldNotFinish

/** What the user is told when the daemon could not start or carry on taking a message; null is no answer. */
internal fun Fault?.toAssistantProblem(): AssistantProblem = when (this) {
    null -> AssistantProblem.RecorderNotRunning
    Fault.AudioUnavailable -> AssistantProblem.AudioUnavailable
    Fault.RecordingStopped -> AssistantProblem.RecordingStopped
    Fault.GreetingFailed -> AssistantProblem.GreetingFailed
    Fault.NoPlayRoute -> AssistantProblem.NoPlayRoute
    Fault.Busy, Fault.BadRequest -> AssistantProblem.CouldNotStart
    else -> AssistantProblem.Failed
}

/** The words for an assistant problem, as the missed-call notification shows them. */
@StringRes
internal fun AssistantProblem.message(): Int = when (this) {
    AssistantProblem.RecorderNotRunning -> R.string.core_recorder_assistant_problem_not_running
    AssistantProblem.CouldNotStart -> R.string.core_recorder_assistant_problem_start
    AssistantProblem.NoPlayRoute -> R.string.core_recorder_assistant_problem_route
    AssistantProblem.MuteFailed -> R.string.core_recorder_assistant_problem_mute
    AssistantProblem.LostContact -> R.string.core_recorder_assistant_problem_contact
    AssistantProblem.GreetingFailed -> R.string.core_recorder_assistant_problem_greeting
    AssistantProblem.AudioUnavailable -> R.string.core_recorder_assistant_problem_audio
    AssistantProblem.RecordingStopped -> R.string.core_recorder_assistant_problem_stopped
    AssistantProblem.CouldNotCopy -> R.string.core_recorder_assistant_problem_copy
    AssistantProblem.CouldNotSave -> R.string.core_recorder_assistant_problem_save
    AssistantProblem.Failed -> R.string.core_recorder_assistant_problem_failed
}
