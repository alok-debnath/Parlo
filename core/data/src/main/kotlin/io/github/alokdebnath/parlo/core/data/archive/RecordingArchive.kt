package io.github.alokdebnath.parlo.core.data.archive

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.ArchiveKind
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A clip found in shared storage: [location] is its `content://` URI. */
data class ArchivedClip(
    val kind: ArchiveKind,
    val name: String,
    val location: String,
    val sizeBytes: Long,
    val duration: Duration,
    /** When MediaStore got the clip, in epoch milliseconds. */
    val addedAtMillis: Long,
)

/** What [RecordingArchive.delete] (and the repositories' delete) did. */
sealed interface DeleteResult {
    /** The audio is gone, or there was none; the library row can go. */
    data object Deleted : DeleteResult

    /**
     * The clip is not this install's, so Android wants the user's say-so. Launch [intentSender]
     * (for example with `StartIntentSenderForResult`); when the user accepts, call delete again,
     * which then finds nothing left and returns [Deleted]. Until then the row stays.
     */
    data class NeedsConfirmation(val intentSender: IntentSender) : DeleteResult

    /** The audio could not be deleted; keep the row. */
    data object Failed : DeleteResult
}

/**
 * Keeps finished recordings and voice messages in shared storage, so they outlive the app.
 *
 * Clips go through MediaStore.Audio, which needs no permission to write or to read back what this
 * install added. After a reinstall the old files belong to no app, so listing them needs the
 * audio read permission, and deleting them needs the user's say-so (see [delete]).
 *
 * Folders: `Recordings/Parlo/Calls/` and `Recordings/Parlo/Voicemail/` on Android 12 (API 31)+,
 * where the Recordings folder exists. Android 10 and 11 only accept the standard media folders,
 * so there it is `Music/Parlo/Calls/` and `Music/Parlo/Voicemail/`; listing also looks there on
 * newer versions, for clips made before an upgrade.
 */
@Singleton
class RecordingArchive @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver get() = context.contentResolver
    private val collection: Uri get() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /**
     * Copies [file] into shared storage under a name made from [name]. Returns the new item's
     * URI and deletes [file]; if anything fails, returns [file]'s path and leaves it where it is.
     */
    suspend fun publish(file: File, kind: ArchiveKind, name: ArchiveFileName): String = withContext(Dispatchers.IO) {
        var item: Uri? = null
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name.format())
                put(MediaStore.Audio.Media.MIME_TYPE, MIME_TYPE)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath(kind))
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val created = checkNotNull(resolver.insert(collection, values)) { "MediaStore refused the item" }
            item = created
            val output = checkNotNull(resolver.openOutputStream(created)) { "No output stream" }
            val copied = output.use { out -> file.inputStream().use { it.copyTo(out) } }
            check(copied == file.length()) { "Copied $copied of ${file.length()} bytes" }
            val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            check(resolver.update(created, done, null, null) == 1) { "Could not finish the item" }
            file.delete()
            created.toString()
        } catch (e: Exception) {
            item?.let { runCatching { resolver.delete(it, null, null) } }
            if (e is CancellationException) throw e
            Log.w(TAG, "Could not publish ${file.name}; keeping the private copy", e)
            file.path
        }
    }

    /**
     * Deletes the clip at [location]. A clip left by an earlier install is not ours to delete: on
     * Android 11+ that returns [DeleteResult.NeedsConfirmation] with a system dialog
     * ([MediaStore.createDeleteRequest]); on Android 10 the [RecoverableSecurityException]'s
     * dialog does the same.
     */
    suspend fun delete(location: String): DeleteResult = withContext(Dispatchers.IO) {
        if (!location.startsWith(CONTENT_SCHEME)) {
            val file = File(location)
            return@withContext if (file.delete() || !file.exists()) DeleteResult.Deleted else DeleteResult.Failed
        }
        val uri = Uri.parse(location)
        try {
            resolver.delete(uri, null, null)
            DeleteResult.Deleted
        } catch (e: SecurityException) {
            confirmation(uri, e)?.let(DeleteResult::NeedsConfirmation) ?: DeleteResult.Failed
        }
    }

    private fun confirmation(uri: Uri, e: SecurityException): IntentSender? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> MediaStore.createDeleteRequest(
            resolver,
            listOf(uri),
        ).intentSender

        e is RecoverableSecurityException -> e.userAction.actionIntent.intentSender

        else -> null
    }

    /** Every clip of [kind] that MediaStore shows this app; includes earlier installs' with permission. */
    suspend fun list(kind: ArchiveKind): List<ArchivedClip> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val folders = relativePaths(kind)
        val clips = mutableListOf<ArchivedClip>()
        val query = resolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.RELATIVE_PATH} IN (${folders.joinToString { "?" }}) AND " +
                "${MediaStore.Audio.Media.IS_PENDING} = 0",
            folders.toTypedArray(),
            null,
        )
        query?.use { cursor ->
            while (cursor.moveToNext()) {
                val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
                clips += ArchivedClip(
                    kind = kind,
                    name = cursor.getString(1).orEmpty(),
                    location = uri.toString(),
                    sizeBytes = cursor.getLong(2),
                    duration = cursor.getLong(3).takeIf { it > 0 }?.milliseconds ?: probeDuration(uri),
                    addedAtMillis = cursor.getLong(4) * MILLIS_PER_SECOND,
                )
            }
        }
        clips
    }

    /** MediaStore has no duration for some files; the file's own header does. */
    private fun probeDuration(uri: Uri): Duration {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.milliseconds
                ?: Duration.ZERO
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the length of a recording", e)
            Duration.ZERO
        } finally {
            retriever.release()
        }
    }

    /** Where new clips go. DIRECTORY_RECORDINGS exists from API 31. */
    private fun relativePath(kind: ArchiveKind): String = "${root()}/Parlo/${folder(kind)}/"

    /** Where to look: on API 31+ also Music, where Android 10 and 11 installs put their clips. */
    private fun relativePaths(kind: ArchiveKind): List<String> =
        listOf(relativePath(kind), "${Environment.DIRECTORY_MUSIC}/Parlo/${folder(kind)}/").distinct()

    private fun folder(kind: ArchiveKind) = if (kind == ArchiveKind.Call) "Calls" else "Voicemail"

    private fun root() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Environment.DIRECTORY_RECORDINGS
    } else {
        Environment.DIRECTORY_MUSIC
    }

    private companion object {
        const val TAG = "RecordingArchive"
        const val MIME_TYPE = "audio/mp4"
        const val CONTENT_SCHEME = "content://"
        const val MILLIS_PER_SECOND = 1_000L
    }
}
