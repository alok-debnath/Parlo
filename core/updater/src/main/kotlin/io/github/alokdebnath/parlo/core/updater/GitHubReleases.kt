package io.github.alokdebnath.parlo.core.updater

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** What asking GitHub for the latest release gave. */
internal sealed interface LatestRelease {
    /** A new answer, with its ETag for asking again cheaply. */
    data class Fresh(val body: String, val etag: String?) : LatestRelease

    /** Same as the answer cached under the ETag sent. */
    data object NotModified : LatestRelease

    /** No answer: [offline] when GitHub could not be reached; otherwise it had none (private repository, rate limit). */
    data class Unavailable(val offline: Boolean) : LatestRelease
}

/**
 * Talks to GitHub without an account. Requests carry only a "Parlo" User-Agent (GitHub requires
 * one) and the ETag of the last answer: nothing about the user or the phone.
 */
internal class GitHubReleases @Inject constructor() {
    suspend fun latest(etag: String?): LatestRelease = withContext(Dispatchers.IO) {
        val connection = try {
            URL(LATEST_URL).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return@withContext LatestRelease.Unavailable(offline = true)
        }
        try {
            connection.setUp()
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (etag != null) connection.setRequestProperty("If-None-Match", etag)
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = connection.inputStream.use { input ->
                        val bytes = input.readAtMost(MAX_RELEASE_BYTES + 1)
                        if (bytes.size >
                            MAX_RELEASE_BYTES
                        ) {
                            return@withContext LatestRelease.Unavailable(offline = false)
                        }
                        bytes.decodeToString()
                    }
                    LatestRelease.Fresh(body, connection.getHeaderField("ETag"))
                }

                HttpURLConnection.HTTP_NOT_MODIFIED -> LatestRelease.NotModified

                // 404 while the repository is private or has no release yet, 403 when rate limited.
                else -> LatestRelease.Unavailable(offline = false)
            }
        } catch (_: IOException) {
            LatestRelease.Unavailable(offline = true)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Downloads [url] to [target], reporting progress from 0 to 1. False if it fails or comes out
     * a different size than [expectedSize] (when known); nothing is left at [target] then.
     */
    suspend fun download(url: String, target: File, expectedSize: Long, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val partial = File(target.path + ".part")
            target.delete()
            var done = false
            try {
                done = fetch(url, partial, expectedSize, onProgress) && partial.renameTo(target)
            } catch (_: IOException) {
                done = false
            } catch (_: SecurityException) {
                done = false
            } catch (_: ClassCastException) {
                // Not an HTTP(S) address.
                done = false
            } finally {
                // Also when cancelled.
                if (!done) partial.delete()
            }
            done
        }

    private suspend fun fetch(url: String, into: File, expectedSize: Long, onProgress: (Float) -> Unit): Boolean {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.setUp()
            // GitHub redirects to its file host; both are HTTPS, which HttpURLConnection follows.
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return false
            val total = expectedSize.takeIf { it > 0 } ?: connection.contentLengthLong
            var copied = 0L
            connection.inputStream.use { input ->
                into.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (copied > MAX_APK_BYTES) return false
                        if (total > 0) onProgress((copied.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
            return expectedSize <= 0 || copied == expectedSize
        } finally {
            connection.disconnect()
        }
    }

    private fun HttpURLConnection.setUp() {
        connectTimeout = TIMEOUT_MILLIS
        readTimeout = TIMEOUT_MILLIS
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Parlo")
    }

    private companion object {
        const val LATEST_URL = "https://api.github.com/repos/alok-debnath/Parlo/releases/latest"
        const val TIMEOUT_MILLIS = 20_000
        const val BUFFER_BYTES = 64 * 1024
        const val MAX_RELEASE_BYTES = 512 * 1024
        const val MAX_APK_BYTES = 200L * 1024 * 1024
    }
}

/** Reads at most [limit] bytes. */
private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
