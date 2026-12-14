package io.github.alokdebnath.parlo.core.designsystem.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fails when UI code fills a surface with a made-up colour, such as `primary.copy(alpha = 0.08f)`
 * passed to `Modifier.background` or `containerColor`. Such a fill is in no row of [Backdrop], so
 * `SurfaceContrastTest` never checks it, and it can blend into the page unseen. Add a [Backdrop]
 * layer instead.
 *
 * A fill that is deliberately not a layer (a photo scrim, a preview drawing) goes in
 * `adhoc-fills-allowlist.txt`, one per line as `path :: code :: reason`, matched on the file and
 * the trimmed line so it survives edits elsewhere in the file. Entries that no longer match
 * anything also fail, so the list cannot rot.
 */
class AdHocFillsTest {
    private val fill = Regex("""(\.background\(|containerColor\s*=|\bcontainer\s*=|\bSurface\()""")
    private val alpha = Regex("""\.copy\(\s*alpha""")

    @Test
    fun noUnlistedAdHocFills() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").exists() }
        val allowed = allowlist().toMutableSet()
        val found = sources(root).flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            val lines = file.readLines()
            lines.indices.mapNotNull { index ->
                val line = lines[index].trim()
                // A call split after its opening bracket keeps its argument on the next line.
                val statement = if (line.endsWith("(") &&
                    fill.containsMatchIn(line)
                ) {
                    line + lines.getOrElse(index + 1) { "" }.trim()
                } else {
                    line
                }
                if (fill.containsMatchIn(statement) && alpha.containsMatchIn(statement)) {
                    Triple(path, line, index + 1)
                } else {
                    null
                }
            }
        }
        val unlisted = found.filter { (path, line, _) -> !allowed.remove(path to line) }
        assertTrue(
            "Ad-hoc fills found. Use a Backdrop layer (core/designsystem theme/Layers.kt), or allowlist with a " +
                "reason in adhoc-fills-allowlist.txt:\n" +
                unlisted.joinToString("\n") { (path, line, number) -> "  - $path:$number  $line" },
            unlisted.isEmpty(),
        )
        assertTrue(
            "Allowlist entries that match nothing (remove them):\n" +
                allowed.joinToString("\n") { (path, line) -> "  - $path :: $line" },
            allowed.isEmpty(),
        )
    }

    private fun allowlist(): List<Pair<String, String>> =
        checkNotNull(javaClass.getResourceAsStream("adhoc-fills-allowlist.txt")) { "allowlist missing" }
            .bufferedReader().readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { entry ->
                val (path, code, reason) = entry.split(" :: ", limit = 3).also {
                    require(it.size == 3 && it[2].isNotBlank()) {
                        "Allowlist line needs path :: code :: reason: $entry"
                    }
                }
                path.trim() to code.trim()
            }

    /** The app's UI code; tests and generated files are not drawn on screen. */
    private fun sources(root: File): List<File> = root.walkTopDown()
        .onEnter { it.name != "build" && it.name != ".git" && it.name != "test" && it.name != "androidTest" }
        .filter { it.extension == "kt" && it.invariantSeparatorsPath.contains("/src/") }
        .filter { path -> listOf("/feature/", "/core/", "/app/").any { path.invariantSeparatorsPath.contains(it) } }
        .toList()
}
