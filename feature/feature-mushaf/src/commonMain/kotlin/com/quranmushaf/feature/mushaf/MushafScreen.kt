package com.quranmushaf.feature.mushaf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.feature.mushaf.components.HudMirrorScreen
import com.quranmushaf.feature.mushaf.components.MushafPageView
import com.quranmushaf.feature.mushaf.components.MushafSettingsSheet
import com.quranmushaf.feature.mushaf.components.OfflineDownloadsSheet
import com.quranmushaf.feature.mushaf.components.OnlineLibrarySheet
import com.quranmushaf.feature.mushaf.components.RecitationPlayerBar
import com.quranmushaf.feature.mushaf.components.SurahJumpSheet
import kotlinx.coroutines.flow.distinctUntilChanged

private const val TOTAL_MUSHAF_PAGES = 604

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafScreenContent(
    state: MushafUiState,
    onIntent: (MushafIntent) -> Unit,
    onPickAudio: () -> Unit,
    modifier: Modifier = Modifier,
    onLaunchFloatingMode: (() -> Unit)? = null,
    onHudActiveChanged: (Boolean) -> Unit = {},
    onHudBrightnessChange: ((Float) -> Unit)? = null,
) {
    var showSurahSheet by rememberSaveable { mutableStateOf(false) }
    var showOfflineSheet by rememberSaveable { mutableStateOf(false) }
    var showOnlineSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showHudMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(showHudMode) {
        onHudActiveChanged(showHudMode)
    }

    if (showHudMode) {
        HudMirrorScreen(
            page = state.currentPage,
            activeTarget = state.activeTarget,
            playbackStatus = state.playback.status,
            onTogglePlayPause = { onIntent(MushafIntent.TogglePlayPause) },
            onExitHud = { showHudMode = false },
            onBrightnessChange = onHudBrightnessChange,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val pagerState = rememberPagerState(
        initialPage = (state.currentPageNumber.value - 1).coerceIn(0, TOTAL_MUSHAF_PAGES - 1),
        pageCount = { TOTAL_MUSHAF_PAGES },
    )

    LaunchedEffect(state.currentPageNumber) {
        val targetIndex = state.currentPageNumber.value - 1
        if (pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledIndex ->
                val pageNumber = PageNumber(settledIndex + 1)
                if (pageNumber != state.currentPageNumber) {
                    onIntent(MushafIntent.GoToPage(pageNumber))
                }
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = { showSurahSheet = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = "فهرس السور",
                        )
                    }
                },
                title = {
                    Text(
                        text = state.currentPage?.surahArabicName ?: "المصحف الحي",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    IconButton(onClick = { showHudMode = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "وضع المرآة للسيارة (HUD)",
                        )
                    }
                    if (onLaunchFloatingMode != null) {
                        IconButton(onClick = onLaunchFloatingMode) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "المصحف العائم (الصوت الداخلي)",
                            )
                        }
                    }
                    IconButton(onClick = { showOnlineSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = "المكتبة الصوتية الأونلاين",
                        )
                    }
                    IconButton(onClick = { showOfflineSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = "إدارة التحميل الأوفلاين",
                        )
                    }
                    IconButton(onClick = { onIntent(MushafIntent.ToggleDarkReadingMode) }) {
                        Icon(
                            imageVector = if (state.darkReadingMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "تبديل الوضع الليلي",
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "إعدادات المصحف",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            val isWideLayout = maxWidth >= 600.dp
            val adaptiveWordFontSize = when {
                maxWidth < 360.dp -> 20.sp
                maxWidth < 600.dp -> 23.sp
                else -> 26.sp
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MushafPagerPane(
                        pagerState = pagerState,
                        state = state,
                        wordFontSize = adaptiveWordFontSize,
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight(),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    RecitationPlayerBar(
                        activeTrack = state.activeTrack,
                        analysisState = state.analysisState,
                        playback = state.playback,
                        activeTarget = state.activeTarget,
                        savedSession = state.savedSession,
                        onPickAudio = onPickAudio,
                        onOpenOnlineLibrary = { showOnlineSheet = true },
                        onResumeSavedSession = { onIntent(MushafIntent.ResumeSavedSession) },
                        onTogglePlayPause = { onIntent(MushafIntent.TogglePlayPause) },
                        onSeekTo = { onIntent(MushafIntent.SeekTo(it)) },
                        onCycleSpeed = { onIntent(MushafIntent.CyclePlaybackSpeed) },
                        onToggleRepeatAyah = { onIntent(MushafIntent.ToggleRepeatAyah) },
                        modifier = Modifier.weight(0.85f),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    MushafPagerPane(
                        pagerState = pagerState,
                        state = state,
                        wordFontSize = adaptiveWordFontSize,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    RecitationPlayerBar(
                        activeTrack = state.activeTrack,
                        analysisState = state.analysisState,
                        playback = state.playback,
                        activeTarget = state.activeTarget,
                        savedSession = state.savedSession,
                        onPickAudio = onPickAudio,
                        onOpenOnlineLibrary = { showOnlineSheet = true },
                        onResumeSavedSession = { onIntent(MushafIntent.ResumeSavedSession) },
                        onTogglePlayPause = { onIntent(MushafIntent.TogglePlayPause) },
                        onSeekTo = { onIntent(MushafIntent.SeekTo(it)) },
                        onCycleSpeed = { onIntent(MushafIntent.CyclePlaybackSpeed) },
                        onToggleRepeatAyah = { onIntent(MushafIntent.ToggleRepeatAyah) },
                    )
                }
            }
        }
    }

    if (showSurahSheet) {
        SurahJumpSheet(
            onSelectPage = { onIntent(MushafIntent.GoToPage(it)) },
            onDismiss = { showSurahSheet = false },
        )
    }

    if (showOnlineSheet) {
        OnlineLibrarySheet(
            reciters = state.onlineReciters,
            isLoading = state.isLoadingOnlineReciters,
            error = state.onlineError,
            onLoadAllReciters = { onIntent(MushafIntent.LoadOnlineReciters) },
            onSelectReciterAndSurah = { reciter, surah ->
                onIntent(MushafIntent.PlayOnlineSurah(reciter, surah))
            },
            onDismiss = { showOnlineSheet = false },
        )
    }

    if (showSettingsSheet) {
        MushafSettingsSheet(
            darkReadingMode = state.darkReadingMode,
            keepScreenOn = state.keepScreenOn,
            autoScrollEnabled = state.autoScrollEnabled,
            mujawwadModeEnabled = state.mujawwadModeEnabled,
            playbackSpeed = state.playback.speed,
            savedSession = state.savedSession,
            onToggleDarkMode = { onIntent(MushafIntent.ToggleDarkReadingMode) },
            onToggleKeepScreenOn = { onIntent(MushafIntent.ToggleKeepScreenOn) },
            onToggleAutoScroll = { onIntent(MushafIntent.ToggleAutoScroll) },
            onToggleMujawwadMode = { onIntent(MushafIntent.ToggleMujawwadMode) },
            onCycleSpeed = { onIntent(MushafIntent.CyclePlaybackSpeed) },
            onResumeSavedSession = { onIntent(MushafIntent.ResumeSavedSession) },
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showOfflineSheet) {
        OfflineDownloadsSheet(
            state = state.offlineDownloads,
            onStartMushafDownload = { onIntent(MushafIntent.StartMushafDownload) },
            onCancelMushafDownload = { onIntent(MushafIntent.CancelMushafDownload) },
            onStartWhisperDownload = { onIntent(MushafIntent.StartWhisperDownload) },
            onCancelWhisperDownload = { onIntent(MushafIntent.CancelWhisperDownload) },
            onDismiss = { showOfflineSheet = false },
        )
    }
}

@Composable
private fun MushafPagerPane(
    pagerState: PagerState,
    state: MushafUiState,
    wordFontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        key = { pageIndex -> pageIndex + 1 },
        modifier = modifier,
    ) { pageIndex ->
        val pageNum = pageIndex + 1
        val page = state.loadedPages[pageNum]
        if (page != null) {
            MushafPageView(
                page = page,
                activeTarget = state.activeTarget,
                wordFontSize = wordFontSize,
                autoScrollEnabled = state.autoScrollEnabled,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "صفحة $pageNum — جاري التحميل من المصحف...",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
