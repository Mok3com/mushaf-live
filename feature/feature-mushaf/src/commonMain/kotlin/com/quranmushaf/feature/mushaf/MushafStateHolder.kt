package com.quranmushaf.feature.mushaf

import com.quranmushaf.core.alignment.OfflineAssetsManager
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.audio.QuranAudioPlayer
import com.quranmushaf.core.audio.SyncController
import com.quranmushaf.core.database.QuranRepository
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AnalysisState
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.PlaybackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Shared screen state holder for Android and Windows.
 * Handles 604-page Mushaf loading, live ayah/word sync, real single-ayah repeat loops,
 * and cancellable offline asset downloads (Mushaf pages + Whisper Quran model).
 */
class MushafStateHolder(
    private val quranRepository: QuranRepository,
    private val analyzer: RecitationAnalyzer,
    private val audioPlayer: QuranAudioPlayer,
    private val scope: CoroutineScope,
    private val offlineAssetsManager: OfflineAssetsManager? = null,
) {
    private val _uiState = MutableStateFlow(MushafUiState())
    val uiState: StateFlow<MushafUiState> = _uiState.asStateFlow()

    private var currentAlignment: AlignmentResult? = null
    private var lockedRepeatAyah: AyahTimestamp? = null
    private var analysisJob: Job? = null
    private var mushafDownloadJob: Job? = null
    private var whisperDownloadJob: Job? = null

    fun start() {
        loadPage(PageNumber(1))
        refreshOfflineStatus()

        scope.launch {
            audioPlayer.playbackState.collect { snapshot ->
                val alignment = currentAlignment
                if (handleAyahRepeatIfNeeded(snapshot.status, snapshot.repeatCurrentAyah, snapshot.position.value)) {
                    return@collect
                }

                val target = alignment?.let { SyncController.resolveTarget(snapshot.position, it) }
                if (snapshot.repeatCurrentAyah && target != null) {
                    if (lockedRepeatAyah == null) {
                        lockedRepeatAyah = alignment.ayahs.firstOrNull { it.ayahKey == target.ayahKey }
                    }
                } else if (!snapshot.repeatCurrentAyah) {
                    lockedRepeatAyah = null
                }

                val activePage = target?.page
                if (activePage != null && activePage != _uiState.value.currentPageNumber) {
                    val syncedPage = _uiState.value.loadedPages[activePage.value]
                        ?: quranRepository.getPage(activePage)
                    _uiState.update { state ->
                        val updatedPages = if (syncedPage != null) {
                            state.loadedPages + (activePage.value to syncedPage)
                        } else {
                            state.loadedPages
                        }
                        state.copy(
                            playback = snapshot,
                            activeTarget = target,
                            currentPageNumber = activePage,
                            loadedPages = updatedPages,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            playback = snapshot,
                            activeTarget = target,
                        )
                    }
                }
            }
        }
    }

    fun dispatch(intent: MushafIntent) {
        when (intent) {
            is MushafIntent.OpenAudioTrack -> openAndAnalyze(intent.track)
            is MushafIntent.GoToPage -> loadPage(intent.page)
            MushafIntent.TogglePlayPause -> togglePlayback()
            is MushafIntent.SeekTo -> {
                lockedRepeatAyah = null
                audioPlayer.seekTo(intent.position)
            }
            MushafIntent.CyclePlaybackSpeed -> cycleSpeed()
            MushafIntent.ToggleRepeatAyah -> toggleRepeat()
            MushafIntent.ToggleDarkReadingMode -> {
                _uiState.update { it.copy(darkReadingMode = !it.darkReadingMode) }
            }
            MushafIntent.StartMushafDownload -> startMushafDownload()
            MushafIntent.CancelMushafDownload -> cancelMushafDownload()
            MushafIntent.StartWhisperDownload -> startWhisperDownload()
            MushafIntent.CancelWhisperDownload -> cancelWhisperDownload()
        }
    }

    private fun refreshOfflineStatus() {
        val manager = offlineAssetsManager ?: return
        scope.launch {
            val cachedPages = manager.cachedMushafPagesCount()
            val modelReady = manager.isWhisperModelReady()
            _uiState.update { state ->
                state.copy(
                    offlineDownloads = state.offlineDownloads.copy(
                        cachedMushafPages = cachedPages,
                        isWhisperModelReady = modelReady,
                    ),
                )
            }
        }
    }

    private fun startMushafDownload() {
        val manager = offlineAssetsManager ?: return
        if (mushafDownloadJob?.isActive == true) return
        _uiState.update { state ->
            state.copy(
                offlineDownloads = state.offlineDownloads.copy(
                    isDownloadingMushaf = true,
                    mushafError = null,
                ),
            )
        }
        mushafDownloadJob = scope.launch {
            try {
                manager.downloadFullMushaf { downloaded, total ->
                    _uiState.update { state ->
                        state.copy(
                            offlineDownloads = state.offlineDownloads.copy(
                                cachedMushafPages = downloaded,
                                totalMushafPages = total,
                            ),
                        )
                    }
                }
                val finalCount = manager.cachedMushafPagesCount()
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(
                            cachedMushafPages = finalCount,
                            isDownloadingMushaf = false,
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(isDownloadingMushaf = false),
                    )
                }
                throw ce
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(
                            isDownloadingMushaf = false,
                            mushafError = e.message ?: "تعذّر تحميل صفحات المصحف",
                        ),
                    )
                }
            }
        }
    }

    private fun cancelMushafDownload() {
        mushafDownloadJob?.cancel()
        mushafDownloadJob = null
    }

    private fun startWhisperDownload() {
        val manager = offlineAssetsManager ?: return
        if (whisperDownloadJob?.isActive == true) return
        _uiState.update { state ->
            state.copy(
                offlineDownloads = state.offlineDownloads.copy(
                    isDownloadingWhisper = true,
                    whisperProgress = 0f,
                    whisperError = null,
                ),
            )
        }
        whisperDownloadJob = scope.launch {
            try {
                manager.downloadWhisperModel { fileName, progress ->
                    _uiState.update { state ->
                        state.copy(
                            offlineDownloads = state.offlineDownloads.copy(
                                whisperCurrentFile = fileName,
                                whisperProgress = progress,
                            ),
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(
                            isWhisperModelReady = manager.isWhisperModelReady(),
                            isDownloadingWhisper = false,
                            whisperProgress = 1f,
                            whisperCurrentFile = null,
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(isDownloadingWhisper = false),
                    )
                }
                throw ce
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        offlineDownloads = state.offlineDownloads.copy(
                            isDownloadingWhisper = false,
                            whisperError = e.message ?: "تعذّر تحميل نموذج التعرّف الصوتي",
                        ),
                    )
                }
            }
        }
    }

    private fun cancelWhisperDownload() {
        whisperDownloadJob?.cancel()
        whisperDownloadJob = null
    }

    private fun handleAyahRepeatIfNeeded(
        status: PlaybackStatus,
        repeatEnabled: Boolean,
        positionMs: Long,
    ): Boolean {
        if (!repeatEnabled || status != PlaybackStatus.PLAYING) return false
        val repeatAyah = lockedRepeatAyah ?: return false
        if (positionMs >= repeatAyah.end.value) {
            audioPlayer.seekTo(repeatAyah.start)
            return true
        }
        return false
    }

    private fun openAndAnalyze(track: AudioTrack) {
        analysisJob?.cancel()
        currentAlignment = null
        lockedRepeatAyah = null
        _uiState.update {
            it.copy(
                activeTrack = track,
                activeTarget = null,
                analysisState = AnalysisState.Analyzing("بدء تحليل التلاوة...", 0.02f),
            )
        }

        analysisJob = scope.launch {
            try {
                audioPlayer.load(track)
                var hasJumpedToFirstDetectedPage = false
                val result = analyzer.analyze(
                    track = track,
                    onProgress = { label, progress ->
                        _uiState.update {
                            it.copy(analysisState = AnalysisState.Analyzing(label, progress))
                        }
                    },
                    onPartialResult = { partial ->
                        currentAlignment = partial
                        if (!hasJumpedToFirstDetectedPage) {
                            val firstPageNum = partial.ayahs.firstOrNull()?.page
                            if (firstPageNum != null) {
                                hasJumpedToFirstDetectedPage = true
                                val loadedPage = quranRepository.getPage(firstPageNum)
                                _uiState.update { state ->
                                    val pages = if (loadedPage != null) {
                                        state.loadedPages + (loadedPage.pageNumber.value to loadedPage)
                                    } else {
                                        state.loadedPages
                                    }
                                    state.copy(
                                        currentPageNumber = firstPageNum,
                                        loadedPages = pages,
                                    )
                                }
                                audioPlayer.play()
                            }
                        }
                    },
                )
                currentAlignment = result
                val firstPageNum = result.ayahs.firstOrNull()?.page
                val loadedPage = if (!hasJumpedToFirstDetectedPage && firstPageNum != null) {
                    quranRepository.getPage(firstPageNum)
                } else {
                    null
                }
                _uiState.update { state ->
                    val pages = if (loadedPage != null) {
                        state.loadedPages + (loadedPage.pageNumber.value to loadedPage)
                    } else {
                        state.loadedPages
                    }
                    state.copy(
                        analysisState = AnalysisState.Ready(result),
                        currentPageNumber = if (!hasJumpedToFirstDetectedPage && firstPageNum != null) {
                            firstPageNum
                        } else {
                            state.currentPageNumber
                        },
                        loadedPages = pages,
                    )
                }
                if (!hasJumpedToFirstDetectedPage) {
                    audioPlayer.play()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisState.Failed(
                            t.message ?: "تعذّر تحليل الملف الصوتي (${t::class.simpleName})",
                        ),
                    )
                }
            }
        }
    }

    private fun loadPage(page: PageNumber) {
        _uiState.update { it.copy(currentPageNumber = page) }
        if (_uiState.value.loadedPages.containsKey(page.value)) return
        scope.launch {
            val loaded = quranRepository.getPage(page) ?: return@launch
            _uiState.update { state ->
                state.copy(loadedPages = state.loadedPages + (page.value to loaded))
            }
        }
    }

    private fun togglePlayback() {
        when (audioPlayer.playbackState.value.status) {
            PlaybackStatus.PLAYING -> audioPlayer.pause()
            PlaybackStatus.IDLE,
            PlaybackStatus.PAUSED,
            PlaybackStatus.COMPLETED,
            -> audioPlayer.play()
        }
    }

    private fun cycleSpeed() {
        val next = when (audioPlayer.playbackState.value.speed) {
            0.75f -> 1.0f
            1.0f -> 1.25f
            1.25f -> 1.5f
            else -> 0.75f
        }
        audioPlayer.setSpeed(next)
    }

    private fun toggleRepeat() {
        val enabled = !audioPlayer.playbackState.value.repeatCurrentAyah
        if (!enabled) {
            lockedRepeatAyah = null
        } else {
            val activeKey = _uiState.value.activeTarget?.ayahKey
            lockedRepeatAyah = currentAlignment?.ayahs?.firstOrNull { it.ayahKey == activeKey }
        }
        audioPlayer.setRepeatCurrentAyah(enabled)
    }
}
