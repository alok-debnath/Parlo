package io.github.alokdebnath.parlo.core.data.caller

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.util.LruCache
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.CallerInfo
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds the contact behind a phone number: name, photo and the number's label. */
interface CallerInfoRepository {
    suspend fun lookup(number: String): CallerInfo

    /** Forgets cached results, after contacts change. */
    fun invalidate()
}

@Singleton
internal class ContactsCallerInfoRepository @Inject constructor(@ApplicationContext private val context: Context) :
    CallerInfoRepository {
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val cache = LruCache<String, CallerInfo>(CACHE_SIZE)

    override suspend fun lookup(number: String): CallerInfo {
        if (number.isBlank()) return CallerInfo.unknown(number)
        cache.get(number)?.let { return it }
        if (!canReadContacts()) return CallerInfo.unknown(number)
        val info = withContext(io) { query(context.contentResolver, number) } ?: CallerInfo.unknown(number)
        cache.put(number, info)
        return info
    }

    override fun invalidate() = cache.evictAll()

    private fun canReadContacts() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    private fun query(resolver: ContentResolver, number: String): CallerInfo? {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(
            PhoneLookup._ID,
            PhoneLookup.DISPLAY_NAME,
            PhoneLookup.PHOTO_THUMBNAIL_URI,
            PhoneLookup.TYPE,
            PhoneLookup.LABEL,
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
                )
            }
        }.getOrNull()
    }

    private companion object {
        const val CACHE_SIZE = 500
    }
}
