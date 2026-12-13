package io.github.alokdebnath.parlo.feature.recents

import io.github.alokdebnath.parlo.core.data.updates.AppUpdate
import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import io.github.alokdebnath.parlo.core.recording.ResumeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsNoticeTest {
    @Test
    fun `nothing to show when nothing needs the user`() {
        assertTrue(recentsNotices(RecentsNoticeInput()).isEmpty())
    }

    @Test
    fun `stopped recorder shows the recording card`() {
        assertEquals(
            listOf(RecentsNotice.RecordingPaused(voicemailToo = false, starting = false)),
            recentsNotices(RecentsNoticeInput(recorderStopped = true)),
        )
    }

    @Test
    fun `assistant on merges voicemail into the same card`() {
        assertEquals(
            listOf(RecentsNotice.RecordingPaused(voicemailToo = true, starting = false)),
            recentsNotices(RecentsNoticeInput(recorderStopped = true, assistantEnabled = true)),
        )
    }

    @Test
    fun `carrier voicemail off is flagged only with the assistant on`() {
        assertEquals(
            listOf(RecentsNotice.RecordingPaused(voicemailToo = true, starting = false, noCarrierBackup = true)),
            recentsNotices(
                RecentsNoticeInput(recorderStopped = true, assistantEnabled = true, carrierBackupOff = true),
            ),
        )
        assertEquals(
            listOf(RecentsNotice.RecordingPaused(voicemailToo = false, starting = false)),
            recentsNotices(RecentsNoticeInput(recorderStopped = true, carrierBackupOff = true)),
        )
    }

    @Test
    fun `card stays while starting even though the recorder is no longer stopped`() {
        assertEquals(
            listOf(RecentsNotice.RecordingPaused(voicemailToo = false, starting = true)),
            recentsNotices(RecentsNoticeInput(recorderStopped = false, resuming = true)),
        )
    }

    @Test
    fun `dismissed recording card stays hidden but not while starting`() {
        val dismissed = Dismissals(recordingPaused = true)
        assertTrue(recentsNotices(RecentsNoticeInput(recorderStopped = true, dismissals = dismissed)).isEmpty())
        assertEquals(
            1,
            recentsNotices(RecentsNoticeInput(recorderStopped = true, resuming = true, dismissals = dismissed)).size,
        )
    }

    @Test
    fun `new voice messages are counted with the newest id`() {
        assertEquals(
            listOf(RecentsNotice.NewVoiceMessages(count = 2, latestId = 7)),
            recentsNotices(RecentsNoticeInput(newVoiceMessageIds = listOf(3, 7))),
        )
    }

    @Test
    fun `dismissed voice messages return only for a newer message`() {
        val same = RecentsNoticeInput(newVoiceMessageIds = listOf(3, 7), dismissals = Dismissals(voiceMessageId = 7))
        assertTrue(recentsNotices(same).isEmpty())
        val newer = same.copy(newVoiceMessageIds = listOf(3, 7, 9))
        assertEquals(listOf(RecentsNotice.NewVoiceMessages(count = 3, latestId = 9)), recentsNotices(newer))
    }

    @Test
    fun `recording card comes before voice messages`() {
        val shown = recentsNotices(RecentsNoticeInput(recorderStopped = true, newVoiceMessageIds = listOf(1)))
        assertEquals(listOf("recording-paused", "voice-messages"), shown.map { it.key })
    }

    @Test
    fun `recording dismissal is cleared once the recorder is not paused`() {
        val dismissed = Dismissals(recordingPaused = true, voiceMessageId = 5)
        assertEquals(dismissed, dismissed.recorderPausedChanged(true))
        assertEquals(Dismissals(recordingPaused = false, voiceMessageId = 5), dismissed.recorderPausedChanged(false))
    }

    @Test
    fun `dismissing each notice records its own dismissal`() {
        val paused = Dismissals().dismiss(RecentsNotice.RecordingPaused(voicemailToo = false, starting = false))
        assertEquals(Dismissals(recordingPaused = true), paused)
        assertEquals(
            Dismissals(recordingPaused = true, voiceMessageId = 9),
            paused.dismiss(RecentsNotice.NewVoiceMessages(count = 1, latestId = 9)),
        )
    }

    @Test
    fun `paused card carries the way back for its route`() {
        val shown = recentsNotices(RecentsNoticeInput(recorderStopped = true, resumeAction = ResumeAction.OpenSetup))
        assertEquals(ResumeAction.OpenSetup, (shown.single() as RecentsNotice.RecordingPaused).action)
    }

    @Test
    fun `starts by itself only once per pause and only for routes that can`() {
        assertTrue(shouldResumeByItself(true, ResumeAction.StartsItself, resuming = false, triedThisPause = false))
        assertFalse(shouldResumeByItself(true, ResumeAction.StartsItself, resuming = false, triedThisPause = true))
        assertFalse(shouldResumeByItself(true, ResumeAction.StartsItself, resuming = true, triedThisPause = false))
        assertFalse(shouldResumeByItself(true, ResumeAction.TurnOn, resuming = false, triedThisPause = false))
        assertFalse(shouldResumeByItself(false, ResumeAction.StartsItself, resuming = false, triedThisPause = false))
    }

    @Test
    fun `an update shows last, until its version is dismissed`() {
        val available = UpdateStatus.Available(AppUpdate("0.2.0", "https://github.com/alok-debnath/Parlo/releases"))
        val shown = recentsNotices(RecentsNoticeInput(recorderStopped = true, update = available))
        assertEquals(listOf(RecentsNotice.RecordingPaused.KEY, RecentsNotice.AppUpdate.KEY), shown.map { it.key })
        assertTrue(recentsNotices(RecentsNoticeInput(update = available, dismissedUpdate = "0.2.0")).isEmpty())
        // A newer version than the one dismissed shows again.
        assertEquals(1, recentsNotices(RecentsNoticeInput(update = available, dismissedUpdate = "0.1.5")).size)
    }

    @Test
    fun `an update under way shows even if its card was dismissed`() {
        val downloading = UpdateStatus.Downloading(AppUpdate("0.2.0", "https://x"), progress = 0.5f)
        val shown = recentsNotices(RecentsNoticeInput(update = downloading, dismissedUpdate = "0.2.0"))
        assertEquals(listOf(RecentsNotice.AppUpdate(downloading)), shown)
    }

    @Test
    fun `no update card without an update`() {
        for (status in listOf(
            UpdateStatus.Unknown,
            UpdateStatus.Checking,
            UpdateStatus.UpToDate,
            UpdateStatus.CheckFailed(true),
        )) {
            assertTrue(recentsNotices(RecentsNoticeInput(update = status)).isEmpty())
        }
    }
}
