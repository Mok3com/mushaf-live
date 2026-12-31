package com.quranmushaf.core.alignment

import com.quranmushaf.core.database.AlignmentCacheStore
import com.quranmushaf.core.database.QuranRepository
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahTimestamp

/**
 * Coordinates cache lookup, audio decoding, progressive Whisper ASR transcription,
 * Quranic ayah matching, word alignment, and cache persistence.
 * Emits partial [AlignmentResult] updates via [onPartialResult] after each chunk so
 * the Mushaf opens the detected Surah & Page within seconds instead of waiting for the full file.
 */
class RecitationAnalyzer(
    private val quranRepository: QuranRepository,
    private val cacheStore: AlignmentCacheStore,
    private val audioDecoder: AudioDecoder,
    private val speechRecognizer: SpeechRecognizerEngine,
    private val directEngine: DirectQuranAlignmentEngine? = null,
) {
    suspend fun analyze(
        track: AudioTrack,
        mujawwadMode: Boolean = false,
        onProgress: (stageLabel: String, progress: Float) -> Unit = { _, _ -> },
        onPartialResult: suspend (AlignmentResult) -> Unit = {},
    ): AlignmentResult {
        val effectiveCacheKey = if (mujawwadMode) {
            com.quranmushaf.core.model.FileHash("${track.fileHash.value}_mujawwad")
        } else {
            track.fileHash
        }
        onProgress("فحص الذاكرة المؤقتة...", 0.05f)
        cacheStore.get(effectiveCacheKey)?.let { cached ->
            onProgress("تم تحميل التوقيتات المحفوظة", 1.0f)
            return cached
        }

        if (directEngine != null) {
            val surahHint = SurahHintDetector.detectSurahHint(track.displayName)
            val allAyahs = quranRepository.getAllAyahs()
            val directResult = directEngine.analyzeStreaming(
                track = track,
                surahHint = surahHint,
                allAyahs = allAyahs,
                mujawwadMode = mujawwadMode,
                onProgress = onProgress,
                onPartialResult = onPartialResult,
            )
            if (directResult.ayahs.isNotEmpty()) {
                cacheStore.put(directResult.copy(fileHash = effectiveCacheKey))
            }
            onProgress("اكتمل التحليل", 1.0f)
            return directResult
        }

        onProgress("تجهيز الصوت للتحليل (16kHz)...", 0.12f)
        val pcm = audioDecoder.decodeToPcm16kMono(track.sourcePath)

        onProgress("التعرّف السريع على السورة والآيات...", 0.20f)
        val searcher = QuranIndexSearcher(quranRepository.getAllAyahs())
        val alignedAyahs = mutableListOf<AyahTimestamp>()
        var previousKey: AyahKey? = null

        suspend fun ingestSegments(newSegments: List<TranscribedSegment>) {
            var added = false
            for (segment in newSegments) {
                val matches = searcher.findSequentialMatches(segment.text, previousAyah = previousKey)
                if (matches.isEmpty()) continue
                if (matches.size == 1) {
                    val m = matches.first()
                    alignedAyahs += WordTimestampAligner.alignAyahWords(
                        ayah = m.ayah,
                        segment = segment,
                        confidence = m.confidence,
                    )
                    previousKey = m.ayah.key
                } else {
                    val totalDur = (segment.end.value - segment.start.value).coerceAtLeast(1L)
                    val weights = matches.map { it.ayah.words.size.coerceAtLeast(1) }
                    val totalWeight = weights.sum().coerceAtLeast(1)
                    var cursor = segment.start.value
                    matches.forEachIndexed { idx, m ->
                        val slice = if (idx == matches.lastIndex) {
                            segment.end.value - cursor
                        } else {
                            (totalDur * weights[idx]) / totalWeight
                        }
                        val subSeg = TranscribedSegment(
                            text = m.ayah.uthmaniText,
                            start = com.quranmushaf.core.model.Millis(cursor),
                            end = com.quranmushaf.core.model.Millis((cursor + slice).coerceAtLeast(cursor)),
                        )
                        cursor = subSeg.end.value
                        alignedAyahs += WordTimestampAligner.alignAyahWords(
                            ayah = m.ayah,
                            segment = subSeg,
                            confidence = m.confidence,
                        )
                        previousKey = m.ayah.key
                    }
                }
                added = true
            }
            if (added) {
                onPartialResult(buildResult(track, alignedAyahs))
            }
        }

        if (speechRecognizer is ProgressiveSpeechRecognizerEngine) {
            speechRecognizer.transcribeProgressive(
                pcm16kMono = pcm,
                onProgress = { asrProgress ->
                    val mapped = 0.20f + (asrProgress.coerceIn(0f, 1f) * 0.75f)
                    onProgress("مزامنة الآيات والكلمات...", mapped)
                },
                onSegmentsChunk = { chunkSegments -> ingestSegments(chunkSegments) },
            )
        } else {
            val segments = speechRecognizer.transcribe(pcm) { asrProgress ->
                val mapped = 0.20f + (asrProgress.coerceIn(0f, 1f) * 0.65f)
                onProgress("التعرّف الصوتي على التلاوة...", mapped)
            }
            onProgress("مطابقة الآيات وكلمات المصحف...", 0.90f)
            ingestSegments(segments)
        }

        val finalResult = buildResult(track, alignedAyahs)
        if (finalResult.ayahs.isNotEmpty()) {
            cacheStore.put(finalResult)
        }
        onProgress("اكتمل التحليل", 1.0f)
        return finalResult
    }

    private fun buildResult(
        track: AudioTrack,
        alignedAyahs: List<AyahTimestamp>,
    ): AlignmentResult {
        val detectedSurah = alignedAyahs
            .groupingBy { it.ayahKey.surah }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        return AlignmentResult(
            fileHash = track.fileHash,
            detectedSurah = detectedSurah,
            ayahs = alignedAyahs.toList(),
        )
    }
}
