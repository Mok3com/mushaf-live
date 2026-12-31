package com.quranmushaf.core.alignment

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class ModelArtifactSpec(
    val fileName: String,
    val downloadUrl: String,
)

/**
 * Manages one-time download and local presence verification for the offline
 * quantized Whisper Quran ONNX model files (shared by Android and Windows).
 */
class OfflineModelManager(
    private val modelDir: File,
    private val artifacts: List<ModelArtifactSpec> = DefaultQuranWhisperArtifacts,
) {
    fun isReady(): Boolean = artifacts.all { spec ->
        val f = File(modelDir, spec.fileName)
        f.exists() && f.length() > 0L
    }

    fun fileFor(name: String): File = File(modelDir, name)

    suspend fun ensureDownloaded(
        onProgress: (fileName: String, overallProgress: Float) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        if (!modelDir.exists()) modelDir.mkdirs()

        artifacts.forEachIndexed { idx, spec ->
            coroutineContext.ensureActive()
            val target = File(modelDir, spec.fileName)
            if (!target.exists() || target.length() == 0L) {
                downloadFileAtomically(spec.downloadUrl, target) { fileFraction ->
                    val overall = (idx + fileFraction) / artifacts.size.toFloat()
                    onProgress(spec.fileName, overall.coerceIn(0f, 1f))
                }
            }
            onProgress(spec.fileName, (idx + 1).toFloat() / artifacts.size.toFloat())
        }
    }

    private suspend fun downloadFileAtomically(
        url: String,
        target: File,
        onFileProgress: (Float) -> Unit,
    ) {
        val temp = File(target.parentFile, "${target.name}.part")
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                error("فشل تحميل ${target.name} (HTTP ${conn.responseCode})")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(16_384)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onFileProgress(downloaded.toFloat() / totalBytes.toFloat())
                        }
                    }
                }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (ce: CancellationException) {
            temp.delete()
            throw ce
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    companion object {
        const val ENCODER_FILE = "base-encoder.int8.onnx"
        const val DECODER_FILE = "base-decoder.int8.onnx"
        const val TOKENS_FILE = "base-tokens.txt"

        private const val BASE_URL =
            "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main"

        val DefaultQuranWhisperArtifacts: List<ModelArtifactSpec> = listOf(
            ModelArtifactSpec(ENCODER_FILE, "$BASE_URL/$ENCODER_FILE"),
            ModelArtifactSpec(DECODER_FILE, "$BASE_URL/$DECODER_FILE"),
            ModelArtifactSpec(TOKENS_FILE, "$BASE_URL/$TOKENS_FILE"),
        )
    }
}
