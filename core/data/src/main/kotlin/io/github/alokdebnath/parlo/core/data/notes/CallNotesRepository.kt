package io.github.alokdebnath.parlo.core.data.notes

import android.util.Log
import io.github.alokdebnath.parlo.core.database.dao.CallNoteDao
import io.github.alokdebnath.parlo.core.database.model.CallNoteEntity
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.SavedCallNote
import io.github.alokdebnath.parlo.core.model.assignCallNotes
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Notes typed on the call screen, one per call. Unlike typed digits they don't expire: a note
 * goes when its call is deleted from the history ([deleteForCalls]) or with all of it ([deleteAll]).
 */
interface CallNotesRepository {
    /** Every note, newest call first. */
    fun observe(): Flow<List<SavedCallNote>>

    /**
     * Keeps [text] as the note of the call to [phoneNumber] that connected at [callStartedAt],
     * replacing the one before; blank text removes it. Never throws: a failure is logged without the text.
     */
    suspend fun save(phoneNumber: String, callStartedAt: Long, text: String)

    suspend fun delete(note: SavedCallNote)

    /**
     * Forgets the notes of [doomed], which are being deleted from the history. [kept] are the other calls to the
     * same numbers, so a note of a kept call is not taken for one of a deleted call close in time.
     */
    suspend fun deleteForCalls(doomed: List<CallLogEntry>, kept: List<CallLogEntry>)

    suspend fun deleteAll()

    companion object {
        /** The most kept per call: pages of text, and no more. */
        const val MAX_LENGTH = 4_000
    }
}

@Singleton
internal class RoomCallNotesRepository @Inject constructor(private val dao: CallNoteDao) : CallNotesRepository {
    override fun observe(): Flow<List<SavedCallNote>> = dao.observeAll().map { rows ->
        rows.map { SavedCallNote(it.id, it.phoneNumber, it.callStartedAtMillis, it.note) }
    }

    override suspend fun save(phoneNumber: String, callStartedAt: Long, text: String) {
        try {
            if (text.isBlank()) {
                dao.delete(phoneNumber, callStartedAt)
            } else {
                val note = text.take(CallNotesRepository.MAX_LENGTH)
                dao.upsert(CallNoteEntity(0, phoneNumber, callStartedAt, note, System.currentTimeMillis()))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The class only: the message of a database error could carry the text.
            Log.w(TAG, "Could not keep a call note: ${error.javaClass.simpleName}")
        }
    }

    override suspend fun delete(note: SavedCallNote) = dao.delete(note.phoneNumber, note.callStartedAt)

    override suspend fun deleteForCalls(doomed: List<CallLogEntry>, kept: List<CallLogEntry>) {
        if (doomed.isEmpty()) return
        val saved = dao.all().map { SavedCallNote(it.id, it.phoneNumber, it.callStartedAtMillis, "") }
        val doomedIds = doomed.mapTo(HashSet()) { it.id }
        val gone = assignCallNotes(doomed + kept, saved).filterKeys { it in doomedIds }
        if (gone.isNotEmpty()) dao.delete(gone.values.map { it.id })
    }

    override suspend fun deleteAll() = dao.deleteAll()

    private companion object {
        const val TAG = "CallNotes"
    }
}
