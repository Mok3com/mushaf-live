package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.Millis
import kotlin.math.abs

/**
 * Splits long 16kHz mono PCM recitations (e.g., full Surah Al-Baqarah) into bounded
 * windows (~28 seconds) preferring low-energy silence boundaries so Whisper never
 * cuts mid-word and peak RAM remains flat across Android and Windows.
 */
object ChunkedSpeechTranscriber {

    const val SAMPLE_RATE_HZ = 16_000
    private const val DEFAULT_CHUNK_SECONDS = 28
    private const val SEARCH_WINDOW_SECONDS = 3

    data class AudioChunk(
        val samples: FloatArray,
        val offsetMillis: Long,
    )

    fun splitIntoChunks(
        pcm16kMono: FloatArray,
        maxChunkSeconds: Int = DEFAULT_CHUNK_SECONDS,
    ): List<AudioChunk> {
        if (pcm16kMono.isEmpty()) return emptyList()
        val maxSamples = maxChunkSeconds * SAMPLE_RATE_HZ
        if (pcm16kMono.size <= maxSamples) {
            return listOf(AudioChunk(pcm16kMono, offsetMillis = 0L))
        }

        val searchRadius = SEARCH_WINDOW_SECONDS * SAMPLE_RATE_HZ
        val chunks = mutableListOf<AudioChunk>()
        var start = 0

        while (start < pcm16kMono.size) {
            val hardEnd = minOf(start + maxSamples, pcm16kMono.size)
            val splitPoint = if (hardEnd >= pcm16kMono.size) {
                pcm16kMono.size
            } else {
                findQuietestSplitPoint(
                    pcm = pcm16kMono,
                    from = (hardEnd - searchRadius).coerceAtLeast(start + SAMPLE_RATE_HZ),
                    to = hardEnd,
                )
            }

            val slice = pcm16kMono.copyOfRange(start, splitPoint)
            val offsetMs = (start.toLong() * 1_000L) / SAMPLE_RATE_HZ
            chunks += AudioChunk(slice, offsetMs)
            start = splitPoint
        }
        return chunks
    }

    suspend fun transcribeChunked(
        pcm16kMono: FloatArray,
        maxChunkSeconds: Int = DEFAULT_CHUNK_SECONDS,
        onProgress: (Float) -> Unit,
        onChunkTranscribed: suspend (List<TranscribedSegment>) -> Unit = {},
        transcribeSingleChunk: suspend (FloatArray) -> List<TranscribedSegment>,
    ): List<TranscribedSegment> {
        val chunks = splitIntoChunks(pcm16kMono, maxChunkSeconds = maxChunkSeconds)
        if (chunks.isEmpty()) return emptyList()

        val allSegments = mutableListOf<TranscribedSegment>()
        chunks.forEachIndexed { idx, chunk ->
            val rawSegments = transcribeSingleChunk(chunk.samples)
            val offsetSegments = ArrayList<TranscribedSegment>(rawSegments.size)
            for (seg in rawSegments) {
                if (seg.text.isBlank()) continue
                val shifted = TranscribedSegment(
                    text = seg.text,
                    start = Millis(seg.start.value + chunk.offsetMillis),
                    end = Millis(seg.end.value + chunk.offsetMillis),
                    words = seg.words.map { w ->
                        TranscribedWord(
                            text = w.text,
                            start = Millis(w.start.value + chunk.offsetMillis),
                            end = Millis(w.end.value + chunk.offsetMillis),
                        )
                    },
                )
                offsetSegments += shifted
                allSegments += shifted
            }
            if (offsetSegments.isNotEmpty()) {
                onChunkTranscribed(offsetSegments)
            }
            onProgress((idx + 1).toFloat() / chunks.size.toFloat())
        }
        return allSegments
    }

    private fun findQuietestSplitPoint(pcm: FloatArray, from: Int, to: Int): Int {
        val frameSize = SAMPLE_RATE_HZ / 20 // 50ms energy window
        if (to - from <= frameSize) return to

        var bestPos = to
        var minEnergy = Float.MAX_VALUE
        var pos = from
        while (pos + frameSize <= to) {
            var energy = 0f
            for (i in pos until pos + frameSize) {
                energy += abs(pcm[i])
            }
            if (energy < minEnergy) {
                minEnergy = energy
                bestPos = pos + (frameSize / 2)
            }
            pos += frameSize
        }
        return bestPos
    }
}
