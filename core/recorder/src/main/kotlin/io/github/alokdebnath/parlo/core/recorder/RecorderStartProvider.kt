package io.github.alokdebnath.parlo.core.recorder

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.FileNotFoundException
import java.io.IOException

/** What a computer needs to start the recorder over USB debugging. */
object UsbStart {
    /** The provider's authority; follows the application id, so debug builds differ. */
    fun authority(packageName: String) = "$packageName.recorder.start"

    /** Run in a computer's terminal with the phone attached by cable and USB debugging on. */
    fun command(packageName: String) =
        "adb shell \"content read --uri content://${authority(packageName)}/$SCRIPT_PATH | sh\""

    internal const val SCRIPT_PATH = "script"
}

/**
 * Serves the recorder's start script to `adb shell`, for people who start it from a computer
 * over USB rather than from the phone over wireless debugging:
 * `content read --uri content://<authority>/script | sh`.
 *
 * The provider is exported so the shell can reach it, so [openFile] is the gate: the script
 * carries a fresh token, and only the shell user (or root) may have it.
 */
class RecorderStartProvider : ContentProvider() {
    // Providers are created at process start; nothing heavy happens until a read.
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        // The caller is the process on the other end of the binder call, not this app. A call
        // from inside the app would report its own uid, which is also refused.
        val caller = Binder.getCallingUid()
        if (caller != Process.SHELL_UID && caller != ROOT_UID) {
            throw SecurityException("Only the shell may start the recorder")
        }
        if (mode != "r") throw SecurityException("Read-only")
        if (uri.pathSegments != listOf(UsbStart.SCRIPT_PATH)) throw FileNotFoundException(uri.toString())
        val context = requireNotNull(context)
        val script = EntryPointAccessors.fromApplication(context, Entry::class.java)
            .recorderManager()
            .usbStartScript()
        // A script is far smaller than a pipe's buffer, so writing it here cannot block.
        val (read, write) = ParcelFileDescriptor.createPipe()
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(script.toByteArray()) }
        } catch (e: IOException) {
            read.close()
            write.close()
            throw e
        }
        return read
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    internal interface Entry {
        fun recorderManager(): RecorderManager
    }

    private companion object {
        const val ROOT_UID = 0
    }
}
