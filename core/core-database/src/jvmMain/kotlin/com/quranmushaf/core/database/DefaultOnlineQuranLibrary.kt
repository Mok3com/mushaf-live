package com.quranmushaf.core.database

import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.OnlineAudioProvider
import com.quranmushaf.core.model.OnlineReciter
import com.quranmushaf.core.model.OnlineSurahStream
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition
import com.quranmushaf.core.model.WordTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL

/**
 * Free online Quran audio library combining:
 * 1. Quran.com v4 (`chapter_recitations?segments=true`) — famous reciters with exact pre-computed
 *    word-by-word & ayah timestamps (instant playback + 100% accurate live highlighting!).
 * 2. MP3Quran.net v3 (`reciters?language=ar`) — hundreds of additional Hafs reciters with direct CDN MP3s.
 */
class DefaultOnlineQuranLibrary : OnlineQuranLibrary {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedReciters: List<OnlineReciter>? = null

    override val featuredReciters: List<OnlineReciter> = listOf(
        OnlineReciter("qc_7", "مشاري راشد العفاسي", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 7),
        OnlineReciter("qc_6", "محمود خليل الحصري", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 6),
        OnlineReciter("qc_9", "محمد صديق المنشاوي", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 9),
        OnlineReciter("qc_2", "عبدالباسط عبدالصمد", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 2),
        OnlineReciter("qc_1", "عبدالباسط عبدالصمد", "مجود • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 1),
        OnlineReciter("qc_3", "عبدالرحمن السديس", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 3),
        OnlineReciter("qc_10", "سعود الشريم", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 10),
        OnlineReciter("qc_4", "أبو بكر الشاطري", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 4),
        OnlineReciter("qc_5", "هاني الرفاعي", "مرتل • مزامنة كلمة بكلمة", OnlineAudioProvider.QURAN_COM_TIMED, quranComReciterId = 5),
    )

    override suspend fun fetchAllReciters(): List<OnlineReciter> = withContext(Dispatchers.IO) {
        cachedReciters?.let { return@withContext it }

        val mp3Reciters = runCatching { fetchMp3QuranReciters() }.getOrDefault(emptyList())
        val merged = featuredReciters + mp3Reciters
        if (mp3Reciters.isNotEmpty()) {
            cachedReciters = merged
        }
        merged
    }

    override suspend fun resolveSurahStream(
        reciter: OnlineReciter,
        surah: SurahNumber,
        allAyahs: List<AyahEntry>,
    ): OnlineSurahStream = withContext(Dispatchers.IO) {
        val surahInfo = SurahCatalog.get(surah)
        val displayTitle = "${SurahCatalog.nameWithPrefix(surah)} — ${reciter.arabicName}"
        val fileHash = FileHash("online_${reciter.id}_s${surah.value}")

        when (reciter.provider) {
            OnlineAudioProvider.QURAN_COM_TIMED -> {
                val reciterId = reciter.quranComReciterId ?: 7
                val url = "https://api.quran.com/api/v4/chapter_recitations/$reciterId/${surah.value}?segments=true"
                val raw = httpGet(url)
                val root = json.parseToJsonElement(raw).jsonObject
                val audioFile = root["audio_file"]?.jsonObject
                    ?: error("تعذّر العثور على ملف الصوت لهذه السورة")
                val audioUrl = audioFile["audio_url"]?.jsonPrimitive?.content
                    ?.let { if (it.startsWith("//")) "https:$it" else it }
                    ?: error("رابط الصوت غير متاح")

                val ayahByKey = allAyahs.associateBy { it.key }
                val timestampsArray = audioFile["timestamps"] as? JsonArray
                val alignedAyahs = parseQuranComTimestamps(
                    timestampsArray = timestampsArray,
                    ayahByKey = ayahByKey,
                    fallbackSurah = surah,
                )

                val totalMs = alignedAyahs.lastOrNull()?.end?.value ?: 0L
                val track = AudioTrack(
                    id = fileHash.value,
                    displayName = displayTitle,
                    sourcePath = audioUrl,
                    duration = Millis(totalMs),
                    fileHash = fileHash,
                )
                val alignment = AlignmentResult(
                    fileHash = fileHash,
                    detectedSurah = surah,
                    ayahs = alignedAyahs,
                )
                OnlineSurahStream(
                    track = track,
                    precomputedAlignment = alignment,
                    startPage = alignedAyahs.firstOrNull()?.page ?: surahInfo.startPage,
                )
            }

            OnlineAudioProvider.MP3_QURAN -> {
                val server = reciter.mp3QuranServerUrl?.trimEnd('/')
                    ?: error("رابط خادم القارئ غير متاح")
                val padded = surah.value.toString().padStart(3, '0')
                val audioUrl = "$server/$padded.mp3"
                val track = AudioTrack(
                    id = fileHash.value,
                    displayName = displayTitle,
                    sourcePath = audioUrl,
                    duration = Millis(0L),
                    fileHash = fileHash,
                )
                OnlineSurahStream(
                    track = track,
                    precomputedAlignment = null,
                    startPage = surahInfo.startPage,
                )
            }
        }
    }

    private fun fetchMp3QuranReciters(): List<OnlineReciter> {
        val raw = httpGet("https://www.mp3quran.net/api/v3/reciters?language=ar")
        val root = json.parseToJsonElement(raw).jsonObject
        val arr = root["reciters"]?.jsonArray ?: return emptyList()
        val result = ArrayList<OnlineReciter>(arr.size)

        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val reciterId = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val moshafs = obj["moshaf"]?.jsonArray ?: continue
            // Prefer complete Hafs (rewaya_id == 1) with most surahs
            val bestMoshaf = moshafs
                .mapNotNull { it as? JsonObject }
                .filter { (it["surah_total"]?.jsonPrimitive?.intOrNull ?: 0) >= 20 }
                .sortedWith(
                    compareByDescending<JsonObject> {
                        if (it["rewaya_id"]?.jsonPrimitive?.intOrNull == 1) 1 else 0
                    }.thenByDescending {
                        it["surah_total"]?.jsonPrimitive?.intOrNull ?: 0
                    },
                )
                .firstOrNull() ?: continue

            val server = bestMoshaf["server"]?.jsonPrimitive?.content?.trim()?.takeIf { it.startsWith("http") }
                ?: continue
            val moshafName = bestMoshaf["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            val surahListRaw = bestMoshaf["surah_list"]?.jsonPrimitive?.content.orEmpty()
            val surahSet = surahListRaw.split(',')
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..114 }
                .toSet()
                .ifEmpty { (1..114).toSet() }

            result += OnlineReciter(
                id = "mp3q_$reciterId",
                arabicName = name,
                styleLabel = if (moshafName.isNotEmpty()) moshafName else "مصحف صوتي",
                provider = OnlineAudioProvider.MP3_QURAN,
                mp3QuranServerUrl = server,
                availableSurahs = surahSet,
            )
        }
        return result
    }

    private fun parseQuranComTimestamps(
        timestampsArray: JsonArray?,
        ayahByKey: Map<AyahKey, AyahEntry>,
        fallbackSurah: SurahNumber,
    ): List<AyahTimestamp> {
        if (timestampsArray == null) return emptyList()
        val result = ArrayList<AyahTimestamp>(timestampsArray.size)
        for (el in timestampsArray) {
            val obj = el as? JsonObject ?: continue
            val verseKeyStr = obj["verse_key"]?.jsonPrimitive?.content ?: continue
            val parts = verseKeyStr.split(':')
            if (parts.size != 2) continue
            val s = parts[0].toIntOrNull() ?: continue
            val a = parts[1].toIntOrNull() ?: continue
            if (s !in 1..114 || a < 1) continue

            val fromMs = obj["timestamp_from"]?.jsonPrimitive?.longOrNull ?: continue
            val toMs = obj["timestamp_to"]?.jsonPrimitive?.longOrNull ?: (fromMs + 1000L)
            val key = AyahKey(SurahNumber(s), AyahNumber(a))
            val page = ayahByKey[key]?.page ?: SurahCatalog.get(fallbackSurah).startPage

            val wordTimestamps = mutableListOf<WordTimestamp>()
            val segments = obj["segments"] as? JsonArray
            if (segments != null) {
                for (segEl in segments) {
                    val seg = segEl as? JsonArray ?: continue
                    if (seg.size < 3) continue
                    val wordPos = seg[0].jsonPrimitive.intOrNull ?: continue
                    val wStart = seg[1].jsonPrimitive.longOrNull ?: continue
                    val wEnd = seg[2].jsonPrimitive.longOrNull ?: continue
                    if (wordPos < 1) continue
                    wordTimestamps += WordTimestamp(
                        wordKey = WordKey(key.surah, key.ayah, WordPosition(wordPos)),
                        page = page,
                        start = Millis(wStart.coerceAtLeast(0L)),
                        end = Millis(wEnd.coerceAtLeast(wStart + 50L)),
                    )
                }
            }

            result += AyahTimestamp(
                ayahKey = key,
                page = page,
                start = Millis(fromMs.coerceAtLeast(0L)),
                end = Millis(toMs.coerceAtLeast(fromMs + 100L)),
                words = wordTimestamps,
                confidence = 1.0f,
            )
        }
        return result
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MushafLive/2.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("فشل الاتصال بالمكتبة الأونلاين (HTTP $code)")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
