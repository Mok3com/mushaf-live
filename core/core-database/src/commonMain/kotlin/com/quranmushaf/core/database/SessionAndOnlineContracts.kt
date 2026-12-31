package com.quranmushaf.core.database

import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.OnlineReciter
import com.quranmushaf.core.model.OnlineSurahStream
import com.quranmushaf.core.model.PersistedAppState
import com.quranmushaf.core.model.SurahNumber

interface AppStateStore {
    suspend fun load(): PersistedAppState
    suspend fun save(state: PersistedAppState)
}

interface OnlineQuranLibrary {
    val featuredReciters: List<OnlineReciter>
    suspend fun fetchAllReciters(): List<OnlineReciter>
    suspend fun resolveSurahStream(
        reciter: OnlineReciter,
        surah: SurahNumber,
        allAyahs: List<AyahEntry>,
    ): OnlineSurahStream
}
