package io.github.alokdebnath.parlo.core.data.util

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Runs [load] now and again every time one of [uris] (or anything under them) changes, off the main
 * thread. Bursts of changes collapse into one reload.
 */
fun <T> ContentResolver.observe(vararg uris: Uri, load: () -> T): Flow<T> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    uris.forEach { uri -> runCatching { registerContentObserver(uri, true, observer) } }
    trySend(Unit)
    awaitClose { unregisterContentObserver(observer) }
}.conflate().map { load() }.flowOn(Dispatchers.IO)

/** Runs [selection] against [uri] and maps every row; a failed or null query gives an empty list. */
fun <T> ContentResolver.queryList(
    uri: Uri,
    projection: Array<String>,
    selection: String? = null,
    args: Array<String>? = null,
    sort: String? = null,
    map: (Cursor) -> T,
): List<T> = runCatching {
    query(uri, projection, selection, args, sort)?.use { cursor ->
        buildList(cursor.count) { while (cursor.moveToNext()) add(map(cursor)) }
    }
}.getOrNull().orEmpty()
