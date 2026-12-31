package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.WordTimestamp
import com.quranmushaf.core.text.ArabicNormalizer
import com.quranmushaf.core.text.TextSimilarity

/**
 * Aligns a matched [AyahEntry]'s Mushaf words to word-level timestamps from ASR,
 * falling back to character-weighted proportional timing when word timestamps are absent.
 */
object WordTimestampAligner {

    fun alignAyahWords(
        ayah: AyahEntry,
        segment: TranscribedSegment,
        confidence: Float,
    ): AyahTimestamp {
        val mushafWords = ayah.words.filterNot { it.isAyahEndMarker }
        if (mushafWords.isEmpty()) {
            return AyahTimestamp(
                ayahKey = ayah.key,
                page = ayah.page,
                start = segment.start,
                end = segment.end,
                confidence = confidence,
                words = emptyList(),
            )
        }

        val wordTimestamps = if (segment.words.size == mushafWords.size) {
            alignOneToOne(mushafWords, segment.words)
        } else if (segment.words.isNotEmpty()) {
            alignFuzzyGreedy(mushafWords, segment.words, segment.start, segment.end)
        } else {
            alignProportionally(mushafWords, segment.start, segment.end)
        }

        return AyahTimestamp(
            ayahKey = ayah.key,
            page = ayah.page,
            start = segment.start,
            end = segment.end,
            confidence = confidence,
            words = wordTimestamps,
        )
    }

    private fun alignOneToOne(
        mushafWords: List<com.quranmushaf.core.model.MushafWord>,
        asrWords: List<TranscribedWord>,
    ): List<WordTimestamp> = mushafWords.zip(asrWords).map { (mw, aw) ->
        WordTimestamp(
            wordKey = mw.key,
            page = mw.page,
            start = aw.start,
            end = aw.end,
        )
    }

    private fun alignFuzzyGreedy(
        mushafWords: List<com.quranmushaf.core.model.MushafWord>,
        asrWords: List<TranscribedWord>,
        segStart: Millis,
        segEnd: Millis,
    ): List<WordTimestamp> {
        val normalizedAsr = asrWords.map { ArabicNormalizer.normalize(it.text) }
        val result = ArrayList<WordTimestamp>(mushafWords.size)
        var asrCursor = 0

        for ((index, mw) in mushafWords.withIndex()) {
            val target = ArabicNormalizer.normalize(mw.uthmaniText)
            val lookaheadEnd = minOf(asrCursor + 3, asrWords.size)
            var bestIdx = -1
            var bestScore = 0.45f

            for (j in asrCursor until lookaheadEnd) {
                val score = TextSimilarity.normalizedSimilarity(target, normalizedAsr[j])
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = j
                }
            }

            if (bestIdx >= 0) {
                val aw = asrWords[bestIdx]
                result += WordTimestamp(mw.key, mw.page, aw.start, aw.end)
                asrCursor = bestIdx + 1
            } else {
                val fallback = interpolateSlot(index, mushafWords.size, segStart, segEnd)
                result += WordTimestamp(mw.key, mw.page, fallback.first, fallback.second)
            }
        }
        return result
    }

    private fun alignProportionally(
        mushafWords: List<com.quranmushaf.core.model.MushafWord>,
        segStart: Millis,
        segEnd: Millis,
    ): List<WordTimestamp> {
        val totalDuration = (segEnd.value - segStart.value).coerceAtLeast(1L)
        val weights = mushafWords.map { ArabicNormalizer.normalize(it.uthmaniText).length.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)

        var cursor = segStart.value
        return mushafWords.mapIndexed { idx, mw ->
            val slice = if (idx == mushafWords.lastIndex) {
                segEnd.value - cursor
            } else {
                (totalDuration * weights[idx]) / totalWeight
            }
            val start = Millis(cursor)
            val end = Millis((cursor + slice).coerceAtLeast(cursor))
            cursor = end.value
            WordTimestamp(mw.key, mw.page, start, end)
        }
    }

    private fun interpolateSlot(
        index: Int,
        count: Int,
        segStart: Millis,
        segEnd: Millis,
    ): Pair<Millis, Millis> {
        val total = (segEnd.value - segStart.value).coerceAtLeast(1L)
        val start = segStart.value + (total * index) / count
        val end = segStart.value + (total * (index + 1)) / count
        return Millis(start) to Millis(end.coerceAtLeast(start))
    }
}
