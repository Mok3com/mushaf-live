package com.quranmushaf.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.quranmushaf.android.asr.AndroidTilawaEngine
import com.quranmushaf.android.audio.AndroidAudioDecoder
import com.quranmushaf.android.player.AndroidMedia3Player
import com.quranmushaf.core.alignment.OfflineAssetsManager
import com.quranmushaf.core.alignment.RecitationAnalyzer
import com.quranmushaf.core.alignment.SpeechRecognizerEngine
import com.quranmushaf.core.database.DefaultOnlineQuranLibrary
import com.quranmushaf.core.database.JsonFileAlignmentCacheStore
import com.quranmushaf.core.database.JsonFileAppStateStore
import com.quranmushaf.core.database.QulJsonQuranRepository
import com.quranmushaf.core.database.QuranApiPageDownloader
import com.quranmushaf.core.model.AnalysisState
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.FileHash
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackStatus
import com.quranmushaf.designsystem.MushafTheme
import com.quranmushaf.feature.mushaf.MushafIntent
import com.quranmushaf.feature.mushaf.MushafScreenContent
import com.quranmushaf.feature.mushaf.MushafStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
            val view = LocalView.current

            var hudModeActive by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

            // Keep screen awake whenever recitation is playing, analyzing, or in HUD Mirror Mode
            val shouldKeepScreenOn = hudModeActive || (
                state.keepScreenOn && (
                    state.playback.status == PlaybackStatus.PLAYING ||
                        state.analysisState is AnalysisState.Analyzing
                    )
                )
            DisposableEffect(view, shouldKeepScreenOn) {
                view.keepScreenOn = shouldKeepScreenOn
                onDispose {
                    view.keepScreenOn = false
                }
            }

            // Restore system brightness cleanly whenever HUD mode exits
            DisposableEffect(hudModeActive) {
                onDispose {
                    val lp = window.attributes
                    lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    window.attributes = lp
                }
            }

            // Request POST_NOTIFICATIONS once on Android 13+ so background MediaSession controls appear
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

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

            val startFloatingService: (Int, android.content.Intent?, Boolean) -> Unit = { resCode, data, useInternal ->
                val svcIntent = android.content.Intent(
                    context,
                    com.quranmushaf.android.overlay.FloatingMushafCaptureService::class.java,
                ).apply {
                    putExtra(com.quranmushaf.android.overlay.FloatingMushafCaptureService.EXTRA_DARK_MODE, state.darkReadingMode)
                    putExtra(com.quranmushaf.android.overlay.FloatingMushafCaptureService.EXTRA_MUJAWWAD_MODE, state.mujawwadModeEnabled)
                    putExtra(com.quranmushaf.android.overlay.FloatingMushafCaptureService.EXTRA_USE_INTERNAL, useInternal)
                    putExtra(com.quranmushaf.android.overlay.FloatingMushafCaptureService.EXTRA_RESULT_CODE, resCode)
                    if (data != null) {
                        putExtra(com.quranmushaf.android.overlay.FloatingMushafCaptureService.EXTRA_RESULT_DATA, data)
                    }
                }
                ContextCompat.startForegroundService(context, svcIntent)
            }

            val mediaProjectionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                if (result.resultCode == RESULT_OK && result.data != null) {
                    startFloatingService(result.resultCode, result.data, true)
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "لم يتم منح إذن الصوت الداخلي — يمكنك المحاولة مجدداً أو استخدام الميكروفون",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val launchCaptureAfterMicGranted: () -> Unit = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                        as android.media.projection.MediaProjectionManager
                    mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                } else {
                    startFloatingService(RESULT_CANCELED, null, false)
                }
            }

            val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    launchCaptureAfterMicGranted()
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "إذن الصوت مطلوب لالتقاط التلاوة وتشغيل المصحف العائم",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val onLaunchFloatingMode: () -> Unit = {
                if (!android.provider.Settings.canDrawOverlays(context)) {
                    android.widget.Toast.makeText(
                        context,
                        "فعّل إذن «الظهور فوق التطبيقات الأخرى» للمصحف الحي ثم اضغط الزر مرة أخرى",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                    val overlayIntent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                    context.startActivity(overlayIntent)
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    launchCaptureAfterMicGranted()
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
                    onLaunchFloatingMode = onLaunchFloatingMode,
                    onHudActiveChanged = { active ->
                        hudModeActive = active
                        if (!active) {
                            val lp = window.attributes
                            lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            window.attributes = lp
                        }
                    },
                    onHudBrightnessChange = { level ->
                        val lp = window.attributes
                        lp.screenBrightness = level.coerceIn(0.15f, 1.0f)
                        window.attributes = lp
                    },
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

    private val pageDownloader = QuranApiPageDownloader()
    private val quranRepository = QulJsonQuranRepository(
        pagesDirectory = File(appContext.filesDir, "mushaf_pages_v4_verified"),
        pageDownloader = pageDownloader,
    )
    private val audioDecoder = AndroidAudioDecoder(appContext)
    private val tilawaEngine = AndroidTilawaEngine(appContext, audioDecoder)
    private val appStateStore = JsonFileAppStateStore(File(appContext.filesDir, "mushaf_live_state.json"))
    private val onlineQuranLibrary = DefaultOnlineQuranLibrary()

    private val offlineAssetsManager = object : OfflineAssetsManager {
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
        speechRecognizer = SpeechRecognizerEngine { _, _ -> emptyList() },
        directEngine = tilawaEngine,
    )

    val stateHolder = MushafStateHolder(
        quranRepository = quranRepository,
        analyzer = analyzer,
        audioPlayer = player,
        scope = viewModelScope,
        offlineAssetsManager = offlineAssetsManager,
        appStateStore = appStateStore,
        onlineQuranLibrary = onlineQuranLibrary,
    ).also { it.start() }

    override fun onCleared() {
        player.release()
        CoroutineScope(Dispatchers.IO).launch {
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
