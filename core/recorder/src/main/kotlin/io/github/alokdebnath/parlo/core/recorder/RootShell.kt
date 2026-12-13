package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** How a root shell run ended. */
internal sealed interface RootResult {
    data class Done(val exitCode: Int, val output: String) : RootResult

    /** `su` is missing, or the root app refused (Magisk returns at once; KernelSU hides `su`). */
    data object Refused : RootResult

    /** No answer in time; the root app's prompt may still be waiting for the user. */
    data object TimedOut : RootResult
}

/**
 * Runs shell scripts as root through `su`, for phones that are rooted with Magisk, KernelSU, APatch
 * or similar. The script goes in on `su`'s standard input, never on its command line, so the
 * recorder's token never shows in a process list.
 */
internal object RootShell {
    /**
     * Whether this phone looks rooted, without asking `su` (which would pop up the root app's
     * prompt). KernelSU and APatch only show `su` to apps already allowed, so their apps count too.
     */
    fun looksRooted(context: Context): Boolean = suOnDisk() || ROOT_APPS.any(context::isPackageInstalled)

    private fun suOnDisk(): Boolean {
        val path = System.getenv("PATH").orEmpty().split(':').filter { it.isNotEmpty() }
        return (path + EXTRA_DIRS).distinct().any { dir ->
            runCatching { File(dir, "su").exists() }.getOrDefault(false)
        }
    }

    /**
     * Asks for root by running `id`. The first time, the root app asks the user, so this waits up
     * to [timeoutMillis] for them; later calls are answered at once.
     */
    suspend fun requestAccess(timeoutMillis: Long = ACCESS_TIMEOUT_MILLIS): RootResult =
        run("id\n", timeoutMillis).let { result ->
            if (result is RootResult.Done && !result.output.contains("uid=0")) RootResult.Refused else result
        }

    /** Runs [script] as root and waits for it to end, up to [timeoutMillis]. */
    suspend fun run(script: String, timeoutMillis: Long): RootResult = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder("su").redirectErrorStream(true).start()
        } catch (e: IOException) {
            Log.i(TAG, "su is not available: ${e.message}")
            return@withContext RootResult.Refused
        }
        try {
            // A refusing su may exit before reading, which breaks the pipe; that is a refusal.
            val written = runCatching {
                process.outputStream.bufferedWriter().use { it.write(script + "\nexit\n") }
            }.isSuccess
            val finished = runInterruptible { process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS) }
            when {
                !finished -> RootResult.TimedOut

                !written -> RootResult.Refused

                else -> {
                    // Only what is already there: a child that kept the pipe open must not block us.
                    val input = process.inputStream
                    val output = ByteArray(input.available().coerceAtMost(MAX_OUTPUT)).let { bytes ->
                        String(bytes, 0, input.read(bytes).coerceAtLeast(0))
                    }
                    val code = process.exitValue()
                    if (code != 0 && output.contains("denied", ignoreCase = true)) {
                        RootResult.Refused
                    } else {
                        RootResult.Done(code, output)
                    }
                }
            }
        } finally {
            if (process.isAlive) process.destroy()
        }
    }

    private const val TAG = "RootShell"
    private const val MAX_OUTPUT = 4_096

    /** Enough for the user to read the root app's prompt and tap Allow. */
    private const val ACCESS_TIMEOUT_MILLIS = 30_000L

    private val EXTRA_DIRS = listOf("/system/bin", "/system/xbin", "/sbin", "/su/bin", "/debug_ramdisk", "/vendor/bin")

    /** Root managers; listed in the manifest's queries so they are visible. */
    private val ROOT_APPS = listOf(
        "com.topjohnwu.magisk",
        "io.github.vvb2060.magisk",
        "io.github.huskydg.magisk",
        "me.weishu.kernelsu",
        "com.rifsxd.ksunext",
        "me.bmax.apatch",
    )
}

/** Whether [packageName] is installed and visible to Parlo (see the manifest's queries). */
internal fun Context.isPackageInstalled(packageName: String): Boolean = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0)
    }
    true
} catch (_: PackageManager.NameNotFoundException) {
    false
}
