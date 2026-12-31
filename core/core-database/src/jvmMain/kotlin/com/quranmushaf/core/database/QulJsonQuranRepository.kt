package com.quranmushaf.core.database

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.PageNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Full 604-page offline QUL/Quran.com Tajweed Mushaf repository backed by local JSON files.
 * Always serves the complete 6,236-ayah index offline via [BundledQuranIndexLoader] so
 * audio recognition accurately identifies ANY Surah (1..114) even before downloading Tajweed packs.
 */
class QulJsonQuranRepository(
    private val pagesDirectory: File,
    private val fallback: QuranRepository = SeededQuranRepository(),
    private val pageDownloader: QuranPageFetcher? = null,
) : QuranRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val pageCache = ConcurrentHashMap<Int, MushafPage>()

    override suspend fun getPage(page: PageNumber): MushafPage? {
        pageCache[page.value]?.let { return it }

        val local = readLocalPage(page)
        if (local != null) {
            pageCache[page.value] = local
            return local
        }

        val fetched = pageDownloader?.fetchPage(page)
        if (fetched != null) {
            savePage(fetched)
            pageCache[page.value] = fetched
            return fetched
        }

        return BundledQuranIndexLoader.buildFallbackPage(page) ?: fallback.getPage(page)
    }

    override suspend fun getAllAyahs(): List<AyahEntry> = withContext(Dispatchers.Default) {
        val bundled = BundledQuranIndexLoader.allAyahs
        if (bundled.isNotEmpty()) bundled else fallback.getAllAyahs()
    }

    override suspend fun getAyah(key: AyahKey): AyahEntry? =
        getAllAyahs().firstOrNull { it.key == key } ?: fallback.getAyah(key)

    override suspend fun availablePages(): List<PageNumber> =
        (1..604).map(::PageNumber)

    suspend fun savePage(page: MushafPage) = withContext(Dispatchers.IO) {
        if (!pagesDirectory.exists()) pagesDirectory.mkdirs()
        pageFile(page.pageNumber).writeText(json.encodeToString(page))
        pageCache[page.pageNumber.value] = page
    }

    suspend fun cachedPageCount(): Int = withContext(Dispatchers.IO) {
        pagesDirectory.listFiles { f -> f.name.startsWith("page_") && f.name.endsWith(".json") }
            ?.size ?: 0
    }

    private suspend fun readLocalPage(page: PageNumber): MushafPage? = withContext(Dispatchers.IO) {
        val file = pageFile(page)
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<MushafPage>(file.readText()) }.getOrNull()
    }

    private fun pageFile(page: PageNumber): File =
        File(pagesDirectory, "page_${page.value.toString().padStart(3, '0')}.json")
}

fun interface QuranPageFetcher {
    suspend fun fetchPage(page: PageNumber): MushafPage?
}
