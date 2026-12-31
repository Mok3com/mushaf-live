package com.quranmushaf.android.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.quranmushaf.android.service.QuranPlaybackService
import com.quranmushaf.core.audio.QuranAudioPlayer
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackSnapshot
import com.quranmushaf.core.model.PlaybackStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Thread-safe AndroidX Media3 [QuranAudioPlayer] backed by [QuranPlaybackService] via [MediaController].
 * - Keeps Quran recitation playing smoothly in the background and with the screen locked.
 * - Shows lock-screen & notification media controls with the Surah/reciter title.
 * - Marshals all player calls onto Android's Main thread.
 */
class AndroidMedia3Player(
    context: Context,
    private val scope: CoroutineScope,
) : QuranAudioPlayer {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _playbackState = MutableStateFlow(PlaybackSnapshot())
    override val playbackState: StateFlow<PlaybackSnapshot> = _playbackState.asStateFlow()

    private val controllerDeferred = CompletableDeferred<MediaController>()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingActions = mutableListOf<(MediaController) -> Unit>()
    private var tickerJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncSnapshotFromController()
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncSnapshotFromController()
        }
    }

    init {
        runOnMain {
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, QuranPlaybackService::class.java),
            )
            val future = MediaController.Builder(appContext, sessionToken).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    runCatching { future.get() }.onSuccess { controller ->
                        mediaController = controller
                        controller.addListener(playerListener)
                        controllerDeferred.complete(controller)
                        val queued = pendingActions.toList()
                        pendingActions.clear()
                        queued.forEach { it(controller) }
                        syncSnapshotFromController()
                        if (controller.isPlaying) startTicker()
                    }.onFailure { err ->
                        if (!controllerDeferred.isCompleted) {
                            controllerDeferred.completeExceptionally(err)
                        }
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }
    }

    override suspend fun load(track: AudioTrack) {
        val controller = controllerDeferred.await()
        withContext(Dispatchers.Main.immediate) {
            val uri = Uri.parse(track.sourcePath)
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setMediaId(track.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.displayName)
                        .setArtist("المصحف الحي")
                        .build(),
                )
                .build()
            controller.setMediaItem(mediaItem)
            controller.prepare()
            _playbackState.update {
                it.copy(
                    status = PlaybackStatus.PAUSED,
                    position = Millis(0L),
                    duration = track.duration,
                )
            }
        }
    }

    override fun play() {
        withControllerOnMain { it.play() }
    }

    override fun pause() {
        withControllerOnMain { it.pause() }
    }

    override fun seekTo(position: Millis) {
        withControllerOnMain { controller ->
            controller.seekTo(position.value.coerceAtLeast(0L))
            _playbackState.update { it.copy(position = position) }
        }
    }

    override fun setSpeed(speed: Float) {
        withControllerOnMain { controller ->
            controller.playbackParameters = PlaybackParameters(speed)
            _playbackState.update { it.copy(speed = speed) }
        }
    }

    override fun setRepeatCurrentAyah(enabled: Boolean) {
        _playbackState.update { it.copy(repeatCurrentAyah = enabled) }
    }

    override fun release() {
        stopTicker()
        runOnMain {
            mediaController?.removeListener(playerListener)
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controllerFuture = null
            mediaController = null
        }
    }

    private fun withControllerOnMain(action: (MediaController) -> Unit) {
        runOnMain {
            val controller = mediaController
            if (controller != null) {
                action(controller)
            } else {
                pendingActions += action
            }
        }
    }

    private fun syncSnapshotFromController() {
        val controller = mediaController ?: return
        val status = when {
            controller.isPlaying -> PlaybackStatus.PLAYING
            controller.playbackState == Player.STATE_ENDED -> PlaybackStatus.COMPLETED
            controller.playbackState == Player.STATE_IDLE -> PlaybackStatus.IDLE
            else -> PlaybackStatus.PAUSED
        }
        _playbackState.update {
            it.copy(
                status = status,
                duration = Millis(controller.duration.coerceAtLeast(0L)),
                position = Millis(controller.currentPosition.coerceAtLeast(0L)),
                speed = controller.playbackParameters.speed,
            )
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                val controller = mediaController
                if (controller == null || !controller.isPlaying) break
                _playbackState.update {
                    it.copy(
                        position = Millis(controller.currentPosition.coerceAtLeast(0L)),
                        duration = Millis(controller.duration.coerceAtLeast(0L)),
                    )
                }
                delay(50L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
