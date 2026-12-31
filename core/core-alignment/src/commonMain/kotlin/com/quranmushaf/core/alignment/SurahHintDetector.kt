package com.quranmushaf.core.alignment

import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.text.ArabicNormalizer

/**
 * Extracts a Surah hint from an audio filename or ID3 metadata (title/album),
 * supporting Arabic names (with/without "سورة" or "ال"), common English transliterations,
 * and standard 3-digit / prefixed Surah numbers (e.g. "002.mp3", "018_AlKahf.mp3", "surah_36.m4a").
 *
 * The hint speeds up initial recitation lock (to ~2 seconds) while still allowing
 * the acoustic tracker to relocate automatically if the reciter reads a different Surah.
 */
object SurahHintDetector {

    private val arabicAliases: Map<String, Int> = mapOf(
        "ياسين" to 36,
        "تبارك" to 67,
        "الملائكه" to 35,
        "بني اسرائيل" to 17,
        "الانشراح" to 94,
        "الدهر" to 76,
        "عم" to 78,
        "صاد" to 38,
        "قاف" to 50,
        "اللهب" to 111,
        "تبت" to 111,
        "براءه" to 9,
        "القتال" to 47,
        "الحميم" to 41,
    )

    private val latinNames: List<Pair<String, Int>> = listOf(
        "fatiha" to 1, "fatihah" to 1, "baqara" to 2, "baqarah" to 2,
        "imran" to 3, "nisaa" to 4, "nisa" to 4, "maida" to 5, "maidah" to 5,
        "anam" to 6, "anaam" to 6, "araf" to 7, "aaraf" to 7,
        "anfal" to 8, "tawba" to 9, "tawbah" to 9, "tauba" to 9, "taubah" to 9,
        "yunus" to 10, "younus" to 10, "hud" to 11, "hood" to 11,
        "yusuf" to 12, "yousuf" to 12, "raad" to 13, "rad" to 13,
        "ibrahim" to 14, "ebrahim" to 14, "hijr" to 15, "nahl" to 16,
        "isra" to 17, "israa" to 17, "kahf" to 18, "maryam" to 19, "mariam" to 19,
        "taha" to 20, "anbiya" to 21, "anbiyaa" to 21, "hajj" to 22,
        "muminun" to 23, "muminoon" to 23, "momenoon" to 23, "noor" to 24, "nur" to 24,
        "furqan" to 25, "shuara" to 26, "naml" to 27, "qasas" to 28,
        "ankabut" to 29, "ankaboot" to 29, "room" to 30, "rum" to 30,
        "luqman" to 31, "loqman" to 31, "sajda" to 32, "sajdah" to 32,
        "ahzab" to 33, "saba" to 34, "fatir" to 35, "fater" to 35,
        "yasin" to 36, "yaseen" to 36, "saffat" to 37, "saaffat" to 37,
        "zumar" to 39, "ghafir" to 40, "ghafer" to 40, "fussilat" to 41, "fusilat" to 41,
        "shura" to 42, "shoora" to 42, "zukhruf" to 43, "dukhan" to 44, "dokhan" to 44,
        "jathiya" to 45, "jathiyah" to 45, "ahqaf" to 46, "muhammad" to 47, "mohammed" to 47,
        "fath" to 48, "hujurat" to 49, "hojorat" to 49, "dhariyat" to 51, "zariyat" to 51,
        "toor" to 52, "tur" to 52, "najm" to 53, "qamar" to 54,
        "rahman" to 55, "waqia" to 56, "waqiah" to 56, "waqea" to 56, "hadid" to 57, "hadeed" to 57,
        "mujadila" to 58, "mujadala" to 58, "hashr" to 59, "mumtahina" to 60, "mumtahanah" to 60,
        "saff" to 61, "jumua" to 62, "jumuah" to 62, "juma" to 62, "munafiqun" to 63, "munafiqoon" to 63,
        "taghabun" to 64, "talaq" to 65, "tahrim" to 66, "tahreem" to 66,
        "mulk" to 67, "molk" to 67, "qalam" to 68, "haqqa" to 69, "haqqah" to 69,
        "maarij" to 70, "nuh" to 71, "nooh" to 71, "jinn" to 72, "ginn" to 72,
        "muzzammil" to 73, "muzammil" to 73, "muddaththir" to 74, "muddathir" to 74, "mudathir" to 74,
        "qiyama" to 75, "qiyamah" to 75, "insan" to 76, "mursalat" to 77,
        "naba" to 78, "nabaa" to 78, "naziat" to 79, "abasa" to 80,
        "takwir" to 81, "takweer" to 81, "infitar" to 82, "mutaffifin" to 83, "mutaffifeen" to 83,
        "inshiqaq" to 84, "burooj" to 85, "buruj" to 85, "tariq" to 86, "tareq" to 86,
        "alaa" to 87, "ghashiya" to 88, "ghashiyah" to 88, "fajr" to 89, "balad" to 90,
        "shams" to 91, "layl" to 92, "lail" to 92, "duha" to 93, "doha" to 93,
        "sharh" to 94, "inshirah" to 94, "teen" to 95, "tin" to 95, "alaq" to 96,
        "qadr" to 97, "bayyina" to 98, "bayyinah" to 98, "zalzala" to 99, "zalzalah" to 99,
        "adiyat" to 100, "qaria" to 101, "qariah" to 101, "takathur" to 102,
        "asr" to 103, "humaza" to 104, "humazah" to 104, "feel" to 105, "fil" to 105,
        "quraish" to 106, "quraysh" to 106, "maun" to 107, "maoon" to 107,
        "kawthar" to 108, "kauthar" to 108, "kafirun" to 109, "kafiroon" to 109,
        "nasr" to 110, "masad" to 111, "lahab" to 111, "ikhlas" to 112, "ekhlas" to 112,
        "falaq" to 113, "naas" to 114, "nas" to 114,
    ).sortedByDescending { it.first.length }

    private val normalizedArabicSurahs: List<Pair<String, Int>> by lazy {
        val entries = mutableListOf<Pair<String, Int>>()
        for (info in SurahCatalog.all) {
            val norm = ArabicNormalizer.normalize(info.arabicName)
            if (norm.length >= 2) {
                entries += norm to info.number.value
                if (norm.startsWith("ال") && norm.length >= 4) {
                    entries += norm.removePrefix("ال") to info.number.value
                }
            }
        }
        for ((alias, num) in arabicAliases) {
            entries += ArabicNormalizer.normalize(alias) to num
        }
        entries.sortedByDescending { it.first.length }
    }

    private val explicitLatinSurahRegex = Regex(
        """(?i)(?:surah?|sora)[\s_\-\.]*0*(\d{1,3})\b""",
    )
    private val explicitArabicSurahRegex = Regex(
        """(?:سوره|سورة)[\s_\-\.]*0*(\d{1,3})\b""",
    )
    private val leadingThreeDigitRegex = Regex("""^\s*(\d{3})(?:[\s_\-\.]|$)""")
    private val leadingSurahNumberRegex = Regex("""^\s*0*(\d{1,3})[\s_\-\.]+[^\d]""")

    fun detectSurahHint(vararg rawCandidates: String?): SurahNumber? {
        val cleaned = rawCandidates
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .map { stripExtension(it) }
        if (cleaned.isEmpty()) return null

        // 1. Arabic Surah name match (highest confidence)
        for (candidate in cleaned) {
            matchArabicSurah(candidate)?.let { return SurahNumber(it) }
        }

        // 2. Latin / English transliterated Surah name match
        for (candidate in cleaned) {
            matchLatinSurah(candidate)?.let { return SurahNumber(it) }
        }

        // 3. Explicit "surah_018" / "سورة 18" or leading "002.mp3" / "018_reciter"
        for (candidate in cleaned) {
            matchSurahNumber(candidate)?.let { return SurahNumber(it) }
        }

        return null
    }

    private fun stripExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && name.length - dot <= 5) name.substring(0, dot) else name
    }

    private fun matchArabicSurah(raw: String): Int? {
        val normalized = ArabicNormalizer.normalize(raw)
        if (normalized.isEmpty()) return null
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }

        // Check single-letter surahs (ق، ص) only when preceded by "سوره"
        for (i in 0 until tokens.lastIndex) {
            if (tokens[i] == "سوره") {
                when (tokens[i + 1]) {
                    "ص" -> return 38
                    "ق" -> return 50
                    "يس" -> return 36
                    "طه" -> return 20
                }
            }
        }

        val padded = " $normalized "
        for ((name, surahNum) in normalizedArabicSurahs) {
            if (name.length <= 2) {
                // Avoid accidental 2-char substring matches unless exact token
                if (tokens.any { it == name }) return surahNum
            } else if (padded.contains(" $name ") || padded.contains(" ال$name ")) {
                return surahNum
            }
        }
        return null
    }

    private fun matchLatinSurah(raw: String): Int? {
        val lower = raw.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
        if (lower.isEmpty()) return null
        val compact = lower.replace(" ", "")
        val tokens = lower.split(' ').filter { it.isNotEmpty() }

        for ((name, surahNum) in latinNames) {
            if (name.length <= 3) {
                if (tokens.any { it == name || it == "al$name" || it == "ar$name" || it == "as$name" }) {
                    return surahNum
                }
            } else if (
                tokens.any { it == name || it == "al$name" || it == "ar$name" || it == "as$name" || it == "ash$name" || it == "at$name" || it == "an$name" } ||
                compact.contains(name)
            ) {
                return surahNum
            }
        }
        return null
    }

    private fun matchSurahNumber(raw: String): Int? {
        explicitLatinSurahRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 1..114 }
            ?.let { return it }

        val normalized = ArabicNormalizer.normalize(raw)
        explicitArabicSurahRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 1..114 }
            ?.let { return it }

        leadingThreeDigitRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 1..114 }
            ?.let { return it }

        leadingSurahNumberRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 1..114 }
            ?.let { return it }

        // Pure number filename like "002" or "36"
        raw.trim().toIntOrNull()?.takeIf { it in 1..114 }?.let { return it }

        return null
    }
}
