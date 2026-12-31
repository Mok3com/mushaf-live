package com.quranmushaf.core.alignment

import com.quranmushaf.core.database.BundledQuranIndexLoader
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FullQuranSearchTest {

    @Test
    fun identifiesVersesAcrossAll6236AyahsWithRealisticAsrText() {
        val allAyahs = BundledQuranIndexLoader.allAyahs
        assertEquals(6_236, allAyahs.size, "Expected complete 6,236-ayah bundled index")

        val searcher = QuranIndexSearcher(allAyahs)

        val kursiy = searcher.findBestMatch("الله لا اله الا هو الحي القيوم لا تاخذه سنه ولا نوم")
        assertNotNull(kursiy)
        assertEquals(SurahNumber(2), kursiy.ayah.key.surah)
        assertEquals(AyahNumber(255), kursiy.ayah.key.ayah)
        assertEquals(PageNumber(42), kursiy.ayah.page)

        val mulk = searcher.findBestMatch("تبارك الذي بيده الملك وهو على كل شيء قدير")
        assertNotNull(mulk)
        assertEquals(SurahNumber(67), mulk.ayah.key.surah)
        assertEquals(AyahNumber(1), mulk.ayah.key.ayah)
        assertEquals(PageNumber(562), mulk.ayah.page)

        val kahf = searcher.findBestMatch("الحمد لله الذي انزل على عبده الكتاب ولم يجعل له عوجا")
        assertNotNull(kahf)
        assertEquals(SurahNumber(18), kahf.ayah.key.surah)
        assertEquals(AyahNumber(1), kahf.ayah.key.ayah)
        assertEquals(PageNumber(293), kahf.ayah.page)

        val nas = searcher.findBestMatch("قل اعوذ برب الناس")
        assertNotNull(nas)
        assertEquals(SurahNumber(114), nas.ayah.key.surah)
        assertEquals(AyahNumber(1), nas.ayah.key.ayah)
        assertEquals(PageNumber(604), nas.ayah.page)
        assertTrue(nas.confidence > 0.7f)
    }

    @Test
    fun detectsMultiAyah25SecondChunkForSurahAlAnbiya() {
        val searcher = QuranIndexSearcher(BundledQuranIndexLoader.allAyahs)
        val chunkText =
            "اقترب للناس حسابهم وهم في غفلة معرضون ما يأتيهم من ذكر من ربهم محدث إلا استمعوه وهم يلعبون لاهية قلوبهم"
        val matches = searcher.findSequentialMatches(chunkText)
        assertTrue(matches.size >= 2, "Expected >=2 sequential ayahs from 25s chunk, got ${matches.size}")
        assertEquals(SurahNumber(21), matches[0].ayah.key.surah)
        assertEquals(AyahNumber(1), matches[0].ayah.key.ayah)
        assertEquals(PageNumber(322), matches[0].ayah.page)
        assertEquals(AyahNumber(2), matches[1].ayah.key.ayah)
    }

    @Test
    fun ignoresIstiadhahAndFollowsReciterRepetitionBackToEarlierAyah() {
        val searcher = QuranIndexSearcher(BundledQuranIndexLoader.allAyahs)

        // Isti'adhah alone must not false-lock onto a random Surah
        val noise = searcher.findBestMatch("أعوذ بالله من الشيطان الرجيم")
        assertEquals(null, noise)

        // Reciter reads Al-Anbiya 21:2, then repeats 21:1 again
        val ayah2 = searcher.findBestMatch("ما يأتيهم من ذكر من ربهم محدث إلا استمعوه وهم يلعبون")
        assertNotNull(ayah2)
        assertEquals(SurahNumber(21), ayah2.ayah.key.surah)
        assertEquals(AyahNumber(2), ayah2.ayah.key.ayah)

        val repeatedAyah1 = searcher.findBestMatch(
            "اقترب للناس حسابهم وهم في غفلة معرضون",
            previousAyah = ayah2.ayah.key,
        )
        assertNotNull(repeatedAyah1)
        assertEquals(SurahNumber(21), repeatedAyah1.ayah.key.surah)
        assertEquals(AyahNumber(1), repeatedAyah1.ayah.key.ayah)
        assertEquals(PageNumber(322), repeatedAyah1.ayah.page)
    }
}
