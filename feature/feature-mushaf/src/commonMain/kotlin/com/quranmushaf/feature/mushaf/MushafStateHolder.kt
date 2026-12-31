package com.quranmushaf.feature.mushaf

import com.quranmushaf.core.alignment.OfflineAssetsManager
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.audio.QuranAudioPlayer
import com.quranmushaf.core.audio.SyncController
import com.quranmushaf.core.database.AppStateStore
import com.quranmushaf.core.database.OnlineQuranLibrary
import com.quranmushaf.core.database.QuranRepository
import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.AnalysisState
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.AyahTimestamp
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.MushafUserPreferences
import com.quranmushaf.core.model.OnlineReciter
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.PersistedAppState
import com.quranmushaf.core.model.PlaybackStatus
import com.quranmushaf.core.model.SavedRecitationSession
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Shared screen state holder for Android and Windows (Mushaf Live v2).
 * Handles 604-page Mushaf loading, live ayah/word sync (forward & backward repetition),
 * online + offline recitation libraries, session resume persistence, and user preferences.
 */
class MushafStateHolder(
    private val quranRepository: QuranRepository,
    private val analyzer: RecitationAnalyzer,
    private val audioPlayer: QuranAudioPlayer,
    private val scope: CoroutineScope,
    private val offlineAssetsManager: OfflineAssetsManager? = null,
    private val appStateStore: AppStateStore? = null,
    private val onlineQuranLibrary: OnlineQuranLibrary? = null,
) {
    private val _uiState = MutableStateFlow(
        MushafUiState(
            onlineReciters = onlineQuranLibrary?.featuredReciters.orEmpty(),
        ),
    )
    val uiState: StateFlow<MushafUiState> = _uiState.asStateFlow()

    private var currentAlignment: AlignmentResult? = null
    private var lockedRepeatAyah: AyahTimestamp? = null
    private var analysisJob: Job? = null
    private var mushafDownloadJob: Job? = null
    private var whisperDownloadJob: Job? = null
    private var activeOnlineReciterId: String? = null
    private var activeOnlineSurah: SurahNumber? = null
    private var lastPersistedPositionMs: Long = -1L

    fun start() {
        scope.launch {
            val persisted = appStateStore?.load() ?: PersistedAppState()
            val startPage = PageNumber(persisted.lastPageNumber.coerceIn(1, 604))
            _uiState.update { state ->
                state.copy(
                    currentPageNumber = startPage,
                    darkReadingMode = persisted.preferences.darkReadingMode,
                    keepScreenOn = persisted.preferences.keepScreenOn,
                    autoScrollEnabled = persisted.preferences.autoScrollEnabled,
                    mujawwadModeEnabled = persisted.preferences.mujawwadModeEnabled,
                    savedSession = persisted.lastSession,
                )
            }
            if (persisted.preferences.playbackSpeed != 1.0f) {
                audioPlayer.setSpeed(persisted.preferences.playbackSpeed)
            }
            loadPage(startPage)
        }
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

                // Periodically persist playback position (every ~2.5s or on pause) so resume is exact
                val activeTrack = _uiState.value.activeTrack
                if (activeTrack != null) {
                    val delta = kotlin.math.abs(snapshot.position.value - lastPersistedPositionMs)
                    if (delta >= 2_500L || snapshot.status == PlaybackStatus.PAUSED) {
                        lastPersistedPositionMs = snapshot.position.value
                        persistCurrentState()
                    }
                }
            }
        }
    }

    fun dispatch(intent: MushafIntent) {
        when (intent) {
            is MushafIntent.OpenAudioTrack -> {
                activeOnlineReciterId = null
                activeOnlineSurah = null
                openAndAnalyze(intent.track, initialSeekMs = 0L)
            }
            is MushafIntent.GoToPage -> {
                loadPage(intent.page)
                persistCurrentState()
            }
            MushafIntent.TogglePlayPause -> togglePlayback()
            is MushafIntent.SeekTo -> {
                lockedRepeatAyah = null
                audioPlayer.seekTo(intent.position)
            }
            MushafIntent.CyclePlaybackSpeed -> cycleSpeed()
            MushafIntent.ToggleRepeatAyah -> toggleRepeat()
            MushafIntent.ToggleDarkReadingMode -> {
                _uiState.update { it.copy(darkReadingMode = !it.darkReadingMode) }
                persistCurrentState()
            }
            MushafIntent.ToggleKeepScreenOn -> {
                _uiState.update { it.copy(keepScreenOn = !it.keepScreenOn) }
                persistCurrentState()
            }
            MushafIntent.ToggleAutoScroll -> {
                _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled) }
                persistCurrentState()
            }
            MushafIntent.ToggleMujawwadMode -> {
                _uiState.update { it.copy(mujawwadModeEnabled = !it.mujawwadModeEnabled) }
                persistCurrentState()
            }
            MushafIntent.ResumeSavedSession -> resumeSavedSession()
            MushafIntent.LoadOnlineReciters -> loadAllOnlineReciters()
            is MushafIntent.PlayOnlineSurah -> playOnlineSurah(intent.reciter, intent.surah, initialSeekMs = 0L)
            MushafIntent.StartMushafDownload -> startMushafDownload()
            MushafIntent.CancelMushafDownload -> cancelMushafDownload()
            MushafIntent.StartWhisperDownload -> startWhisperDownload()
            MushafIntent.CancelWhisperDownload -> cancelWhisperDownload()
        }
    }

    private fun persistCurrentState() {
        val store = appStateStore ?: return
        val state = _uiState.value
        val activeTrack = state.activeTrack
        val savedSession = if (activeTrack != null) {
            SavedRecitationSession(
                trackId = activeTrack.id,
                displayName = activeTrack.displayName,
                sourcePath = activeTrack.sourcePath,
                fileHash = activeTrack.fileHash.value,
                positionMs = state.playback.position.value,
                pageNumber = state.currentPageNumber.value,
                surahNumber = state.activeTarget?.ayahKey?.surah?.value ?: activeOnlineSurah?.value,
                ayahNumber = state.activeTarget?.ayahKey?.ayah?.value,
                isOnline = activeOnlineReciterId != null || activeTrack.sourcePath.startsWith("http"),
                onlineReciterId = activeOnlineReciterId,
            )
        } else {
            state.savedSession
        }
        val persisted = PersistedAppState(
            preferences = MushafUserPreferences(
                darkReadingMode = state.darkReadingMode,
                keepScreenOn = state.keepScreenOn,
                autoScrollEnabled = state.autoScrollEnabled,
                playbackSpeed = state.playback.speed,
                mujawwadModeEnabled = state.mujawwadModeEnabled,
            ),
            lastPageNumber = state.currentPageNumber.value,
            lastSession = savedSession,
        )
        scope.launch {
            store.save(persisted)
        }
    }

    private fun resumeSavedSession() {
        val saved = _uiState.value.savedSession ?: return
        val targetPage = PageNumber(saved.pageNumber.coerceIn(1, 604))
        loadPage(targetPage)

        val savedSurah = saved.surahNumber
        val savedReciterId = saved.onlineReciterId
        if (saved.isOnline && savedReciterId != null && savedSurah != null) {
            val reciter = _uiState.value.onlineReciters.firstOrNull { it.id == savedReciterId }
            if (reciter != null) {
                playOnlineSurah(reciter, SurahNumber(savedSurah), initialSeekMs = saved.positionMs)
                return
            }
        }

        val track = AudioTrack(
            id = saved.trackId,
            displayName = saved.displayName,
            sourcePath = saved.sourcePath,
            duration = Millis(0L),
            fileHash = FileHash(saved.fileHash),
        )
        if (saved.isOnline) {
            // Direct online URL fallback if reciter list wasn't fetched yet
            analysisJob?.cancel()
            activeOnlineReciterId = saved.onlineReciterId
            activeOnlineSurah = saved.surahNumber?.let { SurahNumber(it) }
            _uiState.update {
                it.copy(
                    activeTrack = track,
                    analysisState = AnalysisState.Idle,
                )
            }
            analysisJob = scope.launch {
                try {
                    audioPlayer.load(track)
                    if (saved.positionMs > 0L) audioPlayer.seekTo(Millis(saved.positionMs))
                    audioPlayer.play()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    _uiState.update {
                        it.copy(analysisState = AnalysisState.Failed(t.message ?: "تعذّر استئناف التلاوة الأونلاين"))
                    }
                }
            }
        } else {
            activeOnlineReciterId = null
            activeOnlineSurah = null
            openAndAnalyze(track, initialSeekMs = saved.positionMs)
        }
    }

    private fun loadAllOnlineReciters() {
        val library = onlineQuranLibrary ?: return
        if (_uiState.value.isLoadingOnlineReciters) return
        _uiState.update { it.copy(isLoadingOnlineReciters = true, onlineError = null) }
        scope.launch {
            try {
                val all = library.fetchAllReciters()
                _uiState.update {
                    it.copy(
                        onlineReciters = all,
                        isLoadingOnlineReciters = false,
                        onlineError = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingOnlineReciters = false,
                        onlineError = t.message ?: "تعذّر تحميل قائمة القراء الأونلاين (تحقق من الاتصال بالإنترنت)",
                    )
                }
            }
        }
    }

    private fun playOnlineSurah(
        reciter: OnlineReciter,
        surah: SurahNumber,
        initialSeekMs: Long,
    ) {
        val library = onlineQuranLibrary ?: return
        analysisJob?.cancel()
        currentAlignment = null
        lockedRepeatAyah = null
        activeOnlineReciterId = reciter.id
        activeOnlineSurah = surah

        val surahName = SurahCatalog.nameWithPrefix(surah)
        _uiState.update {
            it.copy(
                activeTarget = null,
                analysisState = AnalysisState.Analyzing("جاري فتح $surahName — ${reciter.arabicName}...", 0.25f),
            )
        }

        analysisJob = scope.launch {
            try {
                val allAyahs = quranRepository.getAllAyahs()
                val stream = library.resolveSurahStream(reciter, surah, allAyahs)
                val loadedPage = quranRepository.getPage(stream.startPage)
                val precomputed = stream.precomputedAlignment
                currentAlignment = precomputed

                _uiState.update { state ->
                    val pages = if (loadedPage != null) {
                        state.loadedPages + (loadedPage.pageNumber.value to loadedPage)
                    } else {
                        state.loadedPages
                    }
                    state.copy(
                        activeTrack = stream.track,
                        currentPageNumber = stream.startPage,
                        loadedPages = pages,
                        analysisState = if (precomputed != null) {
                            AnalysisState.Ready(precomputed)
                        } else {
                            AnalysisState.Idle
                        },
                    )
                }

                audioPlayer.load(stream.track)
                if (initialSeekMs > 0L) {
                    audioPlayer.seekTo(Millis(initialSeekMs))
                }
                audioPlayer.play()
                persistCurrentState()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisState.Failed(
                            t.message ?: "تعذّر تشغيل السورة من المكتبة الأونلاين",
                        ),
                    )
                }
            }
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

    private fun openAndAnalyze(track: AudioTrack, initialSeekMs: Long) {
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
                    mujawwadMode = _uiState.value.mujawwadModeEnabled,
                    onProgress = { label, progress ->
                        _uiState.update {
                            it.copy(analysisState = AnalysisState.Analyzing(label, progress))
                        }
                    },
                    onPartialResult = { partial ->
                        currentAlignment = partial
                        if (!hasJumpedToFirstDetectedPage) {
                            val firstPageNum = if (initialSeekMs > 0L) {
                                SyncController.resolveTarget(Millis(initialSeekMs), partial)?.page
                                    ?: partial.ayahs.firstOrNull()?.page
                            } else {
                                partial.ayahs.firstOrNull()?.page
                            }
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
                                if (initialSeekMs > 0L) {
                                    audioPlayer.seekTo(Millis(initialSeekMs))
                                }
                                audioPlayer.play()
                                persistCurrentState()
                            }
                        }
                    },
                )
                currentAlignment = result
                val resolvedPage = if (initialSeekMs > 0L) {
                    SyncController.resolveTarget(Millis(initialSeekMs), result)?.page
                        ?: result.ayahs.firstOrNull()?.page
                } else {
                    result.ayahs.firstOrNull()?.page
                }
                val loadedPage = if (!hasJumpedToFirstDetectedPage && resolvedPage != null) {
                    quranRepository.getPage(resolvedPage)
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
                        currentPageNumber = if (!hasJumpedToFirstDetectedPage && resolvedPage != null) {
                            resolvedPage
                        } else {
                            state.currentPageNumber
                        },
                        loadedPages = pages,
                    )
                }
                if (!hasJumpedToFirstDetectedPage) {
                    if (initialSeekMs > 0L) audioPlayer.seekTo(Millis(initialSeekMs))
                    audioPlayer.play()
                }
                persistCurrentState()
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
        persistCurrentState()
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
