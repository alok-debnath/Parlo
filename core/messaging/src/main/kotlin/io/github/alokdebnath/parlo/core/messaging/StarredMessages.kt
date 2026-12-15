package io.github.alokdebnath.parlo.core.messaging

import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.StarredMessageEntity
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.model.MessageKind
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A message the user starred, as kept for the Starred page. */
data class StarredMessage(
    val key: MessageKey,
    val threadId: Long,
    val address: String,
    val body: String,
    val dateMillis: Long,
)

/** Messages the user starred to find again. */
@Singleton
class StarredMessages @Inject constructor(private val dao: MessagingDao) {
    fun observe(): Flow<List<StarredMessage>> = dao.observeStarred().map { rows ->
        rows.mapNotNull { row ->
            val kind =
                MessageKind.entries.firstOrNull { it.name.equals(row.kind, ignoreCase = true) }
                    ?: return@mapNotNull null
            StarredMessage(MessageKey(kind, row.messageId), row.threadId, row.address, row.body, row.dateMillis)
        }
    }

    fun observeKeys(): Flow<Set<MessageKey>> = observe().map { list -> list.mapTo(HashSet()) { it.key } }

    suspend fun star(messages: Collection<Message>) {
        val now = System.currentTimeMillis()
        messages.forEach { message ->
            dao.star(
                StarredMessageEntity(
                    kind = message.key.kind.name.lowercase(),
                    messageId = message.key.id,
                    threadId = message.threadId,
                    address = message.address,
                    body = message.body.ifEmpty { message.subject.orEmpty() },
                    dateMillis = message.dateMillis,
                    starredAtMillis = now,
                ),
            )
        }
    }

    suspend fun unstar(keys: Collection<MessageKey>) {
        keys.forEach { dao.unstar(it.kind.name.lowercase(), it.id) }
    }
}
