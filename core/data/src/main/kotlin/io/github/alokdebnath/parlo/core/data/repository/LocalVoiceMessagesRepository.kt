package io.github.alokdebnath.parlo.core.data.repository

import io.github.alokdebnath.parlo.core.database.dao.VoiceMessageDao
import io.github.alokdebnath.parlo.core.database.model.VoiceMessageEntity
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import java.io.File
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class LocalVoiceMessagesRepository @Inject constructor(private val dao: VoiceMessageDao) :
    VoiceMessagesRepository {
    override fun observeMessages(): Flow<List<VoiceMessage>> =
        dao.observeAll().map { rows -> rows.map(VoiceMessageEntity::toModel) }

    override fun observeNewCount(): Flow<Int> = dao.observeNewCount()

    override suspend fun add(message: VoiceMessage): Long = dao.insert(
        VoiceMessageEntity(
            phoneNumber = message.phoneNumber,
            contactName = message.contactName,
            receivedAtEpochMillis = message.receivedAt.toEpochMilliseconds(),
            durationMillis = message.duration.inWholeMilliseconds,
            filePath = message.filePath,
            sizeBytes = message.sizeBytes,
            isNew = message.isNew,
        ),
    )

    override suspend fun knownFilePaths(): Set<String> = dao.filePaths().toSet()

    override suspend fun get(id: Long): VoiceMessage? = dao.get(id)?.toModel()

    override suspend fun markHeard(id: Long) = dao.markHeard(id)

    override suspend fun delete(id: Long) {
        dao.get(id)?.let { File(it.filePath).delete() }
        dao.delete(id)
    }
}

internal fun VoiceMessageEntity.toModel() = VoiceMessage(
    id = id,
    phoneNumber = phoneNumber,
    contactName = contactName,
    receivedAt = Instant.fromEpochMilliseconds(receivedAtEpochMillis),
    duration = durationMillis.milliseconds,
    filePath = filePath,
    sizeBytes = sizeBytes,
    isNew = isNew,
)
