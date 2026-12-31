package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The daemon's secret, kept in [directory]. During a handover the old daemon knows [current] and
 * the new one will know the pending token; whichever the daemon proves it holds is the one to
 * keep, so an app that dies mid-handover still finds the new daemon.
 */
internal class TokenStore(private val directory: File) {
    private val lock = Any()
    private val currentFile = File(directory, "token")
    private val pendingFile = File(directory, "token.pending")

    /** Bumped whenever the tokens change, so a check made under an earlier token is not trusted. */
    @Volatile
    var generation = 0
        private set

    /** The saved token as hex, or null when there is none or it is damaged. */
    fun current(): String? = read(currentFile)

    /** Tokens to try, in order: the current one, then one waiting for a handover to finish. */
    fun candidates(): List<ByteArray> = synchronized(lock) {
        listOfNotNull(read(currentFile), read(pendingFile)).map(Protocol::tokenBytes)
    }

    /** The saved token, or a new saved one when there is none. */
    fun currentOrNew(): String = synchronized(lock) { current() ?: newCurrent() }

    /** A new token, saved as the current one; any pending token is dropped. */
    fun newCurrent(): String = Protocol.newToken().also { token ->
        synchronized(lock) {
            write(currentFile, token)
            pendingFile.delete()
            generation++
        }
    }

    /** Keep a working daemon reachable if a replacement launch is refused. */
    fun prepareReplacement(): String? = synchronized(lock) {
        if (current() == null) runCatching { newCurrent() }.getOrNull() else Protocol.newToken().takeIf(::savePending)
    }

    /** Saves [token] beside the current one before the old daemon is asked to start a daemon with it. False if it can't be saved. */
    fun savePending(token: String): Boolean = synchronized(lock) {
        runCatching { write(pendingFile, token) }.isSuccess
    }

    fun dropPending() = synchronized(lock) { pendingFile.delete() }

    /** The daemon proved it holds the pending token: it becomes the current one. */
    fun promotePending() = synchronized(lock) {
        if (!pendingFile.isFile) return@synchronized
        runCatching { Files.move(pendingFile.toPath(), currentFile.toPath(), StandardCopyOption.ATOMIC_MOVE) }
        generation++
    }

    private fun read(file: File): String? = runCatching {
        file.readText().trim().also { Protocol.tokenBytes(it) }
    }.getOrNull()?.takeIf { it.length == TOKEN_LENGTH }

    /** Writes to a temporary file and renames it, so a reader never sees half a token. */
    private fun write(target: File, token: String) {
        directory.mkdirs()
        val temporary = File(directory, "${target.name}.tmp")
        temporary.writeText(token)
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        const val TOKEN_LENGTH = 64
    }
}
