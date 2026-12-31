package com.quranmushaf.android.overlay

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.quranmushaf.android.MainActivity
import com.quranmushaf.android.asr.AndroidTilawaEngine
import com.quranmushaf.android.audio.AndroidAudioDecoder
import com.quranmushaf.core.alignment.RecitationPositionSmoother
import com.quranmushaf.core.database.QulJsonQuranRepository
import com.quranmushaf.core.database.QuranApiPageDownloader
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.AyahKey
import com.quranmushaf.core.model.AyahNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber
import com.quranmushaf.core.model.WordKey
import com.quranmushaf.core.model.WordPosition
import dev.tilawa.TilawaEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foreground Service that captures internal device audio (via Android 10+ [AudioPlaybackCaptureConfiguration])
 * or optional Microphone fallback, streams 16kHz mono audio live into offline Tilawa v6,
 * and updates [FloatingMushafOverlay] in real time over any other app (YouTube, Telegram, etc.).
 */
class FloatingMushafCaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val liveState = MutableStateFlow(FloatingLiveState())

    private var overlay: FloatingMushafOverlay? = null
    private var mediaProjection: MediaProjection? = null
    private var captureJob: Job? = null
    private var cachedProjectionResultCode: Int = Activity.RESULT_CANCELED
    private var cachedProjectionData: Intent? = null

    private lateinit var quranRepository: QulJsonQuranRepository
    private lateinit var tilawaEngine: AndroidTilawaEngine

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        quranRepository = QulJsonQuranRepository(
            pagesDirectory = File(filesDir, "mushaf_pages_v4_verified"),
            pageDownloader = QuranApiPageDownloader(),
        )
        tilawaEngine = AndroidTilawaEngine(applicationContext, AndroidAudioDecoder(applicationContext))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val darkMode = intent?.getBooleanExtra(EXTRA_DARK_MODE, true) ?: true
        val mujawwadMode = intent?.getBooleanExtra(EXTRA_MUJAWWAD_MODE, false) ?: false
        val useInternal = intent?.getBooleanExtra(EXTRA_USE_INTERNAL, true) ?: true
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val projectionData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode == Activity.RESULT_OK && projectionData != null) {
            cachedProjectionResultCode = resultCode
            cachedProjectionData = projectionData
        }

        val sourceMode = if (useInternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cachedProjectionData != null) {
            LiveAudioSourceMode.INTERNAL_PLAYBACK
        } else {
            LiveAudioSourceMode.MICROPHONE
        }

        startForegroundCompat(sourceMode)
        liveState.update { it.copy(darkMode = darkMode, sourceMode = sourceMode) }

        if (overlay == null) {
            overlay = FloatingMushafOverlay(
                context = this,
                stateFlow = liveState,
                onToggleSource = { toggleSourceMode(mujawwadMode) },
                onOpenMainApp = {
                    val launch = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    startActivity(launch)
                },
                onClose = { stopSelf() },
            ).also { it.show() }
        }

        startCaptureLoop(sourceMode, mujawwadMode)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        captureJob?.cancel()
        captureJob = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        overlay?.dismiss()
        overlay = null
        CoroutineScope(Dispatchers.IO).launch { tilawaEngine.release() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun toggleSourceMode(mujawwadMode: Boolean) {
        val current = liveState.value.sourceMode
        val next = if (current == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
            LiveAudioSourceMode.MICROPHONE
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cachedProjectionData != null) {
            LiveAudioSourceMode.INTERNAL_PLAYBACK
        } else {
            LiveAudioSourceMode.MICROPHONE
        }
        if (next != current) {
            liveState.update { it.copy(sourceMode = next) }
            startCaptureLoop(next, mujawwadMode)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureLoop(mode: LiveAudioSourceMode, mujawwadMode: Boolean) {
        captureJob?.cancel()
        captureJob = serviceScope.launch {
            liveState.update {
                it.copy(
                    statusText = if (mode == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
                        "تجهيز التقاط الصوت الداخلي..."
                    } else {
                        "تجهيز التقاط الميكروفون..."
                    },
                )
            }

            var audioRecord: AudioRecord? = null
            try {
                val tilawa = tilawaEngine.loadOfflineTilawa()
                val allAyahs = quranRepository.getAllAyahs()
                val ayahByKey = allAyahs.associateBy { it.key }
                val smoother = RecitationPositionSmoother(mujawwadMode = mujawwadMode)

                audioRecord = buildAudioRecord(mode)
                var session = tilawa.startFreeRecitation()
                var unmatchedChunks = 0

                liveState.update {
                    it.copy(
                        statusText = if (mode == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
                            "يستمع للصوت الداخلي الآن... شغّل أي تلاوة"
                        } else {
                            "يستمع عبر الميكروفون الآن... شغّل أي تلاوة"
                        },
                    )
                }

                try {
                    audioRecord.startRecording()
                    val shortBuf = ShortArray(CHUNK_SAMPLES)
                    val floatBuf = FloatArray(CHUNK_SAMPLES)

                    while (isActive) {
                        var readTotal = 0
                        while (readTotal < CHUNK_SAMPLES && isActive) {
                            val n = audioRecord.read(shortBuf, readTotal, CHUNK_SAMPLES - readTotal)
                            if (n <= 0) break
                            readTotal += n
                        }
                        if (readTotal <= 0) continue

                        for (i in 0 until readTotal) {
                            floatBuf[i] = shortBuf[i] / 32768.0f
                        }
                        val chunk = if (readTotal == CHUNK_SAMPLES) floatBuf else floatBuf.copyOf(readTotal)
                        val events = session.pushAudio(chunk, SAMPLE_RATE)

                        var acceptedAny = false
                        for (event in events) {
                            if (event !is TilawaEvent.Position) continue
                            if (event.state == "lost") continue

                            val combined = ArrayList<com.quranmushaf.core.alignment.PositionCandidate>(
                                event.observed.size + event.hypotheses.size,
                            )
                            for (c in event.observed) {
                                val ref = c.word
                                if (ref.surah in 1..114 && ref.ayah >= 1 && ref.word >= 1) {
                                    combined += com.quranmushaf.core.alignment.PositionCandidate(
                                        ayahKey = AyahKey(SurahNumber(ref.surah), AyahNumber(ref.ayah)),
                                        wordPosition = ref.word,
                                        confidence = c.confidence.toFloat().coerceIn(0.1f, 1.0f),
                                    )
                                }
                            }
                            for (c in event.hypotheses) {
                                val ref = c.word
                                if (ref.surah in 1..114 && ref.ayah >= 1 && ref.word >= 1) {
                                    combined += com.quranmushaf.core.alignment.PositionCandidate(
                                        ayahKey = AyahKey(SurahNumber(ref.surah), AyahNumber(ref.ayah)),
                                        wordPosition = ref.word,
                                        confidence = c.confidence.toFloat().coerceIn(0.1f, 1.0f),
                                    )
                                }
                            }
                            if (combined.isEmpty()) continue

                            val isLocked = event.state == "locked"
                            val chosen = smoother.selectBestCandidate(combined, isLocked = isLocked) ?: continue
                            acceptedAny = true

                            val key = chosen.ayahKey
                            val pageNum = ayahByKey[key]?.page ?: SurahCatalog.get(key.surah).startPage
                            val currentLoaded = liveState.value.activePage
                            val page = if (currentLoaded?.pageNumber == pageNum) {
                                currentLoaded
                            } else {
                                quranRepository.getPage(pageNum)
                            }
                            val target = ActiveRecitationTarget(
                                page = pageNum,
                                ayahKey = key,
                                wordKey = WordKey(key.surah, key.ayah, WordPosition(chosen.wordPosition)),
                            )
                            liveState.update { state ->
                                state.copy(
                                    activePage = page ?: state.activePage,
                                    activeTarget = target,
                                )
                            }
                        }

                        if (acceptedAny) {
                            unmatchedChunks = 0
                        } else if (smoother.anchoredSurah != null) {
                            unmatchedChunks++
                            // 8 chunks * 500ms = 4 seconds without lock -> re-anchor session inside current Surah
                            val threshold = if (mujawwadMode) 8 else 12
                            if (unmatchedChunks >= threshold) {
                                unmatchedChunks = 0
                                val anchorSurah = smoother.anchoredSurah
                                if (anchorSurah != null) {
                                    val surahInfo = SurahCatalog.get(anchorSurah)
                                    val lastAyah = smoother.lastAcceptedAyah
                                        ?.takeIf { it.surah == anchorSurah }
                                        ?.ayah?.value ?: 1
                                    runCatching { session.dispose() }
                                    session = tilawa.startMemorization(
                                        dev.tilawa.Passage(
                                            surah = anchorSurah.value,
                                            fromAyah = (lastAyah - 4).coerceAtLeast(1),
                                            toAyah = surahInfo.ayahCount,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    runCatching { session.dispose() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                liveState.update {
                    it.copy(statusText = "تعذّر التقاط الصوت: ${t.message ?: t::class.simpleName}")
                }
            } finally {
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildAudioRecord(mode: LiveAudioSourceMode): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(CHUNK_SAMPLES * 2)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        if (mode == LiveAudioSourceMode.INTERNAL_PLAYBACK && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val data = cachedProjectionData ?: error("لم يتم منح إذن التقاط الصوت الداخلي")
            if (mediaProjection == null) {
                val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mediaProjection = mgr.getMediaProjection(cachedProjectionResultCode, data)?.also { proj ->
                    proj.registerCallback(
                        object : MediaProjection.Callback() {
                            override fun onStop() {
                                stopSelf()
                            }
                        },
                        android.os.Handler(android.os.Looper.getMainLooper()),
                    )
                }
            }
            val projection = mediaProjection ?: error("تعذّر بدء جلسة الصوت الداخلي")
            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .build()

            return AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        }

        return AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(minBuf * 2)
            .build()
    }

    private fun startForegroundCompat(mode: LiveAudioSourceMode) {
        val notification = buildNotification(mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (mode == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(mode: LiveAudioSourceMode): Notification {
        val stopIntent = Intent(this, FloatingMushafCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val content = if (mode == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
            "متابعة الصوت الداخلي وعرض المصحف العائم فوق التطبيقات"
        } else {
            "متابعة التلاوة عبر الميكروفون وعرض المصحف العائم"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("المصحف الحي العائم")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "المصحف الحي العائم",
                NotificationManager.IMPORTANCE_LOW,
            )
            mgr.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_STOP = "com.mushaflive.action.STOP_FLOATING_CAPTURE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_DARK_MODE = "extra_dark_mode"
        const val EXTRA_MUJAWWAD_MODE = "extra_mujawwad_mode"
        const val EXTRA_USE_INTERNAL = "extra_use_internal"

        private const val CHANNEL_ID = "mushaf_live_floating_capture"
        private const val NOTIFICATION_ID = 2041
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 8_000 // 500ms live streaming chunks
    }
}
