package com.quranmushaf.core.database

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.LineNumber
import com.quranmushaf.core.model.MushafLine
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.MushafWord
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition

/**
 * Loads the bundled complete 6,236-ayah Quran index (`quran_index.tsv`) once into memory.
 * Guarantees 100% offline ayah/surah identification and fallback page rendering across all 604 pages.
 */
object BundledQuranIndexLoader {

    private val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    val allAyahs: List<AyahEntry> by lazy { loadAllAyahs() }

    private val ayahsByPage: Map<Int, List<AyahEntry>> by lazy {
        allAyahs.groupBy { it.page.value }
    }

    fun buildFallbackPage(page: PageNumber): MushafPage? {
        val pageAyahs = ayahsByPage[page.value] ?: return null
        val firstSurah = pageAyahs.first().key.surah
        val allWords = mutableListOf<MushafWord>()

        for (ayah in pageAyahs) {
            allWords.addAll(ayah.words)
            allWords += MushafWord(
                key = WordKey(ayah.key.surah, ayah.key.ayah, WordPosition(ayah.words.size + 1)),
                page = page,
                line = LineNumber(1),
                uthmaniText = "﴿${toArabicDigits(ayah.key.ayah.value)}﴾",
                tajweedMarkup = "﴿${toArabicDigits(ayah.key.ayah.value)}﴾",
                isAyahEndMarker = true,
            )
        }

        // Pack words cleanly across lines without EVER truncating a single word
        val wordsPerLine = ((allWords.size + 14) / 15).coerceAtLeast(4)
        val lines = allWords.chunked(wordsPerLine).mapIndexed { idx, chunk ->
            val lineNum = LineNumber((idx + 1).coerceIn(1, 15))
            MushafLine(
                lineNumber = lineNum,
                words = chunk.map { it.copy(line = lineNum) },
                isCentered = page.value <= 2 || chunk.size <= 4,
            )
        }

        return MushafPage(
            pageNumber = page,
            surahNumber = firstSurah,
            surahArabicName = SurahCatalog.nameWithPrefix(firstSurah),
            juzNumber = ((page.value - 1) / 20 + 1).coerceIn(1, 30),
            lines = lines,
        )
    }

    private fun loadAllAyahs(): List<AyahEntry> {
        val stream = BundledQuranIndexLoader::class.java.getResourceAsStream("/quran_index.tsv")
            ?: return emptyList()

        val result = ArrayList<AyahEntry>(6_236)
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                val cleanedLine = line.removePrefix("\uFEFF")
                if (cleanedLine.isBlank()) continue
                val parts = cleanedLine.split('\t', limit = 4)
                if (parts.size < 4) continue
                val surah = SurahNumber(parts[0].toInt())
                val ayah = AyahNumber(parts[1].toInt())
                val page = PageNumber(parts[2].toInt().coerceIn(1, 604))
                val text = parts[3].removePrefix("\uFEFF").trim()
                val rawTokens = text.split(' ').filter { it.isNotBlank() }
                val words = rawTokens.mapIndexed { idx, token ->
                    MushafWord(
                        key = WordKey(surah, ayah, WordPosition(idx + 1)),
                        page = page,
                        line = LineNumber(1),
                        uthmaniText = token,
                        tajweedMarkup = token,
                    )
                }
                result += AyahEntry(
                    key = AyahKey(surah, ayah),
                    page = page,
                    uthmaniText = text,
                    words = words,
                )
            }
        }
        return result
    }

    private fun toArabicDigits(number: Int): String =
        number.toString().map { ch ->
            if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
        }.joinToString("")
}
