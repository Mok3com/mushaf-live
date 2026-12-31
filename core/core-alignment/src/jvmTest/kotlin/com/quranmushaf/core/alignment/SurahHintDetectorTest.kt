package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.SurahNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SurahHintDetectorTest {

    @Test
    fun detectsArabicSurahNamesAndAliases() {
        assertEquals(SurahNumber(2), SurahHintDetector.detectSurahHint("سورة البقرة - الحصري.mp3"))
        assertEquals(SurahNumber(18), SurahHintDetector.detectSurahHint("الكهف_مشاري.m4a"))
        assertEquals(SurahNumber(3), SurahHintDetector.detectSurahHint("آل عمران المنشاوي.mp3"))
        assertEquals(SurahNumber(36), SurahHintDetector.detectSurahHint("سورة ياسين.mp3"))
        assertEquals(SurahNumber(67), SurahHintDetector.detectSurahHint("تبارك - عبدالباسط.mp3"))
        assertEquals(SurahNumber(50), SurahHintDetector.detectSurahHint("سورة ق.mp3"))
    }

    @Test
    fun detectsEnglishTransliterations() {
        assertEquals(SurahNumber(2), SurahHintDetector.detectSurahHint("Al-Baqarah_Mishary.mp3"))
        assertEquals(SurahNumber(18), SurahHintDetector.detectSurahHint("surah_al_kahf.mp3"))
        assertEquals(SurahNumber(55), SurahHintDetector.detectSurahHint("Ar-Rahman.ogg"))
        assertEquals(SurahNumber(112), SurahHintDetector.detectSurahHint("al_ikhlas.wav"))
    }

    @Test
    fun detectsNumericPrefixesWithoutMisreadingYears() {
        assertEquals(SurahNumber(2), SurahHintDetector.detectSurahHint("002.mp3"))
        assertEquals(SurahNumber(18), SurahHintDetector.detectSurahHint("018 - recitation.mp3"))
        assertEquals(SurahNumber(36), SurahHintDetector.detectSurahHint("surah_36.mp3"))
        assertNull(SurahHintDetector.detectSurahHint("recitation_2026_128kbps.mp3"))
        assertNull(SurahHintDetector.detectSurahHint("audio_clip.mp3"))
    }

    @Test
    fun usesMetadataFallbackWhenFilenameIsGeneric() {
        assertEquals(
            SurahNumber(19),
            SurahHintDetector.detectSurahHint("AUD-20261231-WA0001.mp3", "سورة مريم"),
        )
    }
}
