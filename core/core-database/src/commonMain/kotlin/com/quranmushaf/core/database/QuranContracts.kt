package com.quranmushaf.core.database

import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AyahEntry
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.PageNumber

interface QuranRepository {
    suspend fun getPage(page: PageNumber): MushafPage?
    suspend fun getAllAyahs(): List<AyahEntry>
    suspend fun getAyah(key: AyahKey): AyahEntry?
    suspend fun availablePages(): List<PageNumber>
}

interface AlignmentCacheStore {
    suspend fun get(fileHash: FileHash): AlignmentResult?
    suspend fun put(result: AlignmentResult)
}
