package com.quranmushaf.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.quranmushaf.core.alignment.DefaultOfflineAssetsManager
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.database.FileHashCalculator
import com.quranmushaf.core.database.JsonFileAlignmentCacheStore
import com.quranmushaf.core.database.QulJsonQuranRepository
import com.quranmushaf.core.database.QuranApiPageDownloader
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.designsystem.MushafTheme
import com.quranmushaf.feature.mushaf.MushafIntent
import com.quranmushaf.feature.mushaf.MushafScreenContent
import com.quranmushaf.feature.mushaf.MushafStateHolder
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "المصحف الصوتي الذكي",
        state = rememberWindowState(width = 1024.dp, height = 780.dp),
    ) {
        val scope = rememberCoroutineScope()
        val player = remember(scope) { DesktopAudioPlayer(scope) }
        val stateHolder = remember(scope, player) {
            val baseDir = File(System.getProperty("user.home"), ".quran-audio-mushaf")
            val pageDownloader = QuranApiPageDownloader()
            val repo = QulJsonQuranRepository(
                pagesDirectory = File(baseDir, "mushaf_pages"),
                pageDownloader = pageDownloader,
            )
            val whisperEngine = DesktopSpeechRecognizerEngine(File(baseDir, "models/whisper-quran"))
            val offlineAssetsManager = DefaultOfflineAssetsManager(
                quranRepository = repo,
                pageDownloader = pageDownloader,
                modelManager = whisperEngine.modelManager,
            )
            val analyzer = RecitationAnalyzer(
                quranRepository = repo,
                cacheStore = JsonFileAlignmentCacheStore(File(baseDir, "cache")),
                audioDecoder = DesktopAudioDecoder(),
                speechRecognizer = whisperEngine,
            )
            MushafStateHolder(
                quranRepository = repo,
                analyzer = analyzer,
                audioPlayer = player,
                scope = scope,
                offlineAssetsManager = offlineAssetsManager,
            ).also { it.start() }
        }

        DisposableEffect(player) {
            onDispose { player.release() }
        }

        val state by stateHolder.uiState.collectAsState()

        MushafTheme(darkTheme = state.darkReadingMode) {
            MushafScreenContent(
                state = state,
                onIntent = stateHolder::dispatch,
                onPickAudio = {
                    val dialog = FileDialog(null as Frame?, "اختر ملف تلاوة قرآنية", FileDialog.LOAD)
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
                },
            )
        }
    }
}
