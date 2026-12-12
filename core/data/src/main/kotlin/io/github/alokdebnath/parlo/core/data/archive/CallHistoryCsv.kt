package io.github.alokdebnath.parlo.core.data.archive

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import java.time.Instant

/** The call history as a CSV file's text, for export. */
object CallHistoryCsv {
    const val HEADER = "date,number,name,type,duration_seconds,sim"

    /**
     * Writes the header and one line per call to [out]. [nameFor] gives the name to show for a call
     * (a contact's current name, say); it falls back to the call log's cached name.
     */
    fun write(out: Appendable, calls: List<CallLogEntry>, nameFor: (CallLogEntry) -> String? = { null }) {
        out.appendLine(HEADER)
        calls.forEach { call ->
            out.appendLine(
                listOf(
                    Instant.ofEpochMilli(call.dateMillis).toString(),
                    call.number,
                    (nameFor(call) ?: call.cachedName).orEmpty(),
                    call.type.name,
                    call.durationSeconds.toString(),
                    call.account?.label.orEmpty(),
                ).joinToString(",") { it.csvField() },
            )
        }
    }

    /**
     * Quotes a field that holds a comma, a quote or a line break. A field starting like a formula
     * (=, +, -, @) gets a leading apostrophe, so a spreadsheet shows it instead of running it.
     */
    internal fun String.csvField(): String {
        // A phone number like "+91 98765" or "-1" is data, not a formula.
        val looksLikeFormula = isNotEmpty() && this[0] in FORMULA_STARTS && !PLAIN_NUMBER.matches(this)
        val safe = if (looksLikeFormula) "'$this" else this
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }

    private val FORMULA_STARTS = charArrayOf('=', '+', '-', '@')
    private val PLAIN_NUMBER = Regex("[+-]?[0-9 ()#*.,;-]+")
}
