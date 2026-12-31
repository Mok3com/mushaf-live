package com.quranmushaf.android.asr

import android.content.Context
import com.quranmushaf.android.audio.AndroidAudioDecoder
import com.quranmushaf.core.alignment.DirectQuranAlignmentEngine
import com.quranmushaf.core.alignment.SurahHintDetector
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordPosition
import com.quranmushaf.core.model.WordTimestamp
import dev.tilawa.Passage
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * 100% offline Quran-specialized acoustic recitation tracker powered by Tilawa v6 (`dev.tilawa:tilawa-android`).
 *
 * Key design:
 * 1. Bundles all 4 Tilawa v6 model/reference files inside APK `assets/tilawa_v6/` (zero internet required).
 * 2. Uses filename + ID3 metadata Surah hinting ([SurahHintDetector]) to lock onto the exact Surah/Ayah
 *    in ~2 seconds, while still automatically following if the reciter reads another Surah or repeats ayahs.
 * 3. Streams 2-second 16kHz mono chunks directly from [AndroidAudioDecoder] without waiting for full-file decoding,
 *    emitting live [AlignmentResult] updates so the Mushaf opens and highlights words immediately.
 */
class AndroidTilawaEngine(
    private val context: Context,
    private val audioDecoder: AndroidAudioDecoder,
) : DirectQuranAlignmentEngine {

    private val initMutex = Mutex()

    @Volatile
    private var tilawaInstance: Tilawa? = null

    fun isBundledModelReady(): Boolean = true

    override suspend fun analyzeStreaming(
        track: AudioTrack,
        surahHint: SurahNumber?,
        allAyahs: List<AyahEntry>,
        mujawwadMode: Boolean,
        onProgress: (stageLabel: String, progress: Float) -> Unit,
        onPartialResult: suspend (AlignmentResult) -> Unit,
    ): AlignmentResult = withContext(Dispatchers.Default) {
        onProgress("تجهيز محرك تلاوة للقرآن الكريم...", 0.06f)
        val tilawa = getOrInitTilawa { p ->
            val mapped = 0.06f + p.coerceIn(0f, 1f) * 0.12f
            onProgress("تحميل جداول المصحف الصوتي محلياً...", mapped)
        }

        // Combine filename hint with ID3 TITLE/ALBUM metadata tags
        val effectiveHint = surahHint ?: run {
            val metaHints = audioDecoder.extractMetadataHints(track.sourcePath)
            if (metaHints.isNotEmpty()) {
                SurahHintDetector.detectSurahHint(*metaHints.toTypedArray())
            } else {
                null
            }
        }

        val hintLabel = effectiveHint?.let { SurahCatalog.nameWithPrefix(it) }
        val modeSuffix = if (mujawwadMode) " • وضع المجوّد" else ""
        onProgress(
            if (hintLabel != null) "التعرّف السريع ($hintLabel$modeSuffix)..." else "التعرّف الصوتي على السورة والآية$modeSuffix...",
            0.20f,
        )

        val ayahByKey = allAyahs.associateBy { it.key }
        var session = if (effectiveHint != null) {
            val surahInfo = SurahCatalog.get(effectiveHint)
            tilawa.startMemorization(
                Passage(
                    surah = effectiveHint.value,
                    fromAyah = 1,
                    toAyah = surahInfo.ayahCount,
                ),
            )
        } else {
            tilawa.startFreeRecitation()
        }

        val runs = mutableListOf<MutableAyahRun>()
        val smoother = com.quranmushaf.core.alignment.RecitationPositionSmoother(
            initialSurahHint = effectiveHint,
            mujawwadMode = mujawwadMode,
        )
        var lastEmittedWordEvents = 0
        var firstLockDetected = false
        var sessionBaseTimeMs = 0L
        var consecutiveLostChunks = 0
        var consecutiveSilentChunks = 0

        fun ingestEvents(events: List<TilawaEvent>): Boolean {
            var acceptedAny = false
            for (event in events) {
                if (event !is TilawaEvent.Position) continue
                if (event.state == "lost") continue

                val combinedCandidates = ArrayList<com.quranmushaf.core.alignment.PositionCandidate>(
                    event.observed.size + event.hypotheses.size,
                )
                for (c in event.observed) {
                    val ref = c.word
                    if (ref.surah in 1..114 && ref.ayah >= 1 && ref.word >= 1) {
                        combinedCandidates += com.quranmushaf.core.alignment.PositionCandidate(
                            ayahKey = AyahKey(SurahNumber(ref.surah), AyahNumber(ref.ayah)),
                            wordPosition = ref.word,
                            confidence = c.confidence.toFloat().coerceIn(0.1f, 1.0f),
                        )
                    }
                }
                for (c in event.hypotheses) {
                    val ref = c.word
                    if (ref.surah in 1..114 && ref.ayah >= 1 && ref.word >= 1) {
                        combinedCandidates += com.quranmushaf.core.alignment.PositionCandidate(
                            ayahKey = AyahKey(SurahNumber(ref.surah), AyahNumber(ref.ayah)),
                            wordPosition = ref.word,
                            confidence = c.confidence.toFloat().coerceIn(0.1f, 1.0f),
                        )
                    }
                }
                if (combinedCandidates.isEmpty()) continue

                val isLocked = event.state == "locked"
                val chosen = smoother.selectBestCandidate(combinedCandidates, isLocked = isLocked) ?: continue
                acceptedAny = true

                val key = chosen.ayahKey
                val page = ayahByKey[key]?.page ?: SurahCatalog.get(key.surah).startPage
                val realTimeMs = (sessionBaseTimeMs + event.timeMs.coerceAtLeast(0L)).coerceAtLeast(0L)
                val confidence = chosen.confidence

                val currentRun = runs.lastOrNull()
                if (currentRun != null && currentRun.ayahKey == key) {
                    currentRun.recordWord(chosen.wordPosition, realTimeMs, confidence)
                } else {
                    if (currentRun != null && realTimeMs > currentRun.endMs) {
                        currentRun.endMs = realTimeMs
                    }
                    val nextRun = MutableAyahRun(
                        ayahKey = key,
                        page = page,
                        startMs = realTimeMs,
                        endMs = realTimeMs + 400L,
                        confidence = confidence,
                    )
                    nextRun.recordWord(chosen.wordPosition, realTimeMs, confidence)
                    runs += nextRun
                }
            }
            return acceptedAny
        }

        try {
            audioDecoder.decodeStreamingChunks(
                sourcePath = track.sourcePath,
                chunkSeconds = 2,
            ) { pcmChunk, decodedMs, totalDurationMs ->
                coroutineContext.ensureActive()

                // In Mujawwad mode, skip extended dead-silence breathing pauses (>2s) from feeding
                // into Tilawa's acoustic context while keeping exact real-time alignment via sessionBaseTimeMs.
                if (mujawwadMode && isNearSilent(pcmChunk)) {
                    consecutiveSilentChunks++
                    if (consecutiveSilentChunks >= 2) {
                        sessionBaseTimeMs += (pcmChunk.size * 1000L) / 16_000L
                        return@decodeStreamingChunks true
                    }
                } else {
                    consecutiveSilentChunks = 0
                }

                val events = session.pushAudio(pcmChunk, 16_000)
                val accepted = ingestEvents(events)

                if (accepted) {
                    consecutiveLostChunks = 0
                } else if (smoother.anchoredSurah != null) {
                    consecutiveLostChunks++
                    // Auto Re-Anchor after ~4s (2 chunks) without a lock so Mujawwad repetitions & long Madds
                    // re-lock immediately inside the anchored Surah instead of drifting to another Surah.
                    val reanchorThreshold = if (mujawwadMode) 2 else 3
                    if (consecutiveLostChunks >= reanchorThreshold) {
                        consecutiveLostChunks = 0
                        val anchorSurah = smoother.anchoredSurah
                        if (anchorSurah != null) {
                            val surahInfo = SurahCatalog.get(anchorSurah)
                            val lastAyah = smoother.lastAcceptedAyah
                                ?.takeIf { it.surah == anchorSurah }
                                ?.ayah?.value ?: 1
                            val fromAyah = (lastAyah - 4).coerceAtLeast(1)
                            runCatching { session.dispose() }
                            sessionBaseTimeMs = decodedMs
                            session = tilawa.startMemorization(
                                Passage(
                                    surah = anchorSurah.value,
                                    fromAyah = fromAyah,
                                    toAyah = surahInfo.ayahCount,
                                ),
                            )
                        }
                    }
                }

                val totalWordEvents = runs.sumOf { it.wordMarks.size }
                if (runs.isNotEmpty() && (!firstLockDetected || totalWordEvents > lastEmittedWordEvents)) {
                    firstLockDetected = true
                    lastEmittedWordEvents = totalWordEvents
                    onPartialResult(buildAlignmentResult(track, runs, ayahByKey))
                }

                val fraction = if (totalDurationMs > 0L) {
                    (decodedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    (decodedMs.toFloat() / 120_000f).coerceIn(0f, 0.92f)
                }
                val latestRun = runs.lastOrNull()
                val stageText = if (latestRun != null) {
                    val surahName = SurahCatalog.nameWithPrefix(latestRun.ayahKey.surah)
                    "$surahName • آية ${latestRun.ayahKey.ayah.value} (جاري المزامنة$modeSuffix...)"
                } else if (hintLabel != null) {
                    "جاري المطابقة الصوتية ($hintLabel$modeSuffix)..."
                } else {
                    "جاري التعرّف على السورة والآيات$modeSuffix..."
                }
                onProgress(stageText, 0.20f + fraction * 0.76f)
                true
            }

            val drained = session.end()
            ingestEvents(drained)
        } finally {
            runCatching { session.dispose() }
        }

        val finalResult = buildAlignmentResult(track, runs, ayahByKey)
        if (finalResult.ayahs.isNotEmpty()) {
            onPartialResult(finalResult)
        }
        finalResult
    }

    private fun isNearSilent(samples: FloatArray): Boolean {
        if (samples.isEmpty()) return true
        var sumSq = 0.0
        var i = 0
        while (i < samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
            i += 4 // stride-4 sampling for fast RMS check
        }
        val count = (samples.size + 3) / 4
        val rms = kotlin.math.sqrt(sumSq / count.coerceAtLeast(1))
        return rms < 0.004
    }

    suspend fun release() {
        val current = initMutex.withLock {
            val prev = tilawaInstance
            tilawaInstance = null
            prev
        }
        runCatching { current?.dispose() }
    }

    suspend fun loadOfflineTilawa(onProgress: (Float) -> Unit = {}): Tilawa =
        getOrInitTilawa(onProgress)

    private suspend fun getOrInitTilawa(onProgress: (Float) -> Unit): Tilawa {
        tilawaInstance?.let { return it }
        return initMutex.withLock {
            tilawaInstance?.let { return@withLock it }

            val cacheDir = File(context.noBackupFilesDir, "tilawa")
            val bundleDir = File(context.filesDir, "tilawa_v6_bundle")
            val needsStaging = !isTilawaCachePopulated(cacheDir)
            if (needsStaging) {
                stageBundledAssets(bundleDir, onProgress)
            }

            val options = TilawaOptions(
                assetBase = "file://${bundleDir.absolutePath}",
                threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
                telemetry = false,
                onProgress = { dp ->
                    val frac = if (dp.total > 0L) dp.loaded.toFloat() / dp.total.toFloat() else 0.5f
                    onProgress(frac)
                },
            )
            val created = Tilawa.create(context, options)
            tilawaInstance = created

            // Once Tilawa has verified and cached models in noBackupFilesDir/tilawa, drop duplicate staging files
            if (bundleDir.exists()) {
                runCatching { bundleDir.deleteRecursively() }
            }
            created
        }
    }

    private fun isTilawaCachePopulated(cacheDir: File): Boolean {
        if (!cacheDir.isDirectory) return false
        val files = cacheDir.walkTopDown().filter { it.isFile && it.length() > 1_000_000L }.toList()
        return files.size >= 3
    }

    private fun stageBundledAssets(bundleDir: File, onProgress: (Float) -> Unit) {
        val total = BUNDLED_TILAWA_FILES.size.toFloat()
        BUNDLED_TILAWA_FILES.forEachIndexed { index, relativePath ->
            val target = File(bundleDir, relativePath)
            if (!target.exists() || target.length() == 0L) {
                target.parentFile?.mkdirs()
                val temp = File(target.parentFile, "${target.name}.part")
                try {
                    context.assets.open("$ASSET_ROOT/$relativePath").use { input ->
                        temp.outputStream().use { out ->
                            input.copyTo(out, bufferSize = 65_536)
                        }
                    }
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                } catch (e: Exception) {
                    temp.delete()
                    throw e
                }
            }
            onProgress((index + 1) / total * 0.5f)
        }
    }

    private fun buildAlignmentResult(
        track: AudioTrack,
        runs: List<MutableAyahRun>,
        ayahByKey: Map<AyahKey, AyahEntry>,
    ): AlignmentResult {
        val timestamps = runs.mapIndexed { idx, run ->
            val nextStartMs = runs.getOrNull(idx + 1)?.startMs
            val effectiveEnd = maxOf(run.endMs, nextStartMs ?: (run.endMs + 400L), run.startMs + 250L)
            val totalWordsInAyah = ayahByKey[run.ayahKey]?.words?.size ?: run.maxWordPosition
            val words = run.buildWordTimestamps(effectiveEnd, totalWordsInAyah)
            AyahTimestamp(
                ayahKey = run.ayahKey,
                page = run.page,
                start = Millis(run.startMs),
                end = Millis(effectiveEnd),
                words = words,
                confidence = run.confidence,
            )
        }

        val detectedSurah = timestamps
            .groupingBy { it.ayahKey.surah }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        return AlignmentResult(
            fileHash = track.fileHash,
            detectedSurah = detectedSurah,
            ayahs = timestamps,
        )
    }

    private class MutableAyahRun(
        val ayahKey: AyahKey,
        val page: PageNumber,
        val startMs: Long,
        var endMs: Long,
        var confidence: Float,
    ) {
        val wordMarks: MutableList<Pair<Int, Long>> = mutableListOf()
        var maxWordPosition: Int = 1

        fun recordWord(wordPos1Based: Int, timeMs: Long, conf: Float) {
            if (wordPos1Based > maxWordPosition) maxWordPosition = wordPos1Based
            if (conf > confidence) confidence = conf
            if (timeMs + 300L > endMs) endMs = timeMs + 300L
            val last = wordMarks.lastOrNull()
            if (last == null || last.first != wordPos1Based) {
                wordMarks += wordPos1Based to timeMs
            }
        }

        fun buildWordTimestamps(effectiveEndMs: Long, totalWordsInAyah: Int): List<WordTimestamp> {
            if (wordMarks.isEmpty()) return emptyList()
            val clampedCount = totalWordsInAyah.coerceAtLeast(maxWordPosition)
            val result = ArrayList<WordTimestamp>(wordMarks.size)
            for (i in wordMarks.indices) {
                val (pos, start) = wordMarks[i]
                val nextTime = wordMarks.getOrNull(i + 1)?.second ?: effectiveEndMs
                val safeEnd = nextTime.coerceAtLeast(start + 120L)
                val safePos = pos.coerceIn(1, clampedCount)
                result += WordTimestamp(
                    wordKey = com.quranmushaf.core.model.WordKey(
                        surah = ayahKey.surah,
                        ayah = ayahKey.ayah,
                        position = WordPosition(safePos),
                    ),
                    page = page,
                    start = Millis(start),
                    end = Millis(safeEnd),
                )
            }
            return result
        }
    }

    private companion object {
        const val ASSET_ROOT = "tilawa_v6"
        val BUNDLED_TILAWA_FILES = listOf(
            "models/tilawa-v6-lite-int8/2/manifest.json",
            "models/tilawa-v6-lite-int8/2/model.onnx",
            "models/tilawa-v6-verifier-int8/2/verifier.onnx",
            "reference/ref-v6-45.json",
        )
    }
}
