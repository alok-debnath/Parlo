package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Moves [ids] to the trash. Then [onDeleted] hears how many were moved and how to put exactly
 * those back, or [onFailed] runs when none could be. Both run on the main thread. Runs in the
 * receiver scope, so it finishes even if the screen that asked has gone.
 */
internal fun CoroutineScope.deleteWithUndo(
    contacts: ContactsRepository,
    trash: ContactTrashRepository,
    ids: Collection<Long>,
    onDeleted: (count: Int, undo: () -> Unit) -> Unit,
    onFailed: () -> Unit,
) {
    val scope = this
    scope.launch {
        val trashed = contacts.delete(ids)
        withContext(Dispatchers.Main.immediate) {
            if (trashed.isEmpty()) {
                onFailed()
            } else {
                onDeleted(trashed.size) { scope.launch { trash.restore(trashed) } }
            }
        }
    }
}
