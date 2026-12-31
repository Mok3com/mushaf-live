package com.quranmushaf.core.database

import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.LineNumber
import com.quranmushaf.core.model.MushafLine
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.MushafWord
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches verified Madani Mushaf word-by-word Tajweed pages from Quran.com public API v4
 * so users can cache any or all 604 pages locally for permanent offline reading & alignment.
 */
class QuranApiPageDownloader : QuranPageFetcher {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchPage(page: PageNumber): MushafPage? = withContext(Dispatchers.IO) {
        val endpoint =
            "https://api.quran.com/api/v4/verses/by_page/${page.value}" +
                "?words=true&per_page=50&word_fields=text_uthmani,line_number,page_number&fields=text_uthmani_tajweed,juz_number,chapter_id"
        try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val dto = json.decodeFromString<QuranApiPageResponse>(body)
            mapDtoToMushafPage(page, dto)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadAllPages(
        repository: QulJsonQuranRepository,
        onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> },
    ) {
        for (pageNum in 1..604) {
            val page = PageNumber(pageNum)
            if (repository.getPage(page) == null) {
                fetchPage(page)?.let { repository.savePage(it) }
            }
            onProgress(pageNum, 604)
        }
    }

    internal fun mapDtoToMushafPage(page: PageNumber, dto: QuranApiPageResponse): MushafPage? {
        val firstVerse = dto.verses.firstOrNull() ?: return null
        val surahNum = SurahNumber(firstVerse.chapterId ?: firstVerse.verseKey.substringBefore(':').toInt())
        val linesMap = sortedMapOf<Int, MutableList<MushafWord>>()

        for (verse in dto.verses) {
            val parts = verse.verseKey.split(':')
            val vSurah = SurahNumber(parts[0].toInt())
            val vAyah = AyahNumber(parts[1].toInt())
            val tajweedTokens = splitTajweedVerseIntoWords(verse.textUthmaniTajweed.orEmpty())

            var wordIdx = 0
            for (w in verse.words) {
                val isEnd = w.charTypeName == "end"
                val lineNum = (w.lineNumber ?: 1).coerceIn(1, 15)
                val uthmani = w.textUthmani ?: w.text.orEmpty()
                val tajweed = if (isEnd) {
                    "﴿$uthmani﴾"
                } else {
                    tajweedTokens.getOrElse(wordIdx) { uthmani }.also { wordIdx++ }
                }

                linesMap.getOrPut(lineNum) { mutableListOf() }.add(
                    MushafWord(
                        key = WordKey(vSurah, vAyah, WordPosition(w.position.coerceAtLeast(1))),
                        page = page,
                        line = LineNumber(lineNum),
                        uthmaniText = if (isEnd) "﴿$uthmani﴾" else uthmani,
                        tajweedMarkup = tajweed,
                        isAyahEndMarker = isEnd,
                    ),
                )
            }
        }

        val lines = linesMap.map { (lineNum, words) ->
            MushafLine(
                lineNumber = LineNumber(lineNum),
                words = words,
                isCentered = page.value <= 2 || words.size <= 4,
            )
        }

        return MushafPage(
            pageNumber = page,
            surahNumber = surahNum,
            surahArabicName = SurahCatalog.nameWithPrefix(surahNum),
            juzNumber = firstVerse.juzNumber.coerceIn(1, 30),
            lines = lines,
        )
    }

    /**
     * Splits an ayah's Tajweed HTML string into per-word balanced Tajweed markup.
     * Crucially handles cross-word Tajweed rules (such as Idgham in `هُدً<tajweed class=idgham_wo_ghunnah>ى لِّ</tajweed>لْمُتَّقِينَ`)
     * by closing any open `<tajweed>` tag at the word boundary and reopening it on the next word.
     */
    internal fun splitTajweedVerseIntoWords(tajweedHtml: String): List<String> {
        if (tajweedHtml.isBlank()) return emptyList()
        val cleaned = tajweedHtml
            .replace(Regex("<span[^>]*>.*?</span>", RegexOption.DOT_MATCHES_ALL), "")
            .trim()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        val openTagStack = ArrayDeque<String>()

        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            if (ch == '<') {
                val closeIdx = cleaned.indexOf('>', i)
                if (closeIdx < 0) break
                val fullTag = cleaned.substring(i, closeIdx + 1)
                current.append(fullTag)
                if (fullTag.startsWith("</")) {
                    if (openTagStack.isNotEmpty()) openTagStack.removeLast()
                } else if (!fullTag.endsWith("/>")) {
                    openTagStack.addLast(fullTag)
                }
                i = closeIdx + 1
            } else if (ch.isWhitespace()) {
                if (current.isNotEmpty()) {
                    // Close any tags that span across this word boundary
                    repeat(openTagStack.size) { current.append("</tajweed>") }
                    result += current.toString()
                    current.clear()
                    // Reopen them for the next word
                    for (tag in openTagStack) current.append(tag)
                }
                while (i < cleaned.length && cleaned[i].isWhitespace()) i++
            } else {
                current.append(ch)
                i++
            }
        }
        if (current.isNotEmpty()) {
            val visibleOnly = current.toString().replace(Regex("<[^>]*>"), "")
            if (visibleOnly.isNotBlank()) {
                repeat(openTagStack.size) { current.append("</tajweed>") }
                result += current.toString()
            }
        }
        return result
    }
}

@Serializable
internal data class QuranApiPageResponse(
    val verses: List<QuranApiVerseDto> = emptyList(),
)

@Serializable
internal data class QuranApiVerseDto(
    @SerialName("verse_key") val verseKey: String,
    @SerialName("chapter_id") val chapterId: Int? = null,
    @SerialName("juz_number") val juzNumber: Int = 1,
    @SerialName("text_uthmani_tajweed") val textUthmaniTajweed: String? = null,
    val words: List<QuranApiWordDto> = emptyList(),
)

@Serializable
internal data class QuranApiWordDto(
    val position: Int = 1,
    @SerialName("char_type_name") val charTypeName: String = "word",
    @SerialName("text_uthmani") val textUthmani: String? = null,
    val text: String? = null,
    @SerialName("line_number") val lineNumber: Int? = null,
)
