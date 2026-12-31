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
 * with a strict word-for-word integrity invariant so NO word or letter of the Holy Quran
 * can ever be dropped, shifted, or altered.
 */
class QuranApiPageDownloader : QuranPageFetcher {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchPage(page: PageNumber): MushafPage? = withContext(Dispatchers.IO) {
        try {
            val allVerses = mutableListOf<QuranApiVerseDto>()
            var apiPage = 1
            var totalPages = 1

            while (apiPage <= totalPages) {
                val endpoint =
                    "https://api.quran.com/api/v4/verses/by_page/${page.value}" +
                        "?words=true&per_page=50&page=$apiPage&word_fields=text_uthmani,line_number,page_number&fields=text_uthmani_tajweed,juz_number,chapter_id"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "MushafLive/2.0")
                }
                val dto = try {
                    if (conn.responseCode !in 200..299) return@withContext null
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    json.decodeFromString<QuranApiPageResponse>(body)
                } finally {
                    conn.disconnect()
                }
                allVerses += dto.verses
                totalPages = dto.pagination?.totalPages ?: 1
                apiPage++
            }

            mapDtoToMushafPage(page, QuranApiPageResponse(verses = allVerses))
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
            val nonEndWords = verse.words.filter { it.charTypeName != "end" }
            val rawTajweedTokens = splitTajweedVerseIntoWords(verse.textUthmaniTajweed.orEmpty())

            // STRICT INTEGRITY INVARIANT:
            // Only apply per-word Tajweed markup if the token count matches the verbatim API word list
            // AND every single word's visible letters match. Otherwise fall back to verbatim `textUthmani`
            // so a word can NEVER be dropped, shifted, or altered.
            val verifiedTajweedTokens = if (isExactWordMatch(nonEndWords, rawTajweedTokens)) {
                rawTajweedTokens
            } else {
                null
            }

            var wordIdx = 0
            for (w in verse.words) {
                val isEnd = w.charTypeName == "end"
                val lineNum = (w.lineNumber ?: 1).coerceIn(1, 15)
                val uthmani = (w.textUthmani ?: w.text.orEmpty()).trim()
                if (uthmani.isEmpty()) continue

                val tajweed = if (isEnd) {
                    "﴿$uthmani﴾"
                } else {
                    val token = verifiedTajweedTokens?.getOrNull(wordIdx) ?: uthmani
                    wordIdx++
                    token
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
     * Handles:
     * 1. Cross-word Tajweed rules (closing open tags at word boundary and reopening on next word).
     * 2. Standalone Rub el Hizb `۞` merged onto the following word, and standalone Sajdah `۩` /
     *    Waqf marks (`ۖ ۗ ۘ ۙ ۚ ۛ ۜ ۝`) merged onto the preceding word — matching Quran.com's `words[]` array.
     */
    internal fun splitTajweedVerseIntoWords(tajweedHtml: String): List<String> {
        if (tajweedHtml.isBlank()) return emptyList()
        val cleaned = tajweedHtml
            .replace(Regex("<span[^>]*>.*?</span>", RegexOption.DOT_MATCHES_ALL), "")
            .trim()
        val rawTokens = mutableListOf<String>()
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
                    repeat(openTagStack.size) { current.append("</tajweed>") }
                    rawTokens += current.toString()
                    current.clear()
                    for (tag in openTagStack) current.append(tag)
                }
                while (i < cleaned.length && cleaned[i].isWhitespace()) i++
            } else {
                current.append(ch)
                i++
            }
        }
        if (current.isNotEmpty()) {
            val visibleOnly = stripHtmlTags(current.toString())
            if (visibleOnly.isNotBlank()) {
                repeat(openTagStack.size) { current.append("</tajweed>") }
                rawTokens += current.toString()
            }
        }

        // Merge standalone Rub el Hizb (۞) into next word and standalone waqf/sajdah marks into previous word
        val merged = mutableListOf<String>()
        var pendingPrefix = ""
        for (tok in rawTokens) {
            val visible = stripHtmlTags(tok).trim()
            if (visible.isNotEmpty() && visible.all { it in LEADING_MARKS }) {
                pendingPrefix += "$visible "
            } else if (visible.isNotEmpty() && visible.all { it in TRAILING_MARKS }) {
                if (merged.isNotEmpty()) {
                    merged[merged.lastIndex] = "${merged.last()} $visible"
                } else {
                    pendingPrefix += "$visible "
                }
            } else {
                merged += pendingPrefix + tok
                pendingPrefix = ""
            }
        }
        if (pendingPrefix.isNotEmpty() && merged.isNotEmpty()) {
            merged[merged.lastIndex] = "${merged.last()} ${pendingPrefix.trim()}"
        }
        return merged
    }

    private fun isExactWordMatch(
        apiWords: List<QuranApiWordDto>,
        tajweedTokens: List<String>,
    ): Boolean {
        if (apiWords.isEmpty() || apiWords.size != tajweedTokens.size) return false
        for (i in apiWords.indices) {
            val expected = extractArabicBaseLetters(apiWords[i].textUthmani ?: apiWords[i].text.orEmpty())
            val actual = extractArabicBaseLetters(stripHtmlTags(tajweedTokens[i]))
            if (expected.isEmpty() || expected != actual) return false
        }
        return true
    }

    private fun stripHtmlTags(input: String): String =
        HTML_TAG_REGEX.replace(input, "")

    private fun extractArabicBaseLetters(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            // Keep core Arabic letters (ا-ي + ء + ى + ة + أ إ آ ؤ ئ ٱ), ignore diacritics/tatweel/marks
            if (ch in '\u0621'..'\u063A' || ch in '\u0641'..'\u064A' || ch == '\u0671') {
                sb.append(if (ch == '\u0671') '\u0627' else ch)
            }
        }
        return sb.toString()
    }

    private companion object {
        val HTML_TAG_REGEX = Regex("<[^>]*>")
        val LEADING_MARKS = setOf('\u06DE') // ۞ Rub el Hizb
        val TRAILING_MARKS = setOf(
            '\u06E9', // ۩ Sajdah
            '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC', '\u06DD',
        )
    }
}

@Serializable
internal data class QuranApiPageResponse(
    val verses: List<QuranApiVerseDto> = emptyList(),
    val pagination: QuranApiPaginationDto? = null,
)

@Serializable
internal data class QuranApiPaginationDto(
    @SerialName("total_pages") val totalPages: Int = 1,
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
