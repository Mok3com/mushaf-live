package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.SurahNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecitationPositionSmootherTest {

    @Test
    fun rejectsSingleMutashabihatJumpToAnotherSurah() {
        val smoother = RecitationPositionSmoother(initialSurahHint = SurahNumber(2))

        assertTrue(smoother.accept(AyahKey(SurahNumber(2), AyahNumber(1)), isLocked = true, confidence = 0.85f))
        assertTrue(smoother.accept(AyahKey(SurahNumber(2), AyahNumber(2)), isLocked = true, confidence = 0.88f))

        // Stray Mutashabihat jump to Surah 7 with medium confidence -> rejected
        assertFalse(smoother.accept(AyahKey(SurahNumber(7), AyahNumber(15)), isLocked = true, confidence = 0.60f))
        // Even a single high-confidence jump to Surah 3 -> held back until confirmed twice
        assertFalse(smoother.accept(AyahKey(SurahNumber(3), AyahNumber(1)), isLocked = true, confidence = 0.82f))

        // Next word is back in Surah 2 -> accepted and resets candidate streak
        assertTrue(smoother.accept(AyahKey(SurahNumber(2), AyahNumber(3)), isLocked = true, confidence = 0.85f))
        assertEquals(SurahNumber(2), smoother.anchoredSurah)
    }

    @Test
    fun allowsInstantBackwardRepetitionWithinSameSurah() {
        val smoother = RecitationPositionSmoother(initialSurahHint = SurahNumber(18))

        assertTrue(smoother.accept(AyahKey(SurahNumber(18), AyahNumber(10)), isLocked = true, confidence = 0.80f))
        // Reciter repeats Ayah 5 (earlier page!) -> immediately accepted
        assertTrue(smoother.accept(AyahKey(SurahNumber(18), AyahNumber(5)), isLocked = true, confidence = 0.78f))
        assertEquals(SurahNumber(18), smoother.anchoredSurah)
    }

    @Test
    fun switchesSurahWhenConfirmedByTwoConsecutiveHighConfidenceWords() {
        val smoother = RecitationPositionSmoother(initialSurahHint = SurahNumber(1))

        assertTrue(smoother.accept(AyahKey(SurahNumber(1), AyahNumber(7)), isLocked = true, confidence = 0.90f))
        // Reciter actually starts Surah 2 (Al-Baqarah)
        assertFalse(smoother.accept(AyahKey(SurahNumber(2), AyahNumber(1)), isLocked = true, confidence = 0.85f))
        assertTrue(smoother.accept(AyahKey(SurahNumber(2), AyahNumber(2)), isLocked = true, confidence = 0.88f))
        assertEquals(SurahNumber(2), smoother.anchoredSurah)
    }
}
