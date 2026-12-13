package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.Greeting
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Prepares the greeting as a WAV file's bytes for the recorder daemon. An empty result means "beep
 * only".
 *
 * The spoken greeting is made here, in the app, because the text-to-speech engine is bound to an
 * app and the shell process has none. The bytes then travel over the daemon's socket with the
 * answer request rather than through a shared directory: the daemon cannot read the app's private
 * storage, and the shared storage that both can read (`/sdcard/Android/data/…`) is blocked or
 * remapped on newer Android versions. Greetings are a few hundred kilobytes, which a loopback
 * socket carries in milliseconds.
 *
 * Synthesis takes about a second, so results are cached by text and language, and the assistant
 * prepares the greeting while the call is still ringing.
 */
@Singleton
class GreetingSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lines: GreetingText,
) {
    private val cacheDir get() = File(context.cacheDir, "greetings").apply { mkdirs() }

    /** One synthesis at a time: two would write the same file. */
    private val synthesis = Mutex()

    suspend fun load(greeting: Greeting): ByteArray = withContext(Dispatchers.IO) {
        when (greeting.kind) {
            GreetingChoice.ToneOnly -> ByteArray(0)
            GreetingChoice.RecordedFile -> readLimited(File(greeting.filePath).takeIf(::inAppStorage))
            GreetingChoice.Spoken -> speak(lines.resolve(greeting))?.let(::readLimited) ?: ByteArray(0)
        }
    }

    /** Only files in Parlo's own storage are read, whatever a restored backup says. */
    private fun inAppStorage(file: File): Boolean {
        val roots = listOfNotNull(context.filesDir, context.getExternalFilesDir(null), context.cacheDir)
        val path = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return roots.any { path.startsWith(it.canonicalPath + File.separator) }
    }

    private fun readLimited(file: File?): ByteArray = when {
        file == null || !file.isFile -> ByteArray(0)
        file.length() > Protocol.MAX_GREETING_BYTES -> ByteArray(0)
        else -> runCatching { file.readBytes() }.getOrDefault(ByteArray(0))
    }

    /** Synthesizes [text] to a WAV in the cache, or null when no engine could. */
    private suspend fun speak(line: SpokenLine): File? {
        val (text, locale) = line
        val file = File(cacheDir, "greeting_${cacheKey(text, locale)}.wav")
        if (touchIfCached(file)) return file
        return synthesis.withLock {
            // Another caller may have made it while this one waited.
            if (touchIfCached(file)) return@withLock file
            val done = withTimeoutOrNull(SYNTHESIS_TIMEOUT_MILLIS) {
                withContext(Dispatchers.Main) { synthesize(text, locale, file) }
            } ?: false
            if (!done) file.delete()
            prune()
            file.takeIf { done }
        }
    }

    /** Marks a cached file as just used, so [prune] drops the ones nobody asks for. */
    private fun touchIfCached(file: File): Boolean =
        (file.isFile && file.length() > 0).also { if (it) file.setLastModified(System.currentTimeMillis()) }

    /** Keeps the most recently used greetings; edited texts would otherwise pile up. */
    private fun prune() {
        cacheDir.listFiles()?.sortedByDescending(File::lastModified)?.drop(KEPT_GREETINGS)?.forEach(File::delete)
    }

    private fun cacheKey(text: String, locale: Locale): String =
        MessageDigest.getInstance("SHA-1").digest("${locale.toLanguageTag()}\n$text".toByteArray())
            .take(KEY_BYTES).joinToString("") { "%02x".format(it) }

    private suspend fun synthesize(text: String, locale: Locale, target: File): Boolean =
        suspendCancellableCoroutine { continuation ->
            var engine: TextToSpeech? = null
            fun finish(ok: Boolean) {
                if (continuation.isActive) continuation.resume(ok)
                engine?.shutdown()
            }
            engine = TextToSpeech(context) { status ->
                val tts = engine
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    finish(false)
                    return@TextToSpeech
                }
                val language = tts.setLanguage(locale)
                if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w(TAG, "No voice for $locale ($language)")
                    finish(false)
                    return@TextToSpeech
                }
                tts.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) = finish(target.length() > 0)

                        @Deprecated("Replaced by onError(String, Int)")
                        override fun onError(utteranceId: String?) = finish(false)
                    },
                )
                val queued = tts.synthesizeToFile(text, Bundle(), target, UTTERANCE_ID)
                if (queued != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "synthesizeToFile refused: $queued")
                    finish(false)
                }
            }
            continuation.invokeOnCancellation { engine?.shutdown() }
        }

    private companion object {
        const val TAG = "GreetingSource"
        const val UTTERANCE_ID = "parlo-greeting"
        const val SYNTHESIS_TIMEOUT_MILLIS = 15_000L
        const val KEPT_GREETINGS = 8
        const val KEY_BYTES = 10
    }
}
