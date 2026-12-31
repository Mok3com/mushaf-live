package com.quranmushaf.core.database

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.LineNumber
import com.quranmushaf.core.model.MushafLine
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.MushafWord
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition

/**
 * Built-in verified QUL-compatible Tajweed Mushaf data for Surah Al-Fatihah (Page 1)
 * and Surah Al-Ikhlas (Page 604) so the app and test suite run immediately offline
 * before downloading the full 604-page QUL pack.
 */
class SeededQuranRepository : QuranRepository {

    private val pagesByNumber: Map<PageNumber, MushafPage> = buildSeedPages()
    private val ayahsByKey: Map<AyahKey, AyahEntry> = buildAyahIndex(pagesByNumber.values)

    override suspend fun getPage(page: PageNumber): MushafPage? = pagesByNumber[page]

    override suspend fun getAllAyahs(): List<AyahEntry> = ayahsByKey.values.toList()

    override suspend fun getAyah(key: AyahKey): AyahEntry? = ayahsByKey[key]

    override suspend fun availablePages(): List<PageNumber> =
        pagesByNumber.keys.sortedBy { it.value }

    private fun buildAyahIndex(pages: Collection<MushafPage>): Map<AyahKey, AyahEntry> {
        val grouped = linkedMapOf<AyahKey, MutableList<MushafWord>>()
        for (page in pages) {
            for (line in page.lines) {
                for (word in line.words) {
                    if (!word.isAyahEndMarker) {
                        grouped.getOrPut(word.key.ayahKey) { mutableListOf() }.add(word)
                    }
                }
            }
        }
        return grouped.mapValues { (key, words) ->
            AyahEntry(
                key = key,
                page = words.first().page,
                uthmaniText = words.joinToString(" ") { it.uthmaniText },
                words = words,
            )
        }
    }

    private fun buildSeedPages(): Map<PageNumber, MushafPage> {
        val fatihahPage = buildFatihahPage()
        val ikhlasPage = buildIkhlasPage()
        return mapOf(
            fatihahPage.pageNumber to fatihahPage,
            ikhlasPage.pageNumber to ikhlasPage,
        )
    }

    private fun buildFatihahPage(): MushafPage {
        val page = PageNumber(1)
        val surah = SurahNumber(1)
        val lines = listOf(
            line(
                lineNum = 1,
                centered = true,
                words = listOf(
                    w(surah, 1, 1, page, 1, "بِسْمِ", "بِسْمِ"),
                    w(surah, 1, 2, page, 1, "اللَّهِ", "<tajweed class=ham_wasl>ا</tajweed>للَّهِ"),
                    w(surah, 1, 3, page, 1, "الرَّحْمَٰنِ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّحْمَ<tajweed class=madda_normal>ـٰ</tajweed>نِ"),
                    w(surah, 1, 4, page, 1, "الرَّحِيمِ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّح<tajweed class=madda_permissible>ِي</tajweed>مِ"),
                    endMarker(surah, 1, 5, page, 1, "١"),
                ),
            ),
            line(
                lineNum = 2,
                centered = true,
                words = listOf(
                    w(surah, 2, 1, page, 2, "الْحَمْدُ", "<tajweed class=ham_wasl>ا</tajweed>لْحَمْدُ"),
                    w(surah, 2, 2, page, 2, "لِلَّهِ", "لِلَّهِ"),
                    w(surah, 2, 3, page, 2, "رَبِّ", "رَبِّ"),
                    w(surah, 2, 4, page, 2, "الْعَالَمِينَ", "<tajweed class=ham_wasl>ا</tajweed>لْعَ<tajweed class=madda_normal>ـٰ</tajweed>لَم<tajweed class=madda_permissible>ِي</tajweed>نَ"),
                    endMarker(surah, 2, 5, page, 2, "٢"),
                ),
            ),
            line(
                lineNum = 3,
                centered = true,
                words = listOf(
                    w(surah, 3, 1, page, 3, "الرَّحْمَٰنِ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّحْمَ<tajweed class=madda_normal>ـٰ</tajweed>نِ"),
                    w(surah, 3, 2, page, 3, "الرَّحِيمِ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّح<tajweed class=madda_permissible>ِي</tajweed>مِ"),
                    endMarker(surah, 3, 3, page, 3, "٣"),
                    w(surah, 4, 1, page, 3, "مَالِكِ", "مَ<tajweed class=madda_normal>ـٰ</tajweed>لِكِ"),
                    w(surah, 4, 2, page, 3, "يَوْمِ", "يَوْمِ"),
                    w(surah, 4, 3, page, 3, "الدِّينِ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>دّ<tajweed class=madda_permissible>ِي</tajweed>نِ"),
                    endMarker(surah, 4, 4, page, 3, "٤"),
                ),
            ),
            line(
                lineNum = 4,
                centered = true,
                words = listOf(
                    w(surah, 5, 1, page, 4, "إِيَّاكَ", "إِيَّاكَ"),
                    w(surah, 5, 2, page, 4, "نَعْبُدُ", "نَعْبُدُ"),
                    w(surah, 5, 3, page, 4, "وَإِيَّاكَ", "وَإِيَّاكَ"),
                    w(surah, 5, 4, page, 4, "نَسْتَعِينُ", "نَسْتَع<tajweed class=madda_permissible>ِي</tajweed>نُ"),
                    endMarker(surah, 5, 5, page, 4, "٥"),
                ),
            ),
            line(
                lineNum = 5,
                centered = true,
                words = listOf(
                    w(surah, 6, 1, page, 5, "اهْدِنَا", "<tajweed class=ham_wasl>ا</tajweed>هْدِنَا"),
                    w(surah, 6, 2, page, 5, "الصِّرَاطَ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>صِّرَ<tajweed class=madda_normal>ـٰ</tajweed>طَ"),
                    w(surah, 6, 3, page, 5, "الْمُسْتَقِيمَ", "<tajweed class=ham_wasl>ا</tajweed>لْمُسْتَق<tajweed class=madda_permissible>ِي</tajweed>مَ"),
                    endMarker(surah, 6, 4, page, 5, "٦"),
                ),
            ),
            line(
                lineNum = 6,
                centered = true,
                words = listOf(
                    w(surah, 7, 1, page, 6, "صِرَاطَ", "صِرَ<tajweed class=madda_normal>ـٰ</tajweed>طَ"),
                    w(surah, 7, 2, page, 6, "الَّذِينَ", "<tajweed class=ham_wasl>ا</tajweed>لَّذِينَ"),
                    w(surah, 7, 3, page, 6, "أَنْعَمْتَ", "أَنْعَمْتَ"),
                    w(surah, 7, 4, page, 6, "عَلَيْهِمْ", "عَلَيْهِمْ"),
                ),
            ),
            line(
                lineNum = 7,
                centered = true,
                words = listOf(
                    w(surah, 7, 5, page, 7, "غَيْرِ", "غَيْرِ"),
                    w(surah, 7, 6, page, 7, "الْمَغْضُوبِ", "<tajweed class=ham_wasl>ا</tajweed>لْمَغْضُوبِ"),
                    w(surah, 7, 7, page, 7, "عَلَيْهِمْ", "عَلَيْهِمْ"),
                    w(surah, 7, 8, page, 7, "وَلَا", "وَلَا"),
                    w(surah, 7, 9, page, 7, "الضَّالِّينَ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>ضَّ<tajweed class=madda_obligatory>آ</tajweed>لّ<tajweed class=madda_permissible>ِي</tajweed>نَ"),
                    endMarker(surah, 7, 10, page, 7, "٧"),
                ),
            ),
        )
        return MushafPage(
            pageNumber = page,
            surahNumber = surah,
            surahArabicName = "سُورَةُ الفَاتِحَةِ",
            juzNumber = 1,
            lines = lines,
        )
    }

    private fun buildIkhlasPage(): MushafPage {
        val page = PageNumber(604)
        val surah = SurahNumber(112)
        val lines = listOf(
            line(
                lineNum = 1,
                centered = true,
                words = listOf(
                    w(surah, 1, 1, page, 1, "قُلْ", "قُلْ"),
                    w(surah, 1, 2, page, 1, "هُوَ", "هُوَ"),
                    w(surah, 1, 3, page, 1, "اللَّهُ", "<tajweed class=ham_wasl>ا</tajweed>للَّهُ"),
                    w(surah, 1, 4, page, 1, "أَحَدٌ", "أَحَ<tajweed class=qalaqah>دٌ</tajweed>"),
                    endMarker(surah, 1, 5, page, 1, "١"),
                ),
            ),
            line(
                lineNum = 2,
                centered = true,
                words = listOf(
                    w(surah, 2, 1, page, 2, "اللَّهُ", "<tajweed class=ham_wasl>ا</tajweed>للَّهُ"),
                    w(surah, 2, 2, page, 2, "الصَّمَدُ", "<tajweed class=ham_wasl>ا</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>صَّمَ<tajweed class=qalaqah>دُ</tajweed>"),
                    endMarker(surah, 2, 3, page, 2, "٢"),
                ),
            ),
            line(
                lineNum = 3,
                centered = true,
                words = listOf(
                    w(surah, 3, 1, page, 3, "لَمْ", "لَمْ"),
                    w(surah, 3, 2, page, 3, "يَلِدْ", "يَلِ<tajweed class=qalaqah>دْ</tajweed>"),
                    w(surah, 3, 3, page, 3, "وَلَمْ", "وَلَمْ"),
                    w(surah, 3, 4, page, 3, "يُولَدْ", "يُولَ<tajweed class=qalaqah>دْ</tajweed>"),
                    endMarker(surah, 3, 5, page, 3, "٣"),
                ),
            ),
            line(
                lineNum = 4,
                centered = true,
                words = listOf(
                    w(surah, 4, 1, page, 4, "وَلَمْ", "وَلَمْ"),
                    w(surah, 4, 2, page, 4, "يَكُنْ", "يَكُ<tajweed class=idgham_wo_ghunnah>ن</tajweed>"),
                    w(surah, 4, 3, page, 4, "لَهُ", "لَّهُۥ"),
                    w(surah, 4, 4, page, 4, "كُفُوًا", "كُفُوًا"),
                    w(surah, 4, 5, page, 4, "أَحَدٌ", "أَحَ<tajweed class=qalaqah>دٌ</tajweed>"),
                    endMarker(surah, 4, 6, page, 4, "٤"),
                ),
            ),
        )
        return MushafPage(
            pageNumber = page,
            surahNumber = surah,
            surahArabicName = "سُورَةُ الإِخْلَاصِ",
            juzNumber = 30,
            lines = lines,
        )
    }

    private fun line(lineNum: Int, centered: Boolean, words: List<MushafWord>) =
        MushafLine(LineNumber(lineNum), words, isCentered = centered)

    private fun w(
        surah: SurahNumber,
        ayah: Int,
        pos: Int,
        page: PageNumber,
        line: Int,
        uthmani: String,
        tajweed: String,
    ) = MushafWord(
        key = WordKey(surah, AyahNumber(ayah), WordPosition(pos)),
        page = page,
        line = LineNumber(line),
        uthmaniText = uthmani,
        tajweedMarkup = tajweed,
    )

    private fun endMarker(
        surah: SurahNumber,
        ayah: Int,
        pos: Int,
        page: PageNumber,
        line: Int,
        arabicDigits: String,
    ) = MushafWord(
        key = WordKey(surah, AyahNumber(ayah), WordPosition(pos)),
        page = page,
        line = LineNumber(line),
        uthmaniText = "﴿$arabicDigits﴾",
        tajweedMarkup = "﴿$arabicDigits﴾",
        isAyahEndMarker = true,
    )
}
