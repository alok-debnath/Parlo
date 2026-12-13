package io.github.alokdebnath.parlo.core.data.typed

import android.util.Log
import io.github.alokdebnath.parlo.core.database.dao.TypedDigitsDao
import io.github.alokdebnath.parlo.core.database.model.TypedDigitsEntity
import io.github.alokdebnath.parlo.core.model.SavedTypedDigits
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What was typed on the in-call keypad, kept for [RETENTION_DAYS] days to show with the call in Recents. */
interface TypedDigitsRepository {
    /** Everything kept, newest call first. */
    fun observe(): Flow<List<SavedTypedDigits>>

    /**
     * Keeps [digits] typed during the call to [phoneNumber] that connected at [callStartedAt],
     * replacing what was kept for that call before. Never throws: a failure is logged without the digits.
     */
    suspend fun save(phoneNumber: String, callStartedAt: Long, digits: String)

    suspend fun delete(id: Long)

    suspend fun deleteAll()

    /** Forgets what was saved more than [RETENTION_DAYS] days ago. */
    suspend fun prune()

    companion object {
        const val RETENTION_DAYS = 7L
    }
}

/** Entries saved before this time are too old to keep. */
internal fun typedDigitsCutoff(now: Long): Long = now - TimeUnit.DAYS.toMillis(TypedDigitsRepository.RETENTION_DAYS)

@Singleton
internal class RoomTypedDigitsRepository @Inject constructor(private val dao: TypedDigitsDao) :
    TypedDigitsRepository {
    override fun observe(): Flow<List<SavedTypedDigits>> =
        dao.observeSavedSince(typedDigitsCutoff(System.currentTimeMillis())).map { rows ->
            rows.map { SavedTypedDigits(it.id, it.phoneNumber, it.callStartedAtMillis, it.digits) }
        }

    override suspend fun save(phoneNumber: String, callStartedAt: Long, digits: String) {
        try {
            val now = System.currentTimeMillis()
            dao.upsert(TypedDigitsEntity(0, phoneNumber, callStartedAt, digits.takeLast(MAX_DIGITS), now))
            dao.deleteOlderThan(typedDigitsCutoff(now))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The class only: the message of a database error could carry the digits.
            Log.w(TAG, "Could not keep typed digits: ${error.javaClass.simpleName}")
        }
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun prune() = dao.deleteOlderThan(typedDigitsCutoff(System.currentTimeMillis()))

    private companion object {
        const val MAX_DIGITS = 64
        const val TAG = "TypedDigits"
    }
}
