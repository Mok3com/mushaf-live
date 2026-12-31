package com.quranmushaf.core.audio

import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackSnapshot
import kotlinx.coroutines.flow.StateFlow

/**
 * Platform-agnostic Quran audio player boundary implemented by Media3 (Android)
 * and JVM/Desktop audio backend (Windows).
 */
interface QuranAudioPlayer {
    val playbackState: StateFlow<PlaybackSnapshot>

    suspend fun load(track: AudioTrack)
    fun play()
    fun pause()
    fun seekTo(position: Millis)
    fun setSpeed(speed: Float)
    fun setRepeatCurrentAyah(enabled: Boolean)
    fun release()
}
