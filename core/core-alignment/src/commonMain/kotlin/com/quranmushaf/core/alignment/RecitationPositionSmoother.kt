package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.SurahNumber

/**
 * Prevents false cross-Surah jumps caused by similar/Mutashabihat ayahs (المتشابهات)
 * while preserving instant backward and forward tracking within the active Surah
 * (e.g. when a reciter repeats an earlier ayah or page).
 */
class RecitationPositionSmoother(
    initialSurahHint: SurahNumber? = null,
    private val anchorLockCount: Int = 3,
    private val switchConfirmCount: Int = 2,
    private val crossSurahMinConfidence: Float = 0.72f,
) {
    var anchoredSurah: SurahNumber? = initialSurahHint
        private set

    private var candidateSurah: SurahNumber? = null
    private var candidateStreak: Int = 0
    private var unanchoredSurah: SurahNumber? = null
    private var unanchoredStreak: Int = 0

    /**
     * Returns `true` if the observed [ayahKey] should be accepted into the timeline,
     * or `false` if it looks like a transient Mutashabihat false jump to another Surah.
     */
    fun accept(
        ayahKey: AyahKey,
        isLocked: Boolean,
        confidence: Float,
    ): Boolean {
        val currentAnchor = anchoredSurah

        // Not anchored yet: accept confident events and lock anchor after anchorLockCount hits in one Surah
        if (currentAnchor == null) {
            if (!isLocked && confidence < 0.45f) return false
            if (unanchoredSurah == ayahKey.surah) {
                unanchoredStreak++
            } else {
                unanchoredSurah = ayahKey.surah
                unanchoredStreak = 1
            }
            if (unanchoredStreak >= anchorLockCount) {
                anchoredSurah = ayahKey.surah
            }
            return true
        }

        // Same Surah as anchor: ALWAYS allow (supports repeating any earlier ayah or jumping forward)
        if (ayahKey.surah == currentAnchor) {
            candidateSurah = null
            candidateStreak = 0
            return isLocked || confidence >= 0.40f
        }

        // Different Surah while anchored: require consecutive high-confidence locked events
        if (!isLocked || confidence < crossSurahMinConfidence) {
            return false
        }

        if (candidateSurah == ayahKey.surah) {
            candidateStreak++
        } else {
            candidateSurah = ayahKey.surah
            candidateStreak = 1
        }

        if (candidateStreak >= switchConfirmCount) {
            anchoredSurah = ayahKey.surah
            candidateSurah = null
            candidateStreak = 0
            return true
        }

        return false
    }
}
