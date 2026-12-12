package io.github.alokdebnath.parlo.core.data.contacts

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.database.dao.TrashedContactDao
import io.github.alokdebnath.parlo.core.database.model.TrashedContactEntity
import io.github.alokdebnath.parlo.core.model.TrashedContact
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
internal class RoomContactTrashRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: TrashedContactDao,
) : ContactTrashRepository {
    private val writer = ContactWriter { context.contentResolver }
    private val vCards = VCardConverter()

    override fun observeTrash(): Flow<List<TrashedContact>> = dao.observeAll().map { rows ->
        rows.map { TrashedContact(it.id, it.name, it.deletedAtMillis) }
    }

    suspend fun add(name: String, vCard: String): Long {
        return dao.insert(
            TrashedContactEntity(name = name, vCard = vCard, deletedAtMillis = System.currentTimeMillis()),
        )
    }

    override suspend fun restore(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        val restored = dao.byIds(ids).filter { entry ->
            vCards.parse(entry.vCard.byteInputStream()).all { card ->
                runCatching { writer.save(vCards.toDraft(card)) }.isSuccess
            }
        }
        dao.delete(restored.map { it.id })
    }

    override suspend fun deleteForever(ids: Collection<Long>) = dao.delete(ids)

    override suspend fun purgeExpired() = dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MILLIS)

    private companion object {
        val RETENTION_MILLIS = TimeUnit.DAYS.toMillis(30)
    }
}
