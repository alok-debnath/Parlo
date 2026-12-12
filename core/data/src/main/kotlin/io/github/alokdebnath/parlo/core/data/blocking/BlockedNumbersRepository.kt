package io.github.alokdebnath.parlo.core.data.blocking

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.util.observe
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** A number on the block list. */
data class BlockedNumber(val id: Long, val number: String)

/**
 * Android's shared block list (BlockedNumberContract), which only the default phone and SMS apps
 * may read and write. Blocks made here apply to the system and to messaging too.
 */
interface BlockedNumbersRepository {
    fun observeBlocked(): Flow<List<BlockedNumber>>

    suspend fun isBlocked(number: String): Boolean

    /** Which of [numbers] are blocked, updated whenever the block list changes. */
    fun observeBlockedAmong(numbers: Collection<String>): Flow<Set<String>>

    suspend fun block(number: String)

    suspend fun unblock(number: String)

    /** Blocks every number in [numbers]; returns how many were new. */
    suspend fun blockAll(numbers: Collection<String>): Int
}

@Singleton
internal class SystemBlockedNumbersRepository @Inject constructor(@ApplicationContext private val context: Context) :
    BlockedNumbersRepository {
    private val resolver get() = context.contentResolver

    private fun canUse(): Boolean = runCatching {
        BlockedNumberContract.canCurrentUserBlockNumbers(context)
    }.getOrDefault(false)

    override fun observeBlocked(): Flow<List<BlockedNumber>> = if (!canUse()) {
        flowOf(emptyList())
    } else {
        resolver.observe(BlockedNumbers.CONTENT_URI) {
            runCatching {
                resolver.query(
                    BlockedNumbers.CONTENT_URI,
                    arrayOf(BlockedNumbers.COLUMN_ID, BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                    null,
                    null,
                    "${BlockedNumbers.COLUMN_ORIGINAL_NUMBER} ASC",
                )?.use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) add(BlockedNumber(cursor.getLong(0), cursor.getString(1).orEmpty()))
                    }
                }
            }.getOrNull().orEmpty()
        }
    }

    override suspend fun isBlocked(number: String): Boolean = withContext(Dispatchers.IO) {
        canUse() && runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)
    }

    override fun observeBlockedAmong(numbers: Collection<String>): Flow<Set<String>> {
        val candidates = numbers.filter(String::isNotBlank).toSet()
        return if (candidates.isEmpty() || !canUse()) {
            flowOf(emptySet())
        } else {
            resolver.observe(BlockedNumbers.CONTENT_URI) {
                candidates.filterTo(mutableSetOf()) { number ->
                    runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)
                }
            }
        }
    }

    override suspend fun block(number: String) {
        blockAll(listOf(number))
    }

    override suspend fun unblock(number: String) = withContext(Dispatchers.IO) {
        if (canUse()) runCatching { BlockedNumberContract.unblock(context, number) }
        Unit
    }

    override suspend fun blockAll(numbers: Collection<String>): Int = withContext(Dispatchers.IO) {
        if (!canUse()) return@withContext 0
        numbers.map(String::trim).filter { it.isNotEmpty() }.distinct().count { number ->
            !BlockedNumberContract.isBlocked(context, number) &&
                runCatching {
                    resolver.insert(
                        BlockedNumbers.CONTENT_URI,
                        ContentValues().apply {
                            put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
                        },
                    )
                }.getOrNull() != null
        }
    }
}
