package io.github.alokdebnath.parlo.core.recorder

import android.Manifest
import android.os.Build
import io.github.alokdebnath.parlo.core.data.archive.ArchivedClip
import io.github.alokdebnath.parlo.core.data.archive.RecordingArchive
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.repository.VoiceMessagesRepository
import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.ArchiveKind
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import javax.inject.Inject

/** How many recordings and voice messages [RestoreRecordings] added back. */
data class RestoreResult(val recordings: Int, val voiceMessages: Int)

/**
 * Adds back the recordings and voice messages found in shared storage that the library has no
 * row for, which is what a reinstall leaves. The caller, time and direction come from the file
 * name (see [ArchiveFileName]); names that don't parse are not Parlo's and are skipped.
 *
 * After a reinstall the files belong to no app, so MediaStore only lists them once the user has
 * granted [permission]; ask for it when they tap Restore, not before.
 */
class RestoreRecordings @Inject constructor(
    private val archive: RecordingArchive,
    private val recordings: RecordingsRepository,
    private val messages: VoiceMessagesRepository,
) {
    suspend operator fun invoke(now: Long = System.currentTimeMillis()): RestoreResult {
        val calls = restorable(ArchiveKind.Call, recordings.knownLocations(), now)
        val voicemail = restorable(ArchiveKind.Voicemail, messages.knownLocations(), now)
        calls.forEach { (name, clip) ->
            recordings.add(
                Recording(
                    id = 0,
                    phoneNumber = name.phoneNumber,
                    contactName = null,
                    direction = name.direction,
                    startedAt = name.startedAt,
                    duration = clip.duration,
                    location = clip.location,
                    sizeBytes = clip.sizeBytes,
                ),
            )
        }
        voicemail.forEach { (name, clip) ->
            messages.add(
                VoiceMessage(
                    id = 0,
                    phoneNumber = name.phoneNumber,
                    contactName = null,
                    receivedAt = name.startedAt,
                    duration = clip.duration,
                    location = clip.location,
                    sizeBytes = clip.sizeBytes,
                    isNew = false,
                ),
            )
        }
        return RestoreResult(calls.size, voicemail.size)
    }

    /**
     * Clips with a Parlo name and no row yet. Clips added in the last minute are left out: they
     * are being published right now and their row is about to be written.
     */
    private suspend fun restorable(
        kind: ArchiveKind,
        known: Set<String>,
        now: Long,
    ): List<Pair<ArchiveFileName, ArchivedClip>> = archive.list(kind)
        .filter { it.location !in known && now - it.addedAtMillis >= SETTLE_MILLIS }
        .mapNotNull { clip -> ArchiveFileName.parse(clip.name)?.let { it to clip } }

    companion object {
        private const val SETTLE_MILLIS = 60_000L

        /** The permission that lets MediaStore list audio another install added. */
        val permission: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
}
