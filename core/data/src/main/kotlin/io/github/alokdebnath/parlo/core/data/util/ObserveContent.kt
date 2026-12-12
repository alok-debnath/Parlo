package io.github.alokdebnath.parlo.core.data.util

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/**
 * Runs [load] now and again every time [uri] (or anything under it) changes, off the main thread.
 * Bursts of changes collapse into one reload.
 */
internal fun <T> ContentResolver.observe(uri: Uri, load: () -> T): Flow<T> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    runCatching { registerContentObserver(uri, true, observer) }
    trySend(Unit)
    awaitClose { unregisterContentObserver(observer) }
}.conflate().let { changes ->
    kotlinx.coroutines.flow.flow { changes.collect { emit(load()) } }
}.flowOn(Dispatchers.IO)
