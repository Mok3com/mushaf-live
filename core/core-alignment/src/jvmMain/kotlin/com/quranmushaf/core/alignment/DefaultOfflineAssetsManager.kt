package com.quranmushaf.core.alignment

import com.quranmushaf.core.database.QulJsonQuranRepository
import com.quranmushaf.core.database.QuranApiPageDownloader

/**
 * Shared JVM/Android implementation of [OfflineAssetsManager].
 * Reuses [QuranApiPageDownloader] and [OfflineModelManager] with zero duplicated logic.
 */
class DefaultOfflineAssetsManager(
    private val quranRepository: QulJsonQuranRepository,
    private val pageDownloader: QuranApiPageDownloader,
    private val modelManager: OfflineModelManager,
) : OfflineAssetsManager {

    override suspend fun cachedMushafPagesCount(): Int =
        quranRepository.cachedPageCount()

    override fun isWhisperModelReady(): Boolean =
        modelManager.isReady()

    override suspend fun downloadFullMushaf(
        onProgress: (downloadedPages: Int, totalPages: Int) -> Unit,
    ) {
        pageDownloader.downloadAllPages(
            repository = quranRepository,
            onProgress = onProgress,
        )
    }

    override suspend fun downloadWhisperModel(
        onProgress: (fileName: String, progress: Float) -> Unit,
    ) {
        modelManager.ensureDownloaded(onProgress = onProgress)
    }
}
