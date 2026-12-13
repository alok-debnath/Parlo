package io.github.alokdebnath.parlo.core.recorder

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.Greeting
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** What a spoken greeting says and the language of the voice that says it. */
data class SpokenLine(val text: String, val locale: Locale)

/** Which language the built-in greeting text is read in. Free of Android, so it is unit tested. */
internal object GreetingLanguage {
    /**
     * The language for the built-in text: the language the user chose if Parlo has the text in it,
     * else the phone's languages in order, else English. [hasTranslation] says whether the text
     * exists in a language. [chosen] is null when the user follows the phone's language.
     */
    fun builtInTextLocale(chosen: Locale?, device: List<Locale>, hasTranslation: (Locale) -> Boolean): Locale =
        (listOfNotNull(chosen) + device).firstOrNull(hasTranslation) ?: Locale.ENGLISH

    /** The locale for a language tag, or null for a blank tag (follow the phone) or a malformed one. */
    fun parse(tag: String): Locale? = tag.takeIf { it.isNotBlank() }
        ?.let(Locale::forLanguageTag)
        ?.takeIf { it.language.isNotEmpty() }
}

/**
 * Turns a [Greeting] into the line to speak. Custom text is read in the chosen language (or the
 * phone's). The built-in text is read in the language it is written in, so a voice never reads
 * words of another language.
 */
@Singleton
class GreetingText @Inject constructor(@ApplicationContext private val context: Context) {
    fun resolve(greeting: Greeting): SpokenLine {
        val chosen = GreetingLanguage.parse(greeting.languageTag)
        if (greeting.text.isNotBlank()) return SpokenLine(greeting.text, chosen ?: Locale.getDefault())
        val locale = GreetingLanguage.builtInTextLocale(chosen, deviceLocales(), ::hasTranslation)
        return SpokenLine(builtIn(locale), locale)
    }

    // Only the full build, shipped as APKs, has this class; no bundle splits the languages away.
    @SuppressLint("AppBundleLocaleChanges")
    private fun builtIn(locale: Locale): String {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(configuration).getString(R.string.core_recorder_default_greeting)
    }

    /** English is the source text; any other language has it only if its text differs from English. */
    private fun hasTranslation(locale: Locale): Boolean =
        locale.language == Locale.ENGLISH.language || builtIn(locale) != builtIn(Locale.ENGLISH)

    private fun deviceLocales(): List<Locale> {
        val locales = context.resources.configuration.locales
        return List(locales.size()) { locales[it] }
    }
}
