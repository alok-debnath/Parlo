package io.github.alokdebnath.parlo.core.messaging

/** A contact card as it is shown in a chat. */
data class VCardContact(val name: String, val numbers: List<String>, val emails: List<String>)

/** Makes and reads vCard 3.0 contact cards (`text/x-vcard`), the format phones send as a contact. */
object VCards {
    const val MIME_TYPE = "text/x-vcard"

    fun build(name: String, numbers: List<String>, emails: List<String>): String = buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        append("N:").append(escape(name)).append(";;;;\r\n")
        append("FN:").append(escape(name)).append("\r\n")
        numbers.forEach { append("TEL;TYPE=CELL:").append(escape(it)).append("\r\n") }
        emails.forEach { append("EMAIL;TYPE=INTERNET:").append(escape(it)).append("\r\n") }
        append("END:VCARD\r\n")
    }

    /** The first card in [text]; null when it holds no name and no number. */
    fun parse(text: String): VCardContact? {
        var name = ""
        var structured = ""
        val numbers = ArrayList<String>()
        val emails = ArrayList<String>()
        // A long line may be folded onto the next one, which starts with a space or tab.
        text.replace(Regex("\r?\n[ \t]"), "").lineSequence().forEach { line ->
            val colon = line.indexOf(':')
            if (colon < 0) return@forEach
            val key = line.substring(0, colon).substringBefore(';').uppercase().substringAfterLast('.')
            val value = unescape(line.substring(colon + 1)).trim()
            when (key) {
                "FN" -> if (name.isEmpty()) name = value
                "N" -> if (structured.isEmpty()) structured = structuredName(line.substring(colon + 1))
                "TEL" -> if (value.isNotEmpty()) numbers += value
                "EMAIL" -> if (value.isNotEmpty()) emails += value
            }
        }
        val shown = name.ifEmpty { structured }
        return if (shown.isEmpty() && numbers.isEmpty()) null else VCardContact(shown, numbers, emails)
    }

    /** "Family;Given;Middle;Prefix;Suffix" as "Given Middle Family". */
    private fun structuredName(value: String): String {
        val parts = value.split(';').map { unescape(it).trim() }
        return listOf(parts.getOrNull(1), parts.getOrNull(2), parts.getOrNull(0))
            .filterNot { it.isNullOrEmpty() }.joinToString(" ")
    }

    private fun escape(value: String) = value
        .replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace("\r\n", "\\n").replace("\n", "\\n")

    private fun unescape(value: String): String {
        if ('\\' !in value) return value
        return buildString {
            var i = 0
            while (i < value.length) {
                val c = value[i]
                if (c == '\\' && i + 1 < value.length) {
                    val next = value[++i]
                    append(if (next == 'n' || next == 'N') '\n' else next)
                } else {
                    append(c)
                }
                i++
            }
        }
    }
}
