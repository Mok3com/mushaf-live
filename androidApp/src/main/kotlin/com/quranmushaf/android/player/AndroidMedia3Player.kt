package com.quranmushaf.android.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.quranmushaf.core.audio.QuranAudioPlayer
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackSnapshot
import com.quranmushaf.core.model.PlaybackStatus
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
 * Thread-safe AndroidX Media3 (ExoPlayer) implementation of [QuranAudioPlayer].
 * Guarantees EVERY ExoPlayer interaction executes on Android's Main thread,
 * preventing `Player is accessed on the wrong thread` exceptions even when
 * triggered from background ASR/alignment coroutines.
 */
class AndroidMedia3Player(
    context: Context,
    private val scope: CoroutineScope,
) : QuranAudioPlayer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()
    private val _playbackState = MutableStateFlow(PlaybackSnapshot())
    override val playbackState: StateFlow<PlaybackSnapshot> = _playbackState.asStateFlow()

    private var tickerJob: Job? = null

    init {
        runOnMain {
            exoPlayer.addListener(
                object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val status = when {
                            isPlaying -> PlaybackStatus.PLAYING
                            exoPlayer.playbackState == Player.STATE_ENDED -> PlaybackStatus.COMPLETED
                            exoPlayer.playbackState == Player.STATE_IDLE -> PlaybackStatus.IDLE
                            else -> PlaybackStatus.PAUSED
                        }
                        _playbackState.update {
                            it.copy(
                                status = status,
                                duration = Millis(exoPlayer.duration.coerceAtLeast(0L)),
                                position = Millis(exoPlayer.currentPosition.coerceAtLeast(0L)),
                            )
                        }
                        if (isPlaying) startTicker() else stopTicker()
                    }
                },
            )
        }
    }

    override suspend fun load(track: AudioTrack) = withContext(Dispatchers.Main.immediate) {
        val uri = Uri.parse(track.sourcePath)
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        _playbackState.update {
            it.copy(
                status = PlaybackStatus.PAUSED,
                position = Millis(0L),
                duration = track.duration,
            )
        }
    }

    override fun play() {
        runOnMain { exoPlayer.play() }
    }

    override fun pause() {
        runOnMain { exoPlayer.pause() }
    }

    override fun seekTo(position: Millis) {
        runOnMain {
            exoPlayer.seekTo(position.value)
            _playbackState.update { it.copy(position = position) }
        }
    }

    override fun setSpeed(speed: Float) {
        runOnMain {
            exoPlayer.playbackParameters = PlaybackParameters(speed)
            _playbackState.update { it.copy(speed = speed) }
        }
    }

    override fun setRepeatCurrentAyah(enabled: Boolean) {
        _playbackState.update { it.copy(repeatCurrentAyah = enabled) }
    }

    override fun release() {
        stopTicker()
        runOnMain { exoPlayer.release() }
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
            while (isActive && exoPlayer.isPlaying) {
                _playbackState.update {
                    it.copy(
                        position = Millis(exoPlayer.currentPosition.coerceAtLeast(0L)),
                        duration = Millis(exoPlayer.duration.coerceAtLeast(0L)),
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
