package com.quranmushaf.core.text

import com.quranmushaf.core.model.TajweedRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoreTextTest {

    @Test
    fun normalizesDiacriticsAndHamzaVariants() {
        val uthmani = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
        val plain = "بسم الله الرحمن الرحيم"
        assertEquals(ArabicNormalizer.normalize(plain), ArabicNormalizer.normalize(uthmani))
    }

    @Test
    fun parsesTajweedTagsIntoTypedSegments() {
        val markup = "أَحَ<tajweed class=qalaqah>دٌ</tajweed>"
        val segments = TajweedColorParser.parse(markup)
        assertEquals(2, segments.size)
        assertEquals("أَحَ", segments[0].text)
        assertEquals(TajweedRule.PLAIN, segments[0].rule)
        assertEquals("دٌ", segments[1].text)
        assertEquals(TajweedRule.QALQALAH, segments[1].rule)
    }

    @Test
    fun computesHighSimilarityForMinorAsrError() {
        val score = TextSimilarity.normalizedSimilarity(
            ArabicNormalizer.normalize("الحمد لله رب العالمين"),
            ArabicNormalizer.normalize("الحمد لله رب العلمين"),
        )
        assertTrue(score > 0.90f, "Expected similarity > 0.90, got $score")
    }
}
