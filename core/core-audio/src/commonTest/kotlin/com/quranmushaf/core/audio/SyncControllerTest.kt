package com.quranmushaf.core.audio

import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition
import com.quranmushaf.core.model.WordTimestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SyncControllerTest {

    @Test
    fun resolvesExactAyahAndWordForPlaybackTimestamp() {
        val surah = SurahNumber(1)
        val ayah = AyahNumber(1)
        val page = PageNumber(1)
        val alignment = AlignmentResult(
            fileHash = FileHash("hash1"),
            detectedSurah = surah,
            ayahs = listOf(
                AyahTimestamp(
                    ayahKey = AyahKey(surah, ayah),
                    page = page,
                    start = Millis(1_000),
                    end = Millis(4_000),
                    confidence = 0.98f,
                    words = listOf(
                        WordTimestamp(WordKey(surah, ayah, WordPosition(1)), page, Millis(1_000), Millis(1_900)),
                        WordTimestamp(WordKey(surah, ayah, WordPosition(2)), page, Millis(2_000), Millis(4_000)),
                    ),
                ),
            ),
        )

        assertNull(SyncController.resolveTarget(Millis(500), alignment))

        val target = SyncController.resolveTarget(Millis(2_500), alignment)
        assertNotNull(target)
        assertEquals(page, target.page)
        assertEquals(AyahKey(surah, ayah), target.ayahKey)
        assertEquals(WordKey(surah, ayah, WordPosition(2)), target.wordKey)
    }
}
