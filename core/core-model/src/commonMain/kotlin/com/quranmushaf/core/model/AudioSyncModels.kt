package com.quranmushaf.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AudioTrack(
    val id: String,
    val displayName: String,
    val sourcePath: String,
    val duration: Millis,
    val fileHash: FileHash,
)

@Serializable
data class WordTimestamp(
    val wordKey: WordKey,
    val page: PageNumber,
    val start: Millis,
    val end: Millis,
) {
    fun contains(position: Millis): Boolean =
        position.value in start.value..end.value
}

@Serializable
data class AyahTimestamp(
    val ayahKey: AyahKey,
    val page: PageNumber,
    val start: Millis,
    val end: Millis,
    val confidence: Float,
    val words: List<WordTimestamp>,
) {
    fun contains(position: Millis): Boolean =
        position.value in start.value..end.value
}

@Serializable
data class AlignmentResult(
    val fileHash: FileHash,
    val detectedSurah: SurahNumber?,
    val ayahs: List<AyahTimestamp>,
)

@Serializable
data class ActiveRecitationTarget(
    val page: PageNumber,
    val ayahKey: AyahKey,
    val wordKey: WordKey?,
)

sealed interface AnalysisState {
    data object Idle : AnalysisState
    data class Analyzing(
        val stageLabel: String,
        val progress: Float,
    ) : AnalysisState

    data class Ready(val result: AlignmentResult) : AnalysisState
    data class Failed(val reason: String) : AnalysisState
}

enum class PlaybackStatus {
    IDLE,
    PLAYING,
    PAUSED,
    COMPLETED,
}

data class PlaybackSnapshot(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val position: Millis = Millis(0L),
    val duration: Millis = Millis(0L),
    val speed: Float = 1.0f,
    val repeatCurrentAyah: Boolean = false,
)
