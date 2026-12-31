package com.quranmushaf.core.database

import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Exhaustive letter-by-letter and word-by-word integrity verification across
 * all 114 Surahs, 6,236 Ayahs, and 604 Mushaf pages.
 */
class QuranIntegrityVerificationTest {

    @Test
    fun bundledIndexContainsExact6236AyahsAcrossAll114Surahs() {
        val all = BundledQuranIndexLoader.allAyahs
        assertEquals(6_236, all.size, "Total Quran ayahs must be exactly 6,236")

        val bySurah = all.groupBy { it.key.surah.value }
        assertEquals(114, bySurah.size, "Must contain all 114 Surahs")

        for (surahInfo in SurahCatalog.all) {
            val surahAyahs = bySurah[surahInfo.number.value]
            assertNotNull(surahAyahs, "Missing Surah ${surahInfo.number.value}")
            assertEquals(
                surahInfo.ayahCount,
                surahAyahs.size,
                "Surah ${surahInfo.number.value} (${surahInfo.arabicName}) ayah count mismatch",
            )
            // Verify contiguous 1..ayahCount and zero empty/BOM text
            surahAyahs.forEachIndexed { idx, ayah ->
                assertEquals(idx + 1, ayah.key.ayah.value)
                assertTrue(ayah.uthmaniText.isNotBlank(), "Blank ayah at ${ayah.key.label}")
                assertFalse(ayah.uthmaniText.startsWith("\uFEFF"), "BOM leaked at ${ayah.key.label}")
                assertTrue(ayah.words.isNotEmpty(), "No words at ${ayah.key.label}")
            }
        }
    }

    @Test
    fun all604FallbackPagesPreserve100PercentOfWordsWithoutTruncation() {
        val expectedByPage = BundledQuranIndexLoader.allAyahs.groupBy { it.page.value }
        var totalWordsAcrossQuran = 0

        for (pageNum in 1..604) {
            val expectedAyahs = expectedByPage[pageNum]
            assertNotNull(expectedAyahs, "No ayahs mapped to page $pageNum")
            val page = BundledQuranIndexLoader.buildFallbackPage(PageNumber(pageNum))
            assertNotNull(page, "Failed to build page $pageNum")

            val expectedWords = expectedAyahs.flatMap { it.words }.map { it.uthmaniText }
            val renderedWords = page.lines
                .flatMap { it.words }
                .filter { !it.isAyahEndMarker }
                .map { it.uthmaniText }

            assertEquals(
                expectedWords,
                renderedWords,
                "Word loss or alteration detected on page $pageNum!",
            )
            totalWordsAcrossQuran += renderedWords.size
        }

        assertTrue(totalWordsAcrossQuran > 77_000, "Expected >77,000 Quran words, got $totalWordsAcrossQuran")
    }

    @Test
    fun tajweedSplitterMergesRubElHizbAndSajdahWithoutDroppingLastWord() {
        val downloader = QuranApiPageDownloader()

        // Ayah with leading Rub el Hizb (۞) — previously shifted every word by 1 and dropped the last word!
        val rubHtml = "۞ <tajweed class=ghunnah>إِنَّ</tajweed> ٱللَّهَ لَا يَسْتَحْىِۦٓ <span class=end>٢٦</span>"
        val rubTokens = downloader.splitTajweedVerseIntoWords(rubHtml)
        assertEquals(4, rubTokens.size, "Rub el Hizb must merge into the first word, not create a 5th token")
        assertTrue(rubTokens.first().startsWith("۞ "))
        assertTrue(rubTokens.last().contains("يَسْتَحْىِ"))

        // Ayah with trailing Sajdah sign (۩) — previously created an extra token!
        val sajdahHtml = "وَيَزِيدُهُمْ خُشُوعًۭا ۩ <span class=end>١٠٩</span>"
        val sajdahTokens = downloader.splitTajweedVerseIntoWords(sajdahHtml)
        assertEquals(2, sajdahTokens.size, "Sajdah mark must merge onto preceding word")
        assertTrue(sajdahTokens.last().endsWith("۩"))
    }

    @Test
    fun mapDtoFallsBackToVerbatimUthmaniIfTajweedEverDiverges() {
        val downloader = QuranApiPageDownloader()
        val dto = QuranApiPageResponse(
            verses = listOf(
                QuranApiVerseDto(
                    verseKey = "1:1",
                    chapterId = 1,
                    juzNumber = 1,
                    // Deliberately corrupted/shortened tajweed HTML (only 2 words instead of 4)
                    textUthmaniTajweed = "بِسْمِ ٱللَّهِ",
                    words = listOf(
                        QuranApiWordDto(position = 1, charTypeName = "word", textUthmani = "بِسْمِ", lineNumber = 1),
                        QuranApiWordDto(position = 2, charTypeName = "word", textUthmani = "ٱللَّهِ", lineNumber = 1),
                        QuranApiWordDto(position = 3, charTypeName = "word", textUthmani = "ٱلرَّحْمَـٰنِ", lineNumber = 1),
                        QuranApiWordDto(position = 4, charTypeName = "word", textUthmani = "ٱلرَّحِيمِ", lineNumber = 1),
                        QuranApiWordDto(position = 5, charTypeName = "end", textUthmani = "١", lineNumber = 1),
                    ),
                ),
            ),
        )
        val page = downloader.mapDtoToMushafPage(PageNumber(1), dto)
        assertNotNull(page)
        val nonEnd = page.lines.flatMap { it.words }.filter { !it.isAyahEndMarker }
        assertEquals(
            listOf("بِسْمِ", "ٱللَّهِ", "ٱلرَّحْمَـٰنِ", "ٱلرَّحِيمِ"),
            nonEnd.map { it.tajweedMarkup },
            "Must fall back to verbatim Uthmani words when Tajweed HTML diverges",
        )
    }
}
