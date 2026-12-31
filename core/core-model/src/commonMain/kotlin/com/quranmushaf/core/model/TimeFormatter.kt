package com.quranmushaf.core.model

object TimeFormatter {
    fun formatDuration(millis: Millis): String {
        val totalSeconds = millis.value / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "${hours}:${minutes.twoDigits()}:${seconds.twoDigits()}"
        } else {
            "${minutes.twoDigits()}:${seconds.twoDigits()}"
        }
    }

    private fun Long.twoDigits(): String = if (this < 10L) "0$this" else toString()
}
