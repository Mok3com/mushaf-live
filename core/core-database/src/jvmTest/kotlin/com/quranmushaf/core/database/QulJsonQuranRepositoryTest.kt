package com.quranmushaf.core.database

import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.text.TajweedColorParser
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class QulJsonQuranRepositoryTest {

    @Test
    fun mapsQuranApiTajweedPageAndPersistsOffline() = runTest {
        val tempDir = Files.createTempDirectory("mushaf_pages_test").toFile()
        try {
            val downloader = QuranApiPageDownloader()
            val dto = QuranApiPageResponse(
                verses = listOf(
                    QuranApiVerseDto(
                        verseKey = "112:1",
                        chapterId = 112,
                        juzNumber = 30,
                        textUthmaniTajweed = "قُلْ هُوَ <tajweed class=ham_wasl>ا</tajweed>للَّهُ أَحَ<tajweed class=qalaqah>دٌ</tajweed> <span class=end>١</span>",
                        words = listOf(
                            QuranApiWordDto(1, "word", "قُلْ", lineNumber = 1),
                            QuranApiWordDto(2, "word", "هُوَ", lineNumber = 1),
                            QuranApiWordDto(3, "word", "اللَّهُ", lineNumber = 1),
                            QuranApiWordDto(4, "word", "أَحَدٌ", lineNumber = 1),
                            QuranApiWordDto(5, "end", "١", lineNumber = 1),
                        ),
                    ),
                ),
            )

            val mapped = downloader.mapDtoToMushafPage(PageNumber(604), dto)
            assertNotNull(mapped)
            assertEquals(1, mapped.lines.size)
            assertEquals(5, mapped.lines.first().words.size)
            assertEquals("أَحَ<tajweed class=qalaqah>دٌ</tajweed>", mapped.lines.first().words[3].tajweedMarkup)

            val repo = QulJsonQuranRepository(pagesDirectory = tempDir)
            repo.savePage(mapped)
            assertEquals(1, repo.cachedPageCount())

            val reloadedRepo = QulJsonQuranRepository(pagesDirectory = tempDir)
            val fromDisk = reloadedRepo.getPage(PageNumber(604))
            assertNotNull(fromDisk)
            assertEquals(mapped.surahArabicName, fromDisk.surahArabicName)
            assertEquals(6_236, reloadedRepo.getAllAyahs().size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun splitsCrossWordIdghamTajweedTagsWithoutLeakingRawHtml() {
        val downloader = QuranApiPageDownloader()
        // Real Surah Al-Baqarah 2:2 cross-word Idgham tag from Quran.com API v4
        val baqarah2 = "ذَ<tajweed class=madda_normal>ٰ</tajweed>لِكَ <tajweed class=ham_wasl>ٱ</tajweed>لْكِتَ<tajweed class=madda_normal>ـٰ</tajweed>بُ لَا رَيْبَ فِيهِ هُدً<tajweed class=idgham_wo_ghunnah>ى لّ</tajweed>ِلْمُتَّق<tajweed class=madda_permissible>ِي</tajweed>نَ <span class=end>٢</span>"
        val words = downloader.splitTajweedVerseIntoWords(baqarah2)
        assertEquals(7, words.size)

        for (wordMarkup in words) {
            val renderedText = TajweedColorParser.parse(wordMarkup).joinToString("") { it.text }
            assertFalse(renderedText.contains("<"), "Raw '<' leaked into rendered text: $renderedText")
            assertFalse(renderedText.contains(">"), "Raw '>' leaked into rendered text: $renderedText")
            assertFalse(renderedText.contains("tajweed"), "Raw 'tajweed' leaked: $renderedText")
            assertFalse(renderedText.contains("class="), "Raw 'class=' leaked: $renderedText")
        }
    }
}
