package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A language the text-to-speech engine offers; [installed] is false while its voice data must be downloaded. */
data class VoiceLanguage(val tag: String, val installed: Boolean) {
    val locale: Locale get() = Locale.forLanguageTag(tag)
}

/**
 * The languages the phone's text-to-speech engine can speak. [followsPhone] is whether the phone's
 * own language has its voice installed.
 */
data class VoiceLanguages(val languages: List<VoiceLanguage>, val followsPhone: Boolean) {
    /** Whether the voice for [tag] is installed; a blank tag means the phone's language. */
    fun isInstalled(tag: String): Boolean =
        if (tag.isBlank()) followsPhone else languages.firstOrNull { it.tag == tag }?.installed == true
}

/** Asks the text-to-speech engine which languages it has. */
@Singleton
class VoiceLanguageLoader @Inject constructor(@ApplicationContext private val context: Context) {
    /** The engine's languages, or null when no engine started in time. */
    suspend fun load(): VoiceLanguages? = withTimeoutOrNull(ENGINE_TIMEOUT_MILLIS) {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                var engine: TextToSpeech? = null
                engine = TextToSpeech(context) { status ->
                    val tts = engine
                    val result = if (status == TextToSpeech.SUCCESS && tts != null) read(tts) else null
                    if (continuation.isActive) continuation.resume(result)
                    tts?.shutdown()
                }
                continuation.invokeOnCancellation { engine?.shutdown() }
            }
        }
    }

    private fun read(tts: TextToSpeech): VoiceLanguages {
        val languages = runCatching { tts.availableLanguages }.getOrNull().orEmpty()
            .filter { it.language.isNotEmpty() }
            .map { VoiceLanguage(it.toLanguageTag(), installed(tts, it)) }
            .distinctBy { it.tag }
            .sortedBy { it.locale.getDisplayName(Locale.getDefault()).lowercase() }
        return VoiceLanguages(languages, followsPhone = installed(tts, Locale.getDefault()))
    }

    private fun installed(tts: TextToSpeech, locale: Locale): Boolean =
        isVoiceInstalled(tts.isLanguageAvailable(locale))

    private companion object {
        const val ENGINE_TIMEOUT_MILLIS = 5_000L
    }
}

/** Whether a [TextToSpeech.isLanguageAvailable] answer means the voice can speak now. */
internal fun isVoiceInstalled(availability: Int): Boolean = availability >= TextToSpeech.LANG_AVAILABLE
