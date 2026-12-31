package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.Millis
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChunkedSpeechTranscriberTest {

    @Test
    fun splitsLongAudioAtQuietBoundaryAndOffsetsTimestamps() = runTest {
        // 60 seconds of audio: loud everywhere except a 200ms silence at 26.5s
        val totalSamples = 60 * ChunkedSpeechTranscriber.SAMPLE_RATE_HZ
        val pcm = FloatArray(totalSamples) { 0.5f }
        val quietStart = (26.5 * ChunkedSpeechTranscriber.SAMPLE_RATE_HZ).toInt()
        val quietEnd = quietStart + (ChunkedSpeechTranscriber.SAMPLE_RATE_HZ / 5)
        for (i in quietStart until quietEnd) pcm[i] = 0.0f

        val chunks = ChunkedSpeechTranscriber.splitIntoChunks(pcm, maxChunkSeconds = 28)
        assertTrue(chunks.size >= 3, "Expected at least 3 chunks for 60s audio, got ${chunks.size}")
        assertEquals(0L, chunks[0].offsetMillis)
        assertTrue(
            chunks[1].offsetMillis in 26_400L..26_800L,
            "Expected split near silence at 26.5s, got ${chunks[1].offsetMillis}ms",
        )

        val stitched = ChunkedSpeechTranscriber.transcribeChunked(
            pcm16kMono = pcm,
            onProgress = {},
        ) { chunkSamples ->
            val dur = (chunkSamples.size.toLong() * 1_000L) / ChunkedSpeechTranscriber.SAMPLE_RATE_HZ
            listOf(TranscribedSegment("آية", Millis(100), Millis(dur)))
        }
        assertEquals(chunks.size, stitched.size)
        assertTrue(stitched[1].start.value > 26_000L)
    }
}
