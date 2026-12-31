package com.quranmushaf.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AyahKey(
    val surah: SurahNumber,
    val ayah: AyahNumber,
) {
    val label: String get() = "${surah.value}:${ayah.value}"
}

@Serializable
data class WordKey(
    val surah: SurahNumber,
    val ayah: AyahNumber,
    val position: WordPosition,
) {
    val ayahKey: AyahKey get() = AyahKey(surah, ayah)
}

@Serializable
enum class TajweedRule {
    PLAIN,
    GHUNNAH,
    IKHFA,
    IDGHAM_WITH_GHUNNAH,
    IDGHAM_WITHOUT_GHUNNAH,
    IQLAB,
    QALQALAH,
    MADD_NORMAL,
    MADD_PERMISSIBLE,
    MADD_OBLIGATORY,
    SILENT,
}

@Serializable
data class TajweedSegment(
    val text: String,
    val rule: TajweedRule,
)

@Serializable
data class MushafWord(
    val key: WordKey,
    val page: PageNumber,
    val line: LineNumber,
    val uthmaniText: String,
    val tajweedMarkup: String,
    val isAyahEndMarker: Boolean = false,
)

@Serializable
data class MushafLine(
    val lineNumber: LineNumber,
    val words: List<MushafWord>,
    val isCentered: Boolean = false,
)

@Serializable
data class MushafPage(
    val pageNumber: PageNumber,
    val surahNumber: SurahNumber,
    val surahArabicName: String,
    val juzNumber: Int,
    val lines: List<MushafLine>,
)

@Serializable
data class AyahEntry(
    val key: AyahKey,
    val page: PageNumber,
    val uthmaniText: String,
    val words: List<MushafWord>,
)
