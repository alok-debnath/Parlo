package io.github.alokdebnath.parlo.feature.recents

import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import io.github.alokdebnath.parlo.core.recording.ResumeAction

/**
 * Something worth a look, shown as a card above Recents. Add a case here and to [recentsNotices] to
 * add a notice; the list shows them in the order [recentsNotices] returns.
 */
sealed interface RecentsNotice {
    /** Stays the same for the same kind of notice, for list animations and for dismissing. */
    val key: String

    /**
     * Recording was set up but the recorder is stopped. [voicemailToo] when the call assistant is on,
     * which stops with it; [noCarrierBackup] when the carrier's own voicemail is off too, so callers
     * can't leave a message anywhere. [starting] while "Turn on" is working. [action] is what
     * bringing it back takes for the way the recorder was set up.
     */
    data class RecordingPaused(
        val voicemailToo: Boolean,
        val starting: Boolean,
        val noCarrierBackup: Boolean = false,
        val action: ResumeAction = ResumeAction.TurnOn,
    ) : RecentsNotice {
        override val key get() = KEY

        companion object {
            const val KEY = "recording-paused"
        }
    }

    /** Voice messages not listened to yet; [latestId] is the newest one's id. */
    data class NewVoiceMessages(val count: Int, val latestId: Long) : RecentsNotice {
        override val key get() = KEY

        companion object {
            const val KEY = "voice-messages"
        }
    }

    /** A newer Parlo is on GitHub, and where updating to it stands (GitHub builds only). */
    data class AppUpdate(val status: UpdateStatus.WithUpdate) : RecentsNotice {
        override val key get() = KEY

        val version: String get() = status.update.version

        /** Only an offer or a failure can be put away; mid-update the card stays. */
        val canDismiss: Boolean get() = status.canDismiss

        companion object {
            const val KEY = "app-update"
        }
    }
}

/** What the user dismissed; cleared for a notice once the thing it is about goes away. */
data class Dismissals(
    val recordingPaused: Boolean = false,
    /** The newest voice message id the user dismissed the card for; 0 if none. */
    val voiceMessageId: Long = 0,
) {
    /** Hides [notice]; voice messages come back only for a newer message. */
    fun dismiss(notice: RecentsNotice): Dismissals = when (notice) {
        is RecentsNotice.RecordingPaused -> copy(recordingPaused = true)

        is RecentsNotice.NewVoiceMessages -> copy(voiceMessageId = notice.latestId)

        // Kept by AppUpdates, so it lasts past this process.
        is RecentsNotice.AppUpdate -> this
    }

    /** The recording dismissal is forgotten once the recorder is no longer paused. */
    fun recorderPausedChanged(paused: Boolean): Dismissals = if (paused) this else copy(recordingPaused = false)
}

/** What [recentsNotices] decides from. */
data class RecentsNoticeInput(
    val recorderStopped: Boolean = false,
    val resuming: Boolean = false,
    val resumeAction: ResumeAction = ResumeAction.TurnOn,
    val assistantEnabled: Boolean = false,
    /** The carrier's no-answer forwarding was switched off through Parlo. */
    val carrierBackupOff: Boolean = false,
    /** Ids of voice messages not heard yet. */
    val newVoiceMessageIds: List<Long> = emptyList(),
    val dismissals: Dismissals = Dismissals(),
    val update: UpdateStatus = UpdateStatus.Unknown,
    /** The update version whose card the user closed. */
    val dismissedUpdate: String? = null,
)

/**
 * Whether Recents should start the recorder without a tap: it is paused, its way starts by itself,
 * and no start is under way or already tried while this pause lasts.
 */
fun shouldResumeByItself(paused: Boolean, action: ResumeAction, resuming: Boolean, triedThisPause: Boolean): Boolean =
    paused && action == ResumeAction.StartsItself && !resuming && !triedThisPause

/** The notices to show now, in order; empty when nothing needs the user. */
fun recentsNotices(input: RecentsNoticeInput): List<RecentsNotice> = buildList {
    // Stays while starting, even though the recorder is then no longer "stopped".
    val pausedShown = input.recorderStopped || input.resuming
    if (pausedShown && (!input.dismissals.recordingPaused || input.resuming)) {
        add(
            RecentsNotice.RecordingPaused(
                voicemailToo = input.assistantEnabled,
                starting = input.resuming,
                noCarrierBackup = input.assistantEnabled && input.carrierBackupOff,
                action = input.resumeAction,
            ),
        )
    }
    val latest = input.newVoiceMessageIds.maxOrNull()
    if (latest != null && latest > input.dismissals.voiceMessageId) {
        add(RecentsNotice.NewVoiceMessages(count = input.newVoiceMessageIds.size, latestId = latest))
    }
    // Last: an update can wait. While updating is under way, the card stays to show how it goes.
    val update = input.update
    if (update is UpdateStatus.WithUpdate &&
        (update.update.version != input.dismissedUpdate || !update.canDismiss)
    ) {
        add(RecentsNotice.AppUpdate(update))
    }
}

private val UpdateStatus.WithUpdate.canDismiss: Boolean
    get() = this is UpdateStatus.Available || this is UpdateStatus.Failed
