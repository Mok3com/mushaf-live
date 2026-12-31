package com.quranmushaf.core.audio

import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.Millis

/**
 * Resolves the active Mushaf page, ayah, and word for any playback timestamp
 * in O(log N) time using binary search over sorted alignment timestamps.
 */
object SyncController {

    fun resolveTarget(
        position: Millis,
        alignment: AlignmentResult,
    ): ActiveRecitationTarget? {
        val ayahs = alignment.ayahs
        if (ayahs.isEmpty()) return null

        val ayah = findContainingAyah(ayahs, position) ?: return null
        val activeWord = ayah.words.firstOrNull { it.contains(position) }
            ?: ayah.words.lastOrNull { it.start <= position }

        return ActiveRecitationTarget(
            page = activeWord?.page ?: ayah.page,
            ayahKey = ayah.ayahKey,
            wordKey = activeWord?.wordKey,
        )
    }

    private fun findContainingAyah(
        ayahs: List<com.quranmushaf.core.model.AyahTimestamp>,
        position: Millis,
    ): com.quranmushaf.core.model.AyahTimestamp? {
        var low = 0
        var high = ayahs.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val item = ayahs[mid]
            when {
                position < item.start -> high = mid - 1
                position > item.end -> low = mid + 1
                else -> return item
            }
        }
        return null
    }
}
