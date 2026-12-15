package io.github.alokdebnath.parlo.core.messaging

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands MMS files to the system's MMS service, which runs in the phone process: the message to send
 * is read from here, and a downloaded message is written here. Not exported; the service gets a
 * one-off grant for each file. Only plain names inside the app's MMS cache folder are served.
 */
class MmsFileProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException("No context")
        val name = uri.lastPathSegment?.takeIf { SAFE_NAME.matches(it) } ?: throw FileNotFoundException("Bad name")
        val file = File(folder(context), name)
        val access = if (mode.contains('w')) {
            ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_TRUNCATE
        } else {
            ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, access)
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null

    override fun getType(uri: Uri): String = PDU_TYPE

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    companion object {
        private const val PDU_TYPE = "application/vnd.wap.mms-message"
        private val SAFE_NAME = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]*")

        fun folder(context: Context): File = File(context.cacheDir, "mms").apply { mkdirs() }

        fun file(context: Context, name: String): File = File(folder(context), name)

        fun uriOf(context: Context, name: String): Uri = Uri.Builder()
            .scheme("content")
            .authority("${context.packageName}.mms")
            .appendPath(name)
            .build()
    }
}
