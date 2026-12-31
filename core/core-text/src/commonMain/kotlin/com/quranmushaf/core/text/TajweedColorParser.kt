package com.quranmushaf.core.text

import com.quranmushaf.core.model.TajweedRule
import com.quranmushaf.core.model.TajweedSegment

/**
 * Parses QUL / Quran.com inline Tajweed markup tags (`<tajweed class=...>...</tajweed>`)
 * into typed [TajweedSegment] chunks for color-coded Mushaf rendering.
 * Always strips any stray/unclosed HTML tags so raw markup can never leak to the UI.
 */
object TajweedColorParser {

    private val tagPattern = Regex(
        """<tajweed\s+class=["']?([a-zA-Z0-9_-]+)["']?\s*>(.*?)</tajweed>""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )
    private val strayTagPattern = Regex("""</?[a-zA-Z][^>]*>""")

    fun parse(markup: String): List<TajweedSegment> {
        if (markup.isEmpty()) return emptyList()
        val segments = mutableListOf<TajweedSegment>()
        var cursor = 0

        for (match in tagPattern.findAll(markup)) {
            if (match.range.first > cursor) {
                val plain = stripStrayTags(markup.substring(cursor, match.range.first))
                if (plain.isNotEmpty()) {
                    segments += TajweedSegment(plain, TajweedRule.PLAIN)
                }
            }
            val cssClass = match.groupValues[1]
            val innerText = stripStrayTags(match.groupValues[2])
            if (innerText.isNotEmpty()) {
                segments += TajweedSegment(innerText, mapCssClassToRule(cssClass))
            }
            cursor = match.range.last + 1
        }

        if (cursor < markup.length) {
            val tail = stripStrayTags(markup.substring(cursor))
            if (tail.isNotEmpty()) {
                segments += TajweedSegment(tail, TajweedRule.PLAIN)
            }
        }
        return segments
    }

    private fun stripStrayTags(text: String): String =
        strayTagPattern.replace(text, "")

    private fun mapCssClassToRule(cssClass: String): TajweedRule = when (cssClass.lowercase()) {
        "ghunnah" -> TajweedRule.GHUNNAH
        "ikhafa", "ikhfa", "ikhafa_shafawi" -> TajweedRule.IKHFA
        "idgham_ghunnah", "idgham_shafawi" -> TajweedRule.IDGHAM_WITH_GHUNNAH
        "idgham_wo_ghunnah", "idgham_mutajanisayn", "idgham_mutaqaribayn" -> TajweedRule.IDGHAM_WITHOUT_GHUNNAH
        "iqlab" -> TajweedRule.IQLAB
        "qalaqah", "qalqalah" -> TajweedRule.QALQALAH
        "madda_normal", "madd_2" -> TajweedRule.MADD_NORMAL
        "madda_permissible", "madd_246" -> TajweedRule.MADD_PERMISSIBLE
        "madda_obligatory", "madda_necessary", "madd_6" -> TajweedRule.MADD_OBLIGATORY
        "ham_wasl", "laam_shamsiyah", "slnt" -> TajweedRule.SILENT
        else -> TajweedRule.PLAIN
    }
}
