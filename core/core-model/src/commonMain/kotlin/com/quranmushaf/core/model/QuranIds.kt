package com.quranmushaf.core.model

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class SurahNumber(val value: Int) {
    init {
        require(value in 1..114) { "Surah number must be in 1..114, got $value" }
    }
}

@Serializable
@JvmInline
value class AyahNumber(val value: Int) {
    init {
        require(value >= 1) { "Ayah number must be >= 1, got $value" }
    }
}

@Serializable
@JvmInline
value class PageNumber(val value: Int) {
    init {
        require(value in 1..604) { "Mushaf page number must be in 1..604, got $value" }
    }
}

@Serializable
@JvmInline
value class LineNumber(val value: Int) {
    init {
        require(value in 1..15) { "Mushaf line number must be in 1..15, got $value" }
    }
}

@Serializable
@JvmInline
value class WordPosition(val value: Int) {
    init {
        require(value >= 1) { "Word position must be >= 1, got $value" }
    }
}

@Serializable
@JvmInline
value class Millis(val value: Long) : Comparable<Millis> {
    init {
        require(value >= 0L) { "Milliseconds must be >= 0, got $value" }
    }

    override fun compareTo(other: Millis): Int = value.compareTo(other.value)
}

@Serializable
@JvmInline
value class FileHash(val value: String) {
    init {
        require(value.isNotBlank()) { "File hash must not be blank" }
    }
}
