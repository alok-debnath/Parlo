package io.github.alokdebnath.parlo.core.data.caller

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.util.LruCache
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.CallerInfo
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

/** Finds the contact behind a phone number: name, photo and the number's label. */
interface CallerInfoRepository {
    suspend fun lookup(number: String): CallerInfo

    /** The answer a recent [lookup] found, if still current; read from memory, so a screen can start with it. */
    fun cached(number: String): CallerInfo?

    /** Forgets cached results, after contacts change. */
    fun invalidate()

    /**
     * Emits whenever contacts change (a rename, a new photo, a new number), once a lookup has
     * started watching them: answers given before may be out of date.
     */
    val changes: Flow<Unit>
}

@Singleton
internal class ContactsCallerInfoRepository @Inject constructor(@ApplicationContext private val context: Context) :
    CallerInfoRepository {
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val cache = LruCache<String, CallerInfo>(CACHE_SIZE)

    // Any change to contacts (a new photo, a rename, a new number) clears the cache, so a call
    // never shows a stale name or photo. Registered once contacts can be read.
    private val watching = AtomicBoolean(false)

    // Counts invalidations, so a lookup that raced one doesn't cache an out-of-date answer.
    private val generation = AtomicInteger()
    private val contactsChanged = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) = invalidate()
    }

    override fun cached(number: String): CallerInfo? = cache.get(number)

    override suspend fun lookup(number: String): CallerInfo {
        if (number.isBlank()) return CallerInfo.unknown(number)
        cache.get(number)?.let { return it }
        if (!canReadContacts()) return CallerInfo.unknown(number)
        return withContext(io) {
            if (watching.compareAndSet(false, true)) {
                runCatching {
                    context.contentResolver.registerContentObserver(
                        ContactsContract.AUTHORITY_URI,
                        true,
                        contactsChanged,
                    )
                }.onFailure { watching.set(false) }
            }
            val startedAt = generation.get()
            val info = query(context.contentResolver, number) ?: CallerInfo.unknown(number)
            // Contacts that changed during the query may have made this result stale: don't keep it.
            if (generation.get() == startedAt) cache.put(number, info)
            info
        }
    }

    private val changed =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val changes: Flow<Unit> = changed.asSharedFlow()

    override fun invalidate() {
        generation.incrementAndGet()
        if (cache.size() > 0) cache.evictAll()
        changed.tryEmit(Unit)
    }

    private fun canReadContacts() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    private fun query(resolver: ContentResolver, number: String): CallerInfo? {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(
            PhoneLookup._ID,
            PhoneLookup.DISPLAY_NAME,
            PhoneLookup.PHOTO_URI,
            PhoneLookup.TYPE,
            PhoneLookup.LABEL,
            PhoneLookup.PHOTO_FILE_ID,
        )
        return runCatching {
            resolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val type = cursor.getInt(3)
                val customLabel = cursor.getString(4)
                CallerInfo(
                    number = number,
                    contactId = cursor.getLong(0),
                    name = cursor.getString(1),
                    photoUri = cursor.getString(2)?.takeIf { it.isNotBlank() },
                    numberLabel = Phone.getTypeLabel(context.resources, type, customLabel)?.toString(),
                    // Every new full-size photo is stored as a new file with a new id.
                    photoVersion = if (cursor.isNull(5)) null else cursor.getLong(5).toString(),
                )
            }
        }.getOrNull()
    }

    private companion object {
        const val CACHE_SIZE = 500
    }
}
