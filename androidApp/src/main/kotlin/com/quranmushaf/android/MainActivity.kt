package com.quranmushaf.android

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.quranmushaf.android.audio.AndroidAudioDecoder
import com.quranmushaf.android.player.AndroidMedia3Player
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.database.JsonFileAlignmentCacheStore
import com.quranmushaf.core.database.SeededQuranRepository
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.designsystem.MushafTheme
import com.quranmushaf.feature.mushaf.MushafIntent
import com.quranmushaf.feature.mushaf.MushafScreenContent
import com.quranmushaf.feature.mushaf.MushafStateHolder
import java.io.File
import java.security.MessageDigest

class MainActivity : ComponentActivity() {

    private val mushafViewModel: AndroidMushafViewModel by lazy {
        ViewModelProvider(
            this,
            AndroidMushafViewModelFactory(applicationContext),
        )[AndroidMushafViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        setContent {
            val state by mushafViewModel.stateHolder.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            val audioPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val track = buildAudioTrackFromUri(context, uri)
                    mushafViewModel.stateHolder.dispatch(MushafIntent.OpenAudioTrack(track))
                }
            }

            val dynamicScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (state.darkReadingMode) dynamicDarkColorScheme(context)
                else dynamicLightColorScheme(context)
            } else {
                null
            }

            MushafTheme(
                darkTheme = state.darkReadingMode,
                colorSchemeOverride = dynamicScheme,
            ) {
                MushafScreenContent(
                    state = state,
                    onIntent = mushafViewModel.stateHolder::dispatch,
                    onPickAudio = { audioPicker.launch(arrayOf("audio/*")) },
                )
            }
        }
    }

    private fun buildAudioTrackFromUri(context: Context, uri: Uri): AudioTrack {
        val displayName = queryDisplayName(context, uri) ?: "تلاوة قرآنية"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
        return AudioTrack(
            id = digest.take(16),
            displayName = displayName,
            sourcePath = uri.toString(),
            duration = Millis(0L),
            fileHash = FileHash(digest),
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }
}

class AndroidMushafViewModel(
    appContext: Context,
) : ViewModel() {

    private val pageDownloader = com.quranmushaf.core.database.QuranApiPageDownloader()
    private val quranRepository = com.quranmushaf.core.database.QulJsonQuranRepository(
        pagesDirectory = File(appContext.filesDir, "mushaf_pages_v3"),
        pageDownloader = pageDownloader,
    )
    private val audioDecoder = AndroidAudioDecoder(appContext)
    private val tilawaEngine = com.quranmushaf.android.asr.AndroidTilawaEngine(appContext, audioDecoder)
    private val offlineAssetsManager = object : com.quranmushaf.core.alignment.OfflineAssetsManager {
        override suspend fun cachedMushafPagesCount(): Int = quranRepository.cachedPageCount()
        override fun isWhisperModelReady(): Boolean = tilawaEngine.isBundledModelReady()
        override suspend fun downloadFullMushaf(onProgress: (Int, Int) -> Unit) {
            pageDownloader.downloadAllPages(quranRepository, onProgress)
        }
        override suspend fun downloadWhisperModel(onProgress: (String, Float) -> Unit) {
            onProgress("Tilawa v6 Quran Engine (مدمج أوفلاين)", 1.0f)
        }
    }
    private val player = AndroidMedia3Player(appContext, viewModelScope)
    private val cacheStore = JsonFileAlignmentCacheStore(File(appContext.filesDir, "alignment_cache_tilawa_v1"))
    private val analyzer = RecitationAnalyzer(
        quranRepository = quranRepository,
        cacheStore = cacheStore,
        audioDecoder = audioDecoder,
        speechRecognizer = com.quranmushaf.core.alignment.SpeechRecognizerEngine { _, _ -> emptyList() },
        directEngine = tilawaEngine,
    )

    val stateHolder = MushafStateHolder(
        quranRepository = quranRepository,
        analyzer = analyzer,
        audioPlayer = player,
        scope = viewModelScope,
        offlineAssetsManager = offlineAssetsManager,
    ).also { it.start() }

    override fun onCleared() {
        player.release()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            tilawaEngine.release()
        }
        super.onCleared()
    }
}

private class AndroidMushafViewModelFactory(
    private val appContext: Context,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        AndroidMushafViewModel(appContext) as T
}
