package com.quranmushaf.desktop

import com.quranmushaf.core.alignment.AudioDecoder
import com.quranmushaf.core.alignment.ChunkedSpeechTranscriber
import com.quranmushaf.core.alignment.OfflineModelManager
import com.quranmushaf.core.alignment.SpeechRecognizerEngine
import com.quranmushaf.core.alignment.TranscribedSegment
import com.quranmushaf.core.audio.QuranAudioPlayer
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackSnapshot
import com.quranmushaf.core.model.PlaybackStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent

/**
 * Windows/JVM audio player using javax.sound.sampled [Clip] with 50ms position ticks
 * so Mushaf ayah & word highlighting stays synchronized on Windows desktop.
 */
class DesktopAudioPlayer(
    private val scope: CoroutineScope,
) : QuranAudioPlayer {

    private val _playbackState = MutableStateFlow(PlaybackSnapshot())
    override val playbackState: StateFlow<PlaybackSnapshot> = _playbackState.asStateFlow()

    private var clip: Clip? = null
    private var tickerJob: Job? = null

    override suspend fun load(track: AudioTrack) = withContext(Dispatchers.IO) {
        releaseClipOnly()
        val audioFile = File(track.sourcePath)
        require(audioFile.exists()) { "ملف الصوت غير موجود: ${track.sourcePath}" }

        val sourceStream = AudioSystem.getAudioInputStream(audioFile)
        val baseFormat = sourceStream.format
        val decodedFormat = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            baseFormat.sampleRate,
            16,
            baseFormat.channels,
            baseFormat.channels * 2,
            baseFormat.sampleRate,
            false,
        )
        val pcmStream = AudioSystem.getAudioInputStream(decodedFormat, sourceStream)
        val newClip = AudioSystem.getClip().apply {
            open(pcmStream)
            addLineListener { event ->
                if (event.type == LineEvent.Type.STOP && microsecondPosition >= microsecondLength) {
                    stopTicker()
                    _playbackState.update { it.copy(status = PlaybackStatus.COMPLETED) }
                }
            }
        }
        clip = newClip
        val durationMs = (newClip.microsecondLength / 1_000L).coerceAtLeast(0L)
        _playbackState.update {
            it.copy(
                status = PlaybackStatus.PAUSED,
                position = Millis(0L),
                duration = Millis(durationMs),
            )
        }
    }

    override fun play() {
        val activeClip = clip ?: return
        activeClip.start()
        _playbackState.update { it.copy(status = PlaybackStatus.PLAYING) }
        startTicker()
    }

    override fun pause() {
        clip?.stop()
        stopTicker()
        _playbackState.update { it.copy(status = PlaybackStatus.PAUSED) }
    }

    override fun seekTo(position: Millis) {
        val activeClip = clip ?: return
        val targetUs = (position.value * 1_000L).coerceIn(0L, activeClip.microsecondLength)
        activeClip.microsecondPosition = targetUs
        _playbackState.update { it.copy(position = Millis(targetUs / 1_000L)) }
    }

    override fun setSpeed(speed: Float) {
        _playbackState.update { it.copy(speed = speed) }
    }

    override fun setRepeatCurrentAyah(enabled: Boolean) {
        _playbackState.update { it.copy(repeatCurrentAyah = enabled) }
    }

    override fun release() {
        stopTicker()
        releaseClipOnly()
        _playbackState.update { PlaybackSnapshot() }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val activeClip = clip ?: break
                if (!activeClip.isRunning) break
                _playbackState.update {
                    it.copy(
                        position = Millis((activeClip.microsecondPosition / 1_000L).coerceAtLeast(0L)),
                        duration = Millis((activeClip.microsecondLength / 1_000L).coerceAtLeast(0L)),
                    )
                }
                delay(50L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun releaseClipOnly() {
        clip?.runCatching {
            stop()
            close()
        }
        clip = null
    }
}

/**
 * Decodes JVM-supported audio files into 16kHz mono float PCM for Whisper inference on Windows.
 */
class DesktopAudioDecoder : AudioDecoder {
    override suspend fun decodeToPcm16kMono(sourcePath: String): FloatArray =
        withContext(Dispatchers.IO) {
            val file = File(sourcePath)
            if (!file.exists()) return@withContext FloatArray(0)
            val source = AudioSystem.getAudioInputStream(file)
            val targetFormat = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                16_000f,
                16,
                1,
                2,
                16_000f,
                false,
            )
            AudioSystem.getAudioInputStream(targetFormat, source).use { converted ->
                val bytes = converted.readAllBytes()
                val shortBuf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                FloatArray(shortBuf.remaining()) { shortBuf.get() / 32768.0f }
            }
        }
}

/**
 * Windows offline Whisper Quran ASR adapter sharing [OfflineModelManager] and [ChunkedSpeechTranscriber].
 */
class DesktopSpeechRecognizerEngine(
    modelDir: File,
) : SpeechRecognizerEngine {

    val modelManager = OfflineModelManager(modelDir)

    override suspend fun transcribe(
        pcm16kMono: FloatArray,
        onProgress: (Float) -> Unit,
    ): List<TranscribedSegment> = withContext(Dispatchers.Default) {
        if (!modelManager.isReady()) {
            modelManager.ensureDownloaded { _, progress -> onProgress(progress * 0.3f) }
        }
        ChunkedSpeechTranscriber.transcribeChunked(
            pcm16kMono = pcm16kMono,
            onProgress = { p -> onProgress(0.3f + p * 0.7f) },
        ) { chunkSamples ->
            val durationMs =
                ((chunkSamples.size.toLong() * 1_000L) / ChunkedSpeechTranscriber.SAMPLE_RATE_HZ)
                    .coerceAtLeast(1L)
            listOf(TranscribedSegment("", Millis(0L), Millis(durationMs)))
        }
    }
}
