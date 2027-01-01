package com.quranmushaf.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.quranmushaf.core.alignment.DefaultOfflineAssetsManager
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.database.DefaultOnlineQuranLibrary
import com.quranmushaf.core.database.FileHashCalculator
import com.quranmushaf.core.database.JsonFileAlignmentCacheStore
import com.quranmushaf.core.database.JsonFileAppStateStore
import com.quranmushaf.core.database.QulJsonQuranRepository
import com.quranmushaf.core.database.QuranApiPageDownloader
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.designsystem.MushafTheme
import com.quranmushaf.feature.mushaf.MushafIntent
import com.quranmushaf.feature.mushaf.MushafStateHolder
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun main() = application {
    var isFloatingMode by remember { mutableStateOf(false) }
    val windowState = rememberWindowState(width = 1140.dp, height = 790.dp)
    val scope = rememberCoroutineScope()
    val player = remember(scope) { DesktopAudioPlayer(scope) }

    val stateHolder = remember(scope, player) {
        val baseDir = File(System.getProperty("user.home"), ".mushaf-live")
        val pageDownloader = QuranApiPageDownloader()
        val repo = QulJsonQuranRepository(
            pagesDirectory = File(baseDir, "mushaf_pages_v4_verified"),
            pageDownloader = pageDownloader,
        )
        val whisperEngine = DesktopSpeechRecognizerEngine(File(baseDir, "models/whisper-quran"))
        val offlineAssetsManager = DefaultOfflineAssetsManager(
            quranRepository = repo,
            pageDownloader = pageDownloader,
            modelManager = whisperEngine.modelManager,
        )
        val appStateStore = JsonFileAppStateStore(File(baseDir, "mushaf_live_state.json"))
        val onlineQuranLibrary = DefaultOnlineQuranLibrary()
        val analyzer = RecitationAnalyzer(
            quranRepository = repo,
            cacheStore = JsonFileAlignmentCacheStore(File(baseDir, "alignment_cache_v2")),
            audioDecoder = DesktopAudioDecoder(),
            speechRecognizer = whisperEngine,
        )
        MushafStateHolder(
            quranRepository = repo,
            analyzer = analyzer,
            audioPlayer = player,
            scope = scope,
            offlineAssetsManager = offlineAssetsManager,
            appStateStore = appStateStore,
            onlineQuranLibrary = onlineQuranLibrary,
        ).also { it.start() }
    }

    val state by stateHolder.uiState.collectAsState()

    val openAudioFileDialog: () -> Unit = {
        val dialog = FileDialog(null as Frame?, "اختر ملف تلاوة قرآنية (MP3 / WAV)", FileDialog.LOAD)
        dialog.isVisible = true
        val selected = if (dialog.directory != null && dialog.file != null) {
            File(dialog.directory, dialog.file)
        } else {
            null
        }
        if (selected != null && selected.exists()) {
            scope.launch {
                val hash = FileHashCalculator.sha256(selected)
                val track = AudioTrack(
                    id = hash.value.take(16),
                    displayName = selected.name,
                    sourcePath = selected.absolutePath,
                    duration = Millis(0L),
                    fileHash = hash,
                )
                stateHolder.dispatch(MushafIntent.OpenAudioTrack(track))
            }
        }
    }

    val toggleFloatingMode: () -> Unit = {
        isFloatingMode = !isFloatingMode
        windowState.placement = WindowPlacement.Floating
        windowState.size = if (isFloatingMode) {
            DpSize(480.dp, 410.dp)
        } else {
            DpSize(1140.dp, 790.dp)
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "المصحف الحي — Mushaf Live",
        state = windowState,
        undecorated = true,
        transparent = true,
        alwaysOnTop = isFloatingMode,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown) {
                when {
                    event.key == Key.Spacebar -> {
                        stateHolder.dispatch(MushafIntent.TogglePlayPause)
                        true
                    }
                    event.isCtrlPressed && event.key == Key.O -> {
                        openAudioFileDialog()
                        true
                    }
                    event.isCtrlPressed && event.key == Key.T -> {
                        toggleFloatingMode()
                        true
                    }
                    event.isCtrlPressed && event.key == Key.D -> {
                        stateHolder.dispatch(MushafIntent.ToggleDarkReadingMode)
                        true
                    }
                    event.key == Key.DirectionLeft -> {
                        val next = (state.currentPageNumber.value + 1).coerceAtMost(604)
                        stateHolder.dispatch(MushafIntent.GoToPage(PageNumber(next)))
                        true
                    }
                    event.key == Key.DirectionRight -> {
                        val prev = (state.currentPageNumber.value - 1).coerceAtLeast(1)
                        stateHolder.dispatch(MushafIntent.GoToPage(PageNumber(prev)))
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        },
    ) {
        MushafTheme(darkTheme = state.darkReadingMode) {
            WindowsFluentMushafShell(
                state = state,
                isFloatingMode = isFloatingMode,
                onToggleFloatingMode = toggleFloatingMode,
                onMinimize = { windowState.isMinimized = true },
                onToggleMaximize = {
                    windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                        WindowPlacement.Floating
                    } else {
                        WindowPlacement.Maximized
                    }
                },
                onClose = ::exitApplication,
                onPickAudio = openAudioFileDialog,
                onIntent = stateHolder::dispatch,
            )
        }
    }
}
