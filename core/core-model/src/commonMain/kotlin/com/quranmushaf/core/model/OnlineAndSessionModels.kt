package com.quranmushaf.core.model

import kotlinx.serialization.Serializable

@Serializable
data class MushafUserPreferences(
    val darkReadingMode: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoScrollEnabled: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val mujawwadModeEnabled: Boolean = false,
)

@Serializable
data class SavedRecitationSession(
    val trackId: String,
    val displayName: String,
    val sourcePath: String,
    val fileHash: String,
    val positionMs: Long = 0L,
    val pageNumber: Int = 1,
    val surahNumber: Int? = null,
    val ayahNumber: Int? = null,
    val isOnline: Boolean = false,
    val onlineReciterId: String? = null,
)

@Serializable
data class PersistedAppState(
    val preferences: MushafUserPreferences = MushafUserPreferences(),
    val lastPageNumber: Int = 1,
    val lastSession: SavedRecitationSession? = null,
)

enum class OnlineAudioProvider {
    QURAN_COM_TIMED,
    MP3_QURAN,
}

data class OnlineReciter(
    val id: String,
    val arabicName: String,
    val styleLabel: String,
    val provider: OnlineAudioProvider,
    val quranComReciterId: Int? = null,
    val mp3QuranServerUrl: String? = null,
    val availableSurahs: Set<Int> = (1..114).toSet(),
)

data class OnlineSurahStream(
    val track: AudioTrack,
    val precomputedAlignment: AlignmentResult?,
    val startPage: PageNumber,
)
