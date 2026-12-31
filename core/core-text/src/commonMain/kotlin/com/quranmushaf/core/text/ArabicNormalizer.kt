package com.quranmushaf.core.text

/**
 * Single source of truth for normalizing Quranic Uthmani & ASR Arabic text
 * before similarity matching and indexing.
 */
object ArabicNormalizer {

    private val diacriticsAndMarks = Regex(
        "[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u08D3-\u08FF]"
    )
    private val nonArabicLettersOrSpaces = Regex("[^\u0621-\u064A\\s]")
    private val multiWhitespace = Regex("\\s+")

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val stripped = diacriticsAndMarks.replace(raw, "")
        val unified = buildString(stripped.length) {
            for (ch in stripped) {
                when (ch) {
                    '\u0622', '\u0623', '\u0625', '\u0671' -> append('\u0627') // آ أ إ ٱ -> ا
                    '\u0629' -> append('\u0647') // ة -> ه
                    '\u0649' -> append('\u064A') // ى -> ي
                    '\u0624' -> append('\u0648') // ؤ -> و
                    '\u0626' -> append('\u064A') // ئ -> ي
                    else -> append(ch)
                }
            }
        }
        return nonArabicLettersOrSpaces
            .replace(unified, " ")
            .replace(multiWhitespace, " ")
            .trim()
    }

    fun tokenize(raw: String): List<String> {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(' ')
    }
}
