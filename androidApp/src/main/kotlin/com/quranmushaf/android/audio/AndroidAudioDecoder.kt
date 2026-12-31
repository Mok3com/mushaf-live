package com.quranmushaf.android.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.quranmushaf.core.alignment.AudioDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/**
 * Memory-safe streaming audio decoder for Android (MP3, M4A, WAV, OGG, OPUS).
 * Downmixes to mono and resamples to 16kHz ON THE FLY in small chunks (default 2 seconds = 128 KB)
 * so recognition starts in <1 second without decoding the whole file into memory first.
 */
class AndroidAudioDecoder(
    private val context: Context,
) : AudioDecoder {

    /**
     * Reads ID3/container TITLE and ALBUM tags from the audio file to assist Surah hinting.
     */
    suspend fun extractMetadataHints(sourcePath: String): List<String> =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val uri = Uri.parse(sourcePath)
                retriever.setDataSource(context, uri)
                listOfNotNull(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                ).map { it.trim() }.filter { it.isNotEmpty() }
            } catch (_: Throwable) {
                emptyList()
            } finally {
                runCatching { retriever.release() }
            }
        }

    /**
     * Streams decoded 16kHz mono float PCM chunks (each [chunkSeconds] long) directly to [onChunk].
     * Return `false` from [onChunk] to stop decoding early.
     */
    suspend fun decodeStreamingChunks(
        sourcePath: String,
        chunkSeconds: Int = 2,
        onChunk: suspend (pcm16kMono: FloatArray, decodedMs: Long, totalDurationMs: Long) -> Boolean,
    ) = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val uri = Uri.parse(sourcePath)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        try {
            if (pfd != null) {
                extractor.setDataSource(pfd.fileDescriptor)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            val audioTrackIndex = findAudioTrack(extractor)
                ?: error("الملف المختار لا يحتوي على مسار صوتي صالح")
            extractor.selectTrack(audioTrackIndex)

            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: error("تعذّر قراءة نوع الملف الصوتي")
            val initialRate = format.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            val initialChannels = format.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)
            val totalDurationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                runCatching { format.getLong(MediaFormat.KEY_DURATION) / 1000L }.getOrDefault(0L)
            } else {
                0L
            }

            decodeChunksInternal(
                extractor = extractor,
                format = format,
                mime = mime,
                initialSampleRate = initialRate,
                initialChannels = initialChannels,
                totalDurationMs = totalDurationMs,
                chunkSizeSamples = (TARGET_SAMPLE_RATE * chunkSeconds).coerceAtLeast(TARGET_SAMPLE_RATE),
                onChunk = onChunk,
            )
        } finally {
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }
    }

    override suspend fun decodeToPcm16kMono(sourcePath: String): FloatArray {
        val collector = PrimitiveFloatCollector(initialCapacity = TARGET_SAMPLE_RATE * 30)
        decodeStreamingChunks(sourcePath = sourcePath, chunkSeconds = 4) { chunk, _, _ ->
            for (sample in chunk) {
                if (collector.size >= MAX_DECODED_SAMPLES) return@decodeStreamingChunks false
                collector.add(sample)
            }
            true
        }
        return collector.toTrimmedArray()
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true) return i
        }
        return null
    }

    private suspend fun decodeChunksInternal(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        initialSampleRate: Int,
        initialChannels: Int,
        totalDurationMs: Long,
        chunkSizeSamples: Int,
        onChunk: suspend (FloatArray, Long, Long) -> Boolean,
    ) {
        val codec = MediaCodec.createDecoderByType(mime)
        var currentSampleRate = initialSampleRate.coerceAtLeast(8_000)
        var currentChannels = initialChannels.coerceIn(1, 8)
        var resampleCursor = 0.0

        val chunkBuffer = FloatArray(chunkSizeSamples)
        var chunkFill = 0
        var totalSamplesEmitted = 0L

        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var keepGoing = true

            while (!outputDone && keepGoing) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        if (inBuffer != null) {
                            val sampleSize = extractor.readSampleData(inBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIndex,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime.coerceAtLeast(0L),
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                when (val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        currentSampleRate = outFormat.getIntegerOrDefault(
                            MediaFormat.KEY_SAMPLE_RATE,
                            currentSampleRate,
                        ).coerceAtLeast(8_000)
                        currentChannels = outFormat.getIntegerOrDefault(
                            MediaFormat.KEY_CHANNEL_COUNT,
                            currentChannels,
                        ).coerceIn(1, 8)
                    }

                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    else -> if (outIndex >= 0) {
                        val outBuffer = codec.getOutputBuffer(outIndex)
                        if (outBuffer != null && bufferInfo.size > 0) {
                            outBuffer.position(bufferInfo.offset)
                            outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuffer.slice()
                                .order(ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val frameCount = totalShorts / currentChannels
                            if (frameCount > 0) {
                                val step = currentSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
                                while (resampleCursor < frameCount && keepGoing) {
                                    val frameIdx = resampleCursor.toInt()
                                    val base = frameIdx * currentChannels
                                    var sum = 0f
                                    for (c in 0 until currentChannels) {
                                        sum += shortBuf.get(base + c) / 32768.0f
                                    }
                                    chunkBuffer[chunkFill++] = sum / currentChannels
                                    resampleCursor += step

                                    if (chunkFill >= chunkSizeSamples) {
                                        totalSamplesEmitted += chunkFill
                                        val decodedMs = (totalSamplesEmitted * 1000L) / TARGET_SAMPLE_RATE
                                        val payload = chunkBuffer.copyOf(chunkFill)
                                        chunkFill = 0
                                        keepGoing = onChunk(payload, decodedMs, totalDurationMs)
                                    }
                                }
                                resampleCursor -= frameCount
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (keepGoing && chunkFill > 0) {
                totalSamplesEmitted += chunkFill
                val decodedMs = (totalSamplesEmitted * 1000L) / TARGET_SAMPLE_RATE
                onChunk(chunkBuffer.copyOf(chunkFill), decodedMs, totalDurationMs)
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultValue: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(defaultValue) else defaultValue

    private class PrimitiveFloatCollector(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
        var size: Int = 0
            private set

        fun add(value: Float) {
            if (size >= data.size) {
                val nextSize = (data.size * 3) / 2 + 1024
                data = data.copyOf(nextSize)
            }
            data[size++] = value
        }

        fun toTrimmedArray(): FloatArray = data.copyOf(size)
    }

    private companion object {
        const val TARGET_SAMPLE_RATE = 16_000
        const val TIMEOUT_US = 10_000L
        const val MAX_DECODED_SAMPLES = TARGET_SAMPLE_RATE * 60 * 30
    }
}
