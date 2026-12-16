package io.github.alokdebnath.parlo.core.messaging

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.MessageBlockRuleEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A rule that keeps matching messages out of sight: no notification, filed under Blocked. */
data class BlockRule(val id: Long, val kind: Kind, val pattern: String) {
    enum class Kind {
        /** The text contains these words (any case). */
        Keyword,

        /** The text matches a regular expression. */
        Pattern,

        /** The sender, where * stands for anything: "*-P" blocks every promotional sender id. */
        Sender,
    }

    private val matcher = when (kind) {
        Kind.Keyword -> null
        Kind.Pattern -> runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
        Kind.Sender -> senderGlob(pattern.trim())
    }

    /** Whether a message from [address] reading [body] falls under this rule. A broken pattern matches nothing. */
    fun matches(address: String, body: String): Boolean = when (kind) {
        Kind.Keyword -> pattern.isNotBlank() && body.contains(pattern.trim(), ignoreCase = true)
        Kind.Pattern -> runCatching { matcher?.containsMatchIn(body) == true }.getOrDefault(false)
        Kind.Sender -> pattern.isNotBlank() && matcher?.matches(address.trim()) == true
    }

    private fun senderGlob(glob: String): Regex =
        Regex(glob.split('*').joinToString(".*") { Regex.escape(it) }, RegexOption.IGNORE_CASE)

    companion object {
        private const val MAX_MATCHED = 2_000

        /** Whether [pattern] is a usable rule of [kind]: a pattern must compile and must not match empty text. */
        fun isValid(kind: Kind, pattern: String): Boolean = when (kind) {
            Kind.Pattern -> runCatching { !Regex(pattern).matches("") }.getOrDefault(false)
            else -> pattern.isNotBlank()
        }
    }
}

/** The user's block rules, kept in Parlo's database. */
@Singleton
class BlockRules @Inject constructor(private val dao: MessagingDao) {
    fun observe(): Flow<List<BlockRule>> = dao.observeBlockRules().map { rows -> rows.mapNotNull { it.toRule() } }

    suspend fun add(kind: BlockRule.Kind, pattern: String) {
        if (!BlockRule.isValid(kind, pattern)) return
        dao.insertBlockRule(
            MessageBlockRuleEntity(
                kind = kind.name,
                pattern = pattern.trim(),
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun remove(id: Long) = dao.deleteBlockRule(id)

    /** Whether any rule blocks a message from [address] reading [body]. */
    suspend fun blocks(address: String, body: String): Boolean =
        dao.blockRules().mapNotNull { it.toRule() }.any { it.matches(address, body) }

    /** Marks a stored message read and seen, so a blocked message raises nothing. */
    suspend fun quiet(context: Context, message: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.update(
                message,
                ContentValues().apply {
                    put(Telephony.TextBasedSmsColumns.READ, 1)
                    put(Telephony.TextBasedSmsColumns.SEEN, 1)
                },
                null,
                null,
            )
        }
    }

    private fun MessageBlockRuleEntity.toRule(): BlockRule? =
        BlockRule.Kind.entries.firstOrNull { it.name == kind }?.let { BlockRule(id, it, pattern) }
}
