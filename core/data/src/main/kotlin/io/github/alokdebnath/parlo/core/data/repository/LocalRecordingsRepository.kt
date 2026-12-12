package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.database.dao.RecordingDao
import io.github.alokdebnath.parlo.core.database.model.RecordingEntity
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.Recording
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class LocalRecordingsRepository @Inject constructor(private val dao: RecordingDao) : RecordingsRepository {
    override fun observeRecordings(): Flow<List<Recording>> =
        dao.observeAll().map { rows -> rows.map(RecordingEntity::toModel) }

    override suspend fun delete(id: Long) = dao.delete(id)
}

internal fun RecordingEntity.toModel() = Recording(
    id = id,
    phoneNumber = phoneNumber,
    contactName = contactName,
    direction = if (direction == "incoming") CallDirection.Incoming else CallDirection.Outgoing,
    startedAt = Instant.fromEpochMilliseconds(startedAtEpochMillis),
    duration = durationMillis.milliseconds,
    filePath = filePath,
    sizeBytes = sizeBytes,
)
