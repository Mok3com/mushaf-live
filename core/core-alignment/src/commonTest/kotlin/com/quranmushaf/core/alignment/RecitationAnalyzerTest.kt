package com.quranmushaf.core.alignment

import com.quranmushaf.core.database.AlignmentCacheStore
import com.quranmushaf.core.database.SeededQuranRepository
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahNumber
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class RecitationAnalyzerTest {

    private class InMemoryCache : AlignmentCacheStore {
        private val map = mutableMapOf<FileHash, AlignmentResult>()
        var putCount = 0
        override suspend fun get(fileHash: FileHash): AlignmentResult? = map[fileHash]
        override suspend fun put(result: AlignmentResult) {
            putCount++
            map[result.fileHash] = result
        }
    }

    @Test
    fun detectsSurahIkhlasAyahsAndCachesResult() = runTest {
        val repository = SeededQuranRepository()
        val cache = InMemoryCache()
        var decodeCalls = 0
        val decoder = AudioDecoder {
            decodeCalls++
            FloatArray(1600)
        }
        val recognizer = SpeechRecognizerEngine { _, onProgress ->
            onProgress(1f)
            listOf(
                TranscribedSegment(
                    text = "قل هو الله أحد",
                    start = Millis(0),
                    end = Millis(3_000),
                ),
                TranscribedSegment(
                    text = "الله الصمد",
                    start = Millis(3_100),
                    end = Millis(5_500),
                ),
            )
        }

        val analyzer = RecitationAnalyzer(repository, cache, decoder, recognizer)
        val track = AudioTrack(
            id = "t1",
            displayName = "unknown_recording.mp3",
            sourcePath = "/tmp/unknown_recording.mp3",
            duration = Millis(6_000),
            fileHash = FileHash("abc123"),
        )

        val first = analyzer.analyze(track)
        assertEquals(SurahNumber(112), first.detectedSurah)
        assertEquals(2, first.ayahs.size)
        assertEquals(PageNumber(604), first.ayahs[0].page)
        assertEquals(AyahNumber(1), first.ayahs[0].ayahKey.ayah)
        assertEquals(AyahNumber(2), first.ayahs[1].ayahKey.ayah)
        assertEquals(4, first.ayahs[0].words.size)
        assertEquals(1, decodeCalls)
        assertEquals(1, cache.putCount)

        // Second run must hit cache without re-decoding or re-running ASR
        val second = analyzer.analyze(track)
        assertNotNull(second)
        assertEquals(1, decodeCalls)
    }
}
