package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.recording.AssistantProblem
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import org.junit.Assert.assertEquals
import org.junit.Test

class ProblemsTest {
    @Test
    fun `a recording that did not start says why`() {
        assertEquals(RecordingProblem.RecorderNotRunning, (null as Fault?).toStartProblem())
        assertEquals(RecordingProblem.AudioUnavailable, Fault.AudioUnavailable.toStartProblem())
        assertEquals(RecordingProblem.CouldNotStart, Fault.Busy.toStartProblem())
        assertEquals(RecordingProblem.CouldNotStart, Fault.Failed.toStartProblem())
    }

    @Test
    fun `a recording that did not finish says why`() {
        assertEquals(RecordingProblem.CouldNotFinish, (null as Fault?).toFinishProblem())
        assertEquals(RecordingProblem.CouldNotFinish, Fault.RecordingStopped.toFinishProblem())
        assertEquals(RecordingProblem.AudioUnavailable, Fault.AudioUnavailable.toFinishProblem())
    }

    @Test
    fun `an assistant failure says why`() {
        assertEquals(AssistantProblem.RecorderNotRunning, (null as Fault?).toAssistantProblem())
        assertEquals(AssistantProblem.NoPlayRoute, Fault.NoPlayRoute.toAssistantProblem())
        assertEquals(AssistantProblem.GreetingFailed, Fault.GreetingFailed.toAssistantProblem())
        assertEquals(AssistantProblem.RecordingStopped, Fault.RecordingStopped.toAssistantProblem())
        assertEquals(AssistantProblem.AudioUnavailable, Fault.AudioUnavailable.toAssistantProblem())
        assertEquals(AssistantProblem.CouldNotStart, Fault.BadRequest.toAssistantProblem())
        assertEquals(AssistantProblem.Failed, Fault.Failed.toAssistantProblem())
    }
}
