package com.quranmushaf.feature.mushaf

import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.AnalysisState
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.PlaybackSnapshot

data class OfflineDownloadsState(
    val cachedMushafPages: Int = 0,
    val totalMushafPages: Int = 604,
    val isDownloadingMushaf: Boolean = false,
    val mushafError: String? = null,
    val isWhisperModelReady: Boolean = false,
    val isDownloadingWhisper: Boolean = false,
    val whisperProgress: Float = 0f,
    val whisperCurrentFile: String? = null,
    val whisperError: String? = null,
) {
    val isFullMushafCached: Boolean
        get() = cachedMushafPages >= totalMushafPages

    val mushafProgress: Float
        get() = (cachedMushafPages.toFloat() / totalMushafPages.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
}

data class MushafUiState(
    val currentPageNumber: PageNumber = PageNumber(1),
    val loadedPages: Map<Int, MushafPage> = emptyMap(),
    val activeTrack: AudioTrack? = null,
    val analysisState: AnalysisState = AnalysisState.Idle,
    val playback: PlaybackSnapshot = PlaybackSnapshot(),
    val activeTarget: ActiveRecitationTarget? = null,
    val darkReadingMode: Boolean = false,
    val offlineDownloads: OfflineDownloadsState = OfflineDownloadsState(),
) {
    val currentPage: MushafPage?
        get() = loadedPages[currentPageNumber.value]
}

sealed interface MushafIntent {
    data class OpenAudioTrack(val track: AudioTrack) : MushafIntent
    data class GoToPage(val page: PageNumber) : MushafIntent
    data object TogglePlayPause : MushafIntent
    data class SeekTo(val position: Millis) : MushafIntent
    data object CyclePlaybackSpeed : MushafIntent
    data object ToggleRepeatAyah : MushafIntent
    data object ToggleDarkReadingMode : MushafIntent
    data object StartMushafDownload : MushafIntent
    data object CancelMushafDownload : MushafIntent
    data object StartWhisperDownload : MushafIntent
    data object CancelWhisperDownload : MushafIntent
}
