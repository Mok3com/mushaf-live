package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.text.ArabicNormalizer
import com.quranmushaf.core.text.TextSimilarity

data class AyahMatch(
    val ayah: AyahEntry,
    val confidence: Float,
)

/**
 * Fast inverted-index Quran ayah searcher supporting BOTH single-ayah segments
 * and multi-ayah 25-second Whisper chunks (using prefix-window anchor + sequential chaining).
 */
class QuranIndexSearcher(
    ayahs: List<AyahEntry>,
) {
    private data class IndexedAyah(
        val entry: AyahEntry,
        val normalizedText: String,
        val tokens: List<String>,
        val tokenSet: Set<String>,
    )

    private val indexedAyahs: List<IndexedAyah> = ayahs.map { entry ->
        val normalized = ArabicNormalizer.normalize(entry.uthmaniText)
        val tokens = ArabicNormalizer.tokenize(normalized)
        IndexedAyah(
            entry = entry,
            normalizedText = normalized,
            tokens = tokens,
            tokenSet = tokens.toHashSet(),
        )
    }

    private val keyToIndex: Map<AyahKey, Int> = indexedAyahs.mapIndexed { idx, item ->
        item.entry.key to idx
    }.toMap()

    private val tokenToIndices: Map<String, List<Int>> = buildMap<String, MutableList<Int>> {
        indexedAyahs.forEachIndexed { idx, indexed ->
            for (token in indexed.tokenSet) {
                getOrPut(token) { mutableListOf() }.add(idx)
            }
        }
    }

    fun findBestMatch(
        recognizedArabic: String,
        previousAyah: AyahKey? = null,
        minConfidence: Float = if (previousAyah == null) 0.54f else 0.44f,
    ): AyahMatch? {
        val cleaned = stripIstiadhah(ArabicNormalizer.normalize(recognizedArabic))
        val queryTokens = ArabicNormalizer.tokenize(cleaned)
        if (queryTokens.size < 2) return null
        val querySet = queryTokens.toHashSet()

        val candidateIndices = linkedSetOf<Int>()
        for (token in querySet) {
            tokenToIndices[token]?.let(candidateIndices::addAll)
        }
        val pool = if (candidateIndices.isEmpty()) indexedAyahs.indices else candidateIndices

        var best: AyahMatch? = null
        for (idx in pool) {
            val candidate = indexedAyahs[idx]
            val score = scoreCandidate(cleaned, queryTokens, querySet, candidate, previousAyah)
            if (score >= minConfidence && (best == null || score > best.confidence)) {
                best = AyahMatch(candidate.entry, score)
            }
        }
        return best
    }

    /**
     * Matches one or more sequential ayahs contained inside a multi-ayah Whisper chunk.
     */
    fun findSequentialMatches(
        recognizedArabic: String,
        previousAyah: AyahKey? = null,
        minConfidence: Float = if (previousAyah == null) 0.54f else 0.44f,
    ): List<AyahMatch> {
        val cleaned = stripIstiadhah(ArabicNormalizer.normalize(recognizedArabic))
        val queryTokens = ArabicNormalizer.tokenize(cleaned)
        if (queryTokens.size < 2) return emptyList()

        // For long multi-ayah chunks, anchor on the opening window (~8 words) to avoid dilution
        val anchorQuery = if (queryTokens.size > 12) {
            queryTokens.take(8).joinToString(" ")
        } else {
            cleaned
        }

        val first = findBestMatch(anchorQuery, previousAyah, minConfidence)
            ?: findBestMatch(cleaned, previousAyah, minConfidence)
            ?: return emptyList()

        if (queryTokens.size <= first.ayah.words.size + 3) {
            return listOf(first)
        }

        val matches = mutableListOf(first)
        val querySet = queryTokens.toHashSet()
        var currentIndex = keyToIndex[first.ayah.key] ?: return matches

        while (currentIndex + 1 < indexedAyahs.size && matches.size < 8) {
            val nextCandidate = indexedAyahs[currentIndex + 1]
            if (nextCandidate.entry.key.surah != first.ayah.key.surah) break

            val matchedTokens = nextCandidate.tokens.count { it in querySet }
            val coverage = matchedTokens.toFloat() / nextCandidate.tokens.size.coerceAtLeast(1).toFloat()
            if (matchedTokens >= 2 && coverage >= 0.50f) {
                matches += AyahMatch(nextCandidate.entry, coverage.coerceAtMost(1.0f))
                currentIndex++
            } else {
                break
            }
        }
        return matches
    }

    private fun stripIstiadhah(normalized: String): String {
        return normalized
            .replace("اعوذ بالله من الشيطان الرجيم", "")
            .replace("اعوذ بالله السميع العليم من الشيطان الرجيم", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun scoreCandidate(
        queryNormalized: String,
        queryTokens: List<String>,
        querySet: Set<String>,
        candidate: IndexedAyah,
        previousAyah: AyahKey?,
    ): Float {
        if (candidate.tokens.isEmpty()) return 0f
        val matchedInQuery = queryTokens.count { it in candidate.tokenSet }
        val precision = matchedInQuery.toFloat() / queryTokens.size.toFloat()
        val matchedInCandidate = candidate.tokens.count { it in querySet }
        val recall = matchedInCandidate.toFloat() / candidate.tokens.size.toFloat()

        val f1 = if (precision + recall > 0f) {
            (2f * precision * recall) / (precision + recall)
        } else {
            0f
        }

        val prefixLen = minOf(queryNormalized.length, candidate.normalizedText.length)
        val candidatePrefix = candidate.normalizedText.substring(0, prefixLen)
        val prefixSim = TextSimilarity.normalizedSimilarity(queryNormalized, candidatePrefix)
        val fullSim = TextSimilarity.normalizedSimilarity(queryNormalized, candidate.normalizedText)
        val charScore = maxOf(fullSim, prefixSim * 0.95f)

        val continuityBonus = computeContinuityBonus(previousAyah, candidate.entry.key)
        return (0.45f * precision + 0.25f * f1 + 0.30f * charScore + continuityBonus).coerceAtMost(1.0f)
    }

    private fun computeContinuityBonus(previous: AyahKey?, candidate: AyahKey): Float {
        if (previous == null || previous.surah != candidate.surah) return 0f
        val diff = candidate.ayah.value - previous.ayah.value
        return when {
            diff == 1 -> 0.14f         // Next ayah in sequence
            diff == 0 -> 0.10f         // Reciter repeated the exact same ayah
            diff in -5..-1 -> 0.09f    // Reciter went back to repeat earlier ayahs / previous page
            diff in 2..4 -> 0.05f      // Short skipped/merged ayah
            else -> 0.03f              // Same Surah preference
        }
    }
}
