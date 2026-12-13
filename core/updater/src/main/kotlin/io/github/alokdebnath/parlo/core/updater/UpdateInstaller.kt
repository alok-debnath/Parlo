package io.github.alokdebnath.parlo.core.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands a checked APK to Android's installer, which asks the user to confirm. */
internal class UpdateInstaller @Inject constructor(@ApplicationContext private val context: Context) {
    /** Whether the user has let Parlo install apps ("Install unknown apps"). */
    fun allowed(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Starts an install session for [apk]; the result arrives at [InstallResultReceiver]. False if it could not start. */
    suspend fun install(apk: File): Boolean = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        // A session left over from an earlier try would only be in the way.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // The user always confirms, so an update never replaces Parlo unasked, such as during a call.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
        }
        var sessionId = -1
        try {
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("parlo.apk", 0, apk.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                session.commit(resultIntent(sessionId).intentSender)
            }
            true
        } catch (e: IOException) {
            Log.w(TAG, "Could not start the install", e)
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not start the install", e)
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            false
        }
    }

    private fun resultIntent(sessionId: Int): PendingIntent {
        // Explicit, to a receiver no other app can reach. The installer fills in the result, so it
        // has to be mutable.
        val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    private companion object {
        const val TAG = "UpdateInstaller"
    }
}
