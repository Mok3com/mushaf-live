package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.SurahNumber
import kotlin.math.abs

data class PositionCandidate(
    val ayahKey: AyahKey,
    val wordPosition: Int,
    val confidence: Float,
)

/**
 * Prevents false cross-Surah jumps caused by similar/Mutashabihat ayahs (المتشابهات)
 * and long Mujawwad elongations (المدود الطويلة), while preserving instant backward and
 * forward tracking within the active Surah (including repeating an ayah 2-3 times).
 */
class RecitationPositionSmoother(
    initialSurahHint: SurahNumber? = null,
    private val mujawwadMode: Boolean = false,
    private val anchorLockCount: Int = 3,
    private val switchConfirmCount: Int = if (mujawwadMode) 4 else 2,
    private val crossSurahMinConfidence: Float = if (mujawwadMode) 0.80f else 0.72f,
) {
    var anchoredSurah: SurahNumber? = initialSurahHint
        private set

    var lastAcceptedAyah: AyahKey? = null
        private set

    private var candidateSurah: SurahNumber? = null
    private var candidateStreak: Int = 0
    private var unanchoredSurah: SurahNumber? = null
    private var unanchoredStreak: Int = 0

    /**
     * Selects the best candidate from the full list of Tilawa `observed` + `hypotheses` candidates.
     * Strongly favors candidates inside [anchoredSurah] (and within ±10 ayahs of [lastAcceptedAyah]
     * for repeated Mujawwad phrases) before considering any cross-Surah jump.
     */
    fun selectBestCandidate(
        candidates: List<PositionCandidate>,
        isLocked: Boolean,
    ): PositionCandidate? {
        if (candidates.isEmpty()) return null

        val currentAnchor = anchoredSurah
        if (currentAnchor != null) {
            val sameSurahCandidates = candidates.filter { it.ayahKey.surah == currentAnchor }
            if (sameSurahCandidates.isNotEmpty()) {
                val lastAyahNum = lastAcceptedAyah?.takeIf { it.surah == currentAnchor }?.ayah?.value
                val bestSameSurah = sameSurahCandidates.maxByOrNull { cand ->
                    val proximityBonus = if (lastAyahNum != null && abs(cand.ayahKey.ayah.value - lastAyahNum) <= 10) {
                        0.08f
                    } else {
                        0f
                    }
                    cand.confidence + proximityBonus
                }
                if (bestSameSurah != null && accept(bestSameSurah.ayahKey, isLocked, bestSameSurah.confidence)) {
                    return bestSameSurah
                }
            }
        }

        val top = candidates.first()
        return if (accept(top.ayahKey, isLocked, top.confidence)) top else null
    }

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
            lastAcceptedAyah = ayahKey
            return true
        }

        // Same Surah as anchor: ALWAYS allow (supports repeating any earlier ayah 1x, 2x, 3x or jumping forward)
        if (ayahKey.surah == currentAnchor) {
            candidateSurah = null
            candidateStreak = 0
            val minIntraSurahConf = if (mujawwadMode) 0.34f else 0.40f
            val ok = isLocked || confidence >= minIntraSurahConf
            if (ok) lastAcceptedAyah = ayahKey
            return ok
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
            lastAcceptedAyah = ayahKey
            return true
        }

        return false
    }
}
