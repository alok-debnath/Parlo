package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** A disconnected socket says nothing about the session. Give a live helper time to answer. */
internal suspend fun confirmedStatus(probe: suspend () -> DaemonStatus?): DaemonStatus? {
    repeat(5) { attempt ->
        if (attempt > 0) delay(1_500)
        probe()?.let { return it }
    }
    return null
}

/** Keep caller details in app-private storage, never in the shell process or its filenames. */
internal class PendingCalls(private val directory: File) {
    private fun file(id: String) = File(directory, "$id.pending")

    fun remember(id: String, name: ArchiveFileName) {
        DataOutputStream(file(id).outputStream().buffered()).use {
            it.writeLong(name.startedAt.toEpochMilliseconds())
            it.writeUTF(name.phoneNumber)
            it.writeUTF(name.direction.name)
        }
    }

    fun read(id: String): ArchiveFileName? = runCatching {
        DataInputStream(file(id).inputStream().buffered()).use {
            ArchiveFileName(
                Instant.fromEpochMilliseconds(it.readLong()),
                it.readUTF(),
                CallDirection.valueOf(it.readUTF()),
            )
        }
    }.getOrNull()

    fun forget(id: String) {
        file(id).delete()
    }
}

internal fun canResumePart(status: DaemonStatus?, attempts: Int, eligible: Boolean): Boolean =
    eligible && attempts < 2 && status?.recordingId == null
