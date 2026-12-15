package io.github.alokdebnath.parlo.core.messaging.insight

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android's regex engine (ICU) rejects some flags the JVM accepts, and these tests run on the JVM,
 * so they would pass while the app crashes on the phone. The Unicode-classes flag (U) is the one
 * that bit: Android's \w and \b are already Unicode, and patterns spell out [\p{L}] where needed.
 */
class AndroidRegexTest {
    @Test
    fun `no pattern uses a flag Android rejects`() {
        val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("sources not found from ${File(".").absolutePath}", sources.isNotEmpty())
        val offenders = sources.filter { file ->
            val text = file.readText()
            Regex("""\(\?[a-zA-Z]*U[a-zA-Z]*[):]""").containsMatchIn(text) || "UNICODE_CHARACTER_CLASS" in text
        }
        assertTrue("Android can't compile these: $offenders", offenders.isEmpty())
    }
}
