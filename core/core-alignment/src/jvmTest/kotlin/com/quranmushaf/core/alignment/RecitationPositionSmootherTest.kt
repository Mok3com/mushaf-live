package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.SurahNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @Test
    fun mujawwadSelectsSecondaryHypothesisInAnchoredSurahDuringRepetition() {
        val smoother = RecitationPositionSmoother(
            initialSurahHint = SurahNumber(19),
            mujawwadMode = true,
        )
        // Lock on Surah 19 Ayah 4
        val first = smoother.selectBestCandidate(
            listOf(PositionCandidate(AyahKey(SurahNumber(19), AyahNumber(4)), wordPosition = 3, confidence = 0.82f)),
            isLocked = true,
        )
        assertNotNull(first)

        // During long Madd + repetition of Ayah 4, observed[0] is a Mutashabihat in Surah 7 (0.58),
        // while observed[1] is the actual repeated Ayah 4 in Surah 19 (0.51).
        val chosen = smoother.selectBestCandidate(
            candidates = listOf(
                PositionCandidate(AyahKey(SurahNumber(7), AyahNumber(12)), wordPosition = 1, confidence = 0.58f),
                PositionCandidate(AyahKey(SurahNumber(19), AyahNumber(4)), wordPosition = 1, confidence = 0.51f),
            ),
            isLocked = false,
        )
        assertNotNull(chosen)
        assertEquals(SurahNumber(19), chosen.ayahKey.surah)
        assertEquals(AyahNumber(4), chosen.ayahKey.ayah)
        assertEquals(1, chosen.wordPosition)
    }

    @Test
    fun mujawwadModeRequiresFourConsecutiveHighConfidenceWordsBeforeSurahSwitch() {
        val smoother = RecitationPositionSmoother(
            initialSurahHint = SurahNumber(12),
            mujawwadMode = true,
        )
        assertNotNull(
            smoother.selectBestCandidate(
                listOf(PositionCandidate(AyahKey(SurahNumber(12), AyahNumber(4)), 1, 0.85f)),
                isLocked = true,
            ),
        )
        // Three stray high-confidence hits in Surah 28 -> still stays anchored on Surah 12
        repeat(3) { idx ->
            val res = smoother.selectBestCandidate(
                listOf(PositionCandidate(AyahKey(SurahNumber(28), AyahNumber(idx + 1)), 1, 0.83f)),
                isLocked = true,
            )
            assertNull(res)
            assertEquals(SurahNumber(12), smoother.anchoredSurah)
        }
        // 4th consecutive high-confidence hit -> confirms genuine Surah transition
        val confirmed = smoother.selectBestCandidate(
            listOf(PositionCandidate(AyahKey(SurahNumber(28), AyahNumber(4)), 1, 0.86f)),
            isLocked = true,
        )
        assertNotNull(confirmed)
        assertEquals(SurahNumber(28), smoother.anchoredSurah)
    }
}
