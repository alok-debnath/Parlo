package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import io.github.alokdebnath.parlo.core.data.archive.RecordingArchive
import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.model.RecordingEntity
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.Recording
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class LocalRecordingsRepository @Inject constructor(
    private val dao: RecordingDao,
    private val archive: RecordingArchive,
) : RecordingsRepository {
    override fun observeRecordings(): Flow<List<Recording>> =
        dao.observeAll().map { rows -> rows.map(RecordingEntity::toModel) }

    override suspend fun delete(id: Long): DeleteResult {
        val result = dao.get(id)?.let { archive.delete(it.filePath) } ?: DeleteResult.Deleted
        if (result == DeleteResult.Deleted) dao.delete(id)
        return result
    }

    override suspend fun add(recording: Recording): Long = dao.insert(
        RecordingEntity(
            phoneNumber = recording.phoneNumber,
            contactName = recording.contactName,
            direction = if (recording.direction == CallDirection.Incoming) "incoming" else "outgoing",
            startedAtEpochMillis = recording.startedAt.toEpochMilliseconds(),
            durationMillis = recording.duration.inWholeMilliseconds,
            filePath = recording.location,
            sizeBytes = recording.sizeBytes,
        ),
    )

    override suspend fun knownLocations(): Set<String> = dao.filePaths().toSet()

    override suspend fun get(id: Long): Recording? = dao.get(id)?.toModel()
}

internal fun RecordingEntity.toModel() = Recording(
    id = id,
    phoneNumber = phoneNumber,
    contactName = contactName,
    direction = if (direction == "incoming") CallDirection.Incoming else CallDirection.Outgoing,
    startedAt = Instant.fromEpochMilliseconds(startedAtEpochMillis),
    duration = durationMillis.milliseconds,
    location = filePath,
    sizeBytes = sizeBytes,
)
