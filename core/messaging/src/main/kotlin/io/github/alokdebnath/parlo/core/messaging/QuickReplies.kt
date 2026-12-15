package io.github.alokdebnath.parlo.core.messaging

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.database.dao.MessagingDao
import io.github.alokdebnath.parlo.core.database.model.QuickReplyEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A ready-made reply. */
data class QuickReply(val id: Long, val text: String)

/** Ready-made replies offered above the text field; a few common ones are there to start with. */
@Singleton
class QuickReplies @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: MessagingDao,
) {
    fun observe(): Flow<List<QuickReply>> = dao.observeQuickReplies()
        .onStart { seedOnce() }
        .map { rows -> rows.map { QuickReply(it.id, it.text) } }

    /** Adds a reply; one that is already there (any case) is not added twice. */
    suspend fun add(text: String) {
        val reply = text.trim()
        if (reply.isEmpty()) return
        if (dao.quickReplies().any { it.text.equals(reply, ignoreCase = true) }) return
        dao.insertQuickReply(QuickReplyEntity(text = reply, position = Int.MAX_VALUE))
    }

    suspend fun remove(id: Long) = dao.deleteQuickReply(id)

    private val seeding = Mutex()

    /** Puts the starting replies in once; screens that open at the same time don't both do it. */
    private suspend fun seedOnce() = seeding.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(SEEDED, false)) return@withLock
        if (dao.quickReplyCount() == 0) {
            val defaults = context.resources.getStringArray(R.array.core_messaging_quick_replies)
            dao.insertQuickReplies(
                defaults.mapIndexed { index, text ->
                    QuickReplyEntity(text = text, position = index)
                },
            )
        }
        prefs.edit().putBoolean(SEEDED, true).apply()
    }

    private companion object {
        const val PREFS = "messaging"
        const val SEEDED = "quick_replies_seeded"
    }
}
