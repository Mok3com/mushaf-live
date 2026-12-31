package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.Millis

data class TranscribedWord(
    val text: String,
    val start: Millis,
    val end: Millis,
)

data class TranscribedSegment(
    val text: String,
    val start: Millis,
    val end: Millis,
    val words: List<TranscribedWord> = emptyList(),
)

/**
 * Platform-agnostic contract for offline Quran ASR (e.g., sherpa-onnx / whisper.cpp).
 */
fun interface SpeechRecognizerEngine {
    suspend fun transcribe(
        pcm16kMono: FloatArray,
        onProgress: (Float) -> Unit,
    ): List<TranscribedSegment>
}

/**
 * Optional progressive extension allowing ASR engines to emit transcribed segments
 * chunk-by-chunk so the UI opens the detected Surah & Page after the very first chunk (~3-5s)
 * instead of waiting for the entire recitation to finish.
 */
interface ProgressiveSpeechRecognizerEngine : SpeechRecognizerEngine {
    suspend fun transcribeProgressive(
        pcm16kMono: FloatArray,
        onProgress: (Float) -> Unit,
        onSegmentsChunk: suspend (List<TranscribedSegment>) -> Unit,
    ): List<TranscribedSegment>

    override suspend fun transcribe(
        pcm16kMono: FloatArray,
        onProgress: (Float) -> Unit,
    ): List<TranscribedSegment> = transcribeProgressive(pcm16kMono, onProgress) {}
}

/**
 * Platform-agnostic contract for decoding MP3/WAV/M4A/OGG into 16kHz mono PCM floats.
 */
fun interface AudioDecoder {
    suspend fun decodeToPcm16kMono(sourcePath: String): FloatArray
}

/**
 * Direct streaming Quran recitation tracker (e.g., Tilawa on-device acoustic engine)
 * that maps streamed 16kHz audio chunks directly to exact Quranic (Surah, Ayah, Word) positions
 * without needing full-file decoding or fuzzy Arabic text search.
 */
interface DirectQuranAlignmentEngine {
    suspend fun analyzeStreaming(
        track: com.quranmushaf.core.model.AudioTrack,
        surahHint: com.quranmushaf.core.model.SurahNumber?,
        allAyahs: List<com.quranmushaf.core.model.AyahEntry>,
        mujawwadMode: Boolean = false,
        onProgress: (stageLabel: String, progress: Float) -> Unit,
        onPartialResult: suspend (com.quranmushaf.core.model.AlignmentResult) -> Unit,
    ): com.quranmushaf.core.model.AlignmentResult
}
