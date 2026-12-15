package io.github.alokdebnath.parlo.core.messaging

import java.text.Normalizer

/**
 * Swaps the letters and marks a text message can't carry cheaply for plain ones. A message with any
 * character outside the GSM 7-bit alphabet is sent as UCS-2, which fits 70 characters in a text
 * instead of 160, so a curly quote or an "ž" can cost more than a whole extra text.
 *
 * Characters already in the GSM alphabet (é, ü, ñ, £ and the like), emoji and other scripts
 * (Devanagari, Malayalam, ...) are left as they are.
 */
object SimpleCharacters {
    fun simplify(text: String): String {
        var out: StringBuilder? = null
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val width = Character.charCount(cp)
            val plain = plainOf(cp)
            if (plain == null) {
                out?.appendCodePoint(cp)
            } else {
                // Copy what was untouched so far the first time something changes.
                if (out == null) out = StringBuilder(text.length).append(text, 0, i)
                out.append(plain)
            }
            i += width
        }
        return out?.toString() ?: text
    }

    /** What [cp] becomes, or null to keep it. */
    private fun plainOf(cp: Int): String? {
        if (cp < ASCII_LIMIT || cp in GSM_LETTERS) return null
        REPLACEMENTS[cp]?.let { return it }
        if (Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN) return null
        // Accents come off: "ž" is "z" plus a combining caron.
        val base = Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFKD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return base.takeIf { it.isNotEmpty() && it.all { c -> c.code < ASCII_LIMIT } }
    }

    private const val ASCII_LIMIT = 0x80

    /** The GSM 7-bit alphabet beyond ASCII (default and extension tables). */
    private val GSM_LETTERS: Set<Int> =
        "£¥èéùìòÇØøÅåΔΦΓΛΩΠΨΣΘΞÆæßÉ¤¡ÄÖÑÜ§¿äöñüà€".map { it.code }.toSet()

    private val REPLACEMENTS: Map<Int, String> = buildMap {
        fun map(chars: String, to: String) = chars.forEach { put(it.code, to) }
        fun mapCodes(codes: IntArray, to: String) = codes.forEach { put(it, to) }
        map("‘’‚‛′´ʼ`", "'")
        map("“”„‟″«»", "\"")
        map("‐‑‒–—―−", "-")
        map("…", "...")
        // Every kind of space, including the no-break ones.
        mapCodes(intArrayOf(0x00A0, 0x1680, 0x202F, 0x205F, 0x3000), " ")
        mapCodes(IntArray(0x200A - 0x2000 + 1) { 0x2000 + it }, " ")
        // Marks with no width.
        mapCodes(intArrayOf(0x00AD, 0x2060, 0xFEFF), "")
        map("•●▪", "*")
        map("·∙", ".")
        map("‹", "<")
        map("›", ">")
        map("×", "x")
        map("÷", "/")
        map("°", "o")
        map("™", "TM")
        map("©", "(c)")
        map("®", "(R)")
        map("½", "1/2")
        map("¼", "1/4")
        map("¾", "3/4")
        // Letters with no accent to take off.
        map("Ł", "L")
        map("ł", "l")
        map("ĐÐ", "D")
        map("đð", "d")
        map("ı", "i")
        map("Œ", "OE")
        map("œ", "oe")
        map("Þ", "Th")
        map("þ", "th")
        map("ẞ", "SS")
    }
}
