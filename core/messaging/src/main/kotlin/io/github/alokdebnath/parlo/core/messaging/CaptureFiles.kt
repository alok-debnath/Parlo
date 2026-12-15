package io.github.alokdebnath.parlo.core.messaging

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Files Parlo makes for a message about to be sent: a photo from the camera, a recorded voice
 * message, a contact card. They live in the cache folder and are handed out through a FileProvider
 * ([uriOf]), so the camera app may write one and the MMS sender may read it.
 */
object CaptureFiles {
    /** An empty file with a fresh name in the capture folder, e.g. `photo-123.jpg`. */
    fun create(context: Context, prefix: String, extension: String): File {
        val folder = File(context.cacheDir, FOLDER).apply { mkdirs() }
        pruneOld(folder)
        return File(folder, "$prefix-${System.currentTimeMillis()}.$extension")
    }

    fun uriOf(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.capture", file)

    /** Files nobody sent are cleared after a day, so abandoned drafts don't pile up. */
    private fun pruneOld(folder: File) {
        val cutoff = System.currentTimeMillis() - MAX_AGE_MILLIS
        folder.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    private const val FOLDER = "capture"
    private const val MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L
}
