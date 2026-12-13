package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.util.Log
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/** What asking Shizuku for permission ended with. */
enum class ShizukuPermissionResult {
    Granted,
    Denied,

    /** The user chose "Deny and don't ask again": only Shizuku's own app can allow Parlo now. */
    DeniedForGood,

    /** Shizuku isn't running, so it can't be asked. */
    NotRunning,
}

/**
 * Runs the recorder's start script through Shizuku (https://shizuku.rikka.app), which runs as the
 * shell user when started over wireless debugging or USB, or as root on rooted phones. The script
 * goes in on the shell's standard input, so the token never shows in a process list.
 */
internal object ShizukuShell {
    const val PACKAGE = "moe.shizuku.privileged.api"

    private val requestCodes = AtomicInteger(REQUEST_CODE_BASE)

    private val _running by lazy {
        MutableStateFlow(isRunning()).also { flow ->
            // Shizuku tells Parlo when its service comes and goes; no polling needed.
            Shizuku.addBinderReceivedListenerSticky { flow.value = true }
            Shizuku.addBinderDeadListener { flow.value = false }
        }
    }

    /** Whether Shizuku's service is up, kept current by Shizuku's own callbacks. */
    val running: StateFlow<Boolean> get() = _running

    fun state(context: Context): ShizukuState {
        val installed = context.isPackageInstalled(PACKAGE)
        return try {
            when {
                // Sui (Shizuku as a root module) runs without the app, so a live service counts as installed.
                !Shizuku.pingBinder() -> if (installed) ShizukuState.NotRunning else ShizukuState.NotInstalled

                Shizuku.isPreV11() -> ShizukuState.TooOld

                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.Ready

                else -> ShizukuState.NoPermission
            }
        } catch (_: RuntimeException) {
            // The service died between two calls.
            if (installed) ShizukuState.NotRunning else ShizukuState.NotInstalled
        }
    }

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    /** Shows Shizuku's "Allow Parlo?" dialog and waits for the answer. */
    suspend fun requestPermission(): ShizukuPermissionResult {
        if (!isRunning()) return ShizukuPermissionResult.NotRunning
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                return ShizukuPermissionResult.Granted
            }
            if (Shizuku.shouldShowRequestPermissionRationale()) return ShizukuPermissionResult.DeniedForGood
        } catch (_: RuntimeException) {
            // The service went away after the ping.
            return ShizukuPermissionResult.NotRunning
        }
        val code = requestCodes.incrementAndGet()
        return suspendCancellableCoroutine { continuation ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != code) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    val result = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        ShizukuPermissionResult.Granted
                    } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                        ShizukuPermissionResult.DeniedForGood
                    } else {
                        ShizukuPermissionResult.Denied
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            continuation.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
            try {
                Shizuku.requestPermission(code)
            } catch (e: IllegalStateException) {
                // The service went away between the check and the request.
                Shizuku.removeRequestPermissionResultListener(listener)
                continuation.resume(ShizukuPermissionResult.NotRunning)
            }
        }
    }

    /**
     * Runs [script] in a shell started by Shizuku and waits up to [timeoutMillis] for it. True when
     * it ran to the end; the caller checks the daemon itself.
     */
    suspend fun run(script: String, timeoutMillis: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val service = IShizukuService.Stub.asInterface(Shizuku.getBinder()) ?: return@withContext false
            val process = service.newProcess(arrayOf("sh"), null, null)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(process.outputStream).bufferedWriter().use {
                    it.write(script + "\nexit\n")
                }
                process.waitForTimeout(timeoutMillis, "MILLISECONDS")
            } finally {
                runCatching { if (process.alive()) process.destroy() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // RemoteException, SecurityException (no permission) or the service dying mid-call.
            Log.w(TAG, "Shizuku could not run the start script", e)
            false
        }
    }

    private const val TAG = "ShizukuShell"
    private const val REQUEST_CODE_BASE = 4_200
}
