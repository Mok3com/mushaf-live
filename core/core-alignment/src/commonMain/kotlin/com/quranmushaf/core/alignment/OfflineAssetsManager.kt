package com.quranmushaf.core.alignment

/**
 * Platform-agnostic contract for checking and downloading offline packs:
 * 1) Full 604-page QUL/Quran.com Tajweed Mushaf
 * 2) Offline Whisper Quran ONNX speech recognition model
 */
interface OfflineAssetsManager {
    suspend fun cachedMushafPagesCount(): Int
    fun isWhisperModelReady(): Boolean

    suspend fun downloadFullMushaf(
        onProgress: (downloadedPages: Int, totalPages: Int) -> Unit,
    )

    suspend fun downloadWhisperModel(
        onProgress: (fileName: String, progress: Float) -> Unit,
    )
}
