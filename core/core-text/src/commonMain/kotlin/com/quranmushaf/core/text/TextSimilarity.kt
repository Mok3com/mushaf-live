package com.quranmushaf.core.text

import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin similarity metrics shared across Quran ayah matching and word alignment.
 */
object TextSimilarity {

    fun normalizedSimilarity(a: String, b: String): Float {
        if (a == b) return 1.0f
        if (a.isEmpty() || b.isEmpty()) return 0.0f
        val distance = levenshteinDistance(a, b)
        val maxLen = max(a.length, b.length)
        return (1.0f - distance.toFloat() / maxLen.toFloat()).coerceIn(0.0f, 1.0f)
    }

    fun tokenOverlapScore(queryTokens: List<String>, candidateTokens: List<String>): Float {
        if (queryTokens.isEmpty() || candidateTokens.isEmpty()) return 0.0f
        val candidateSet = candidateTokens.toHashSet()
        var matched = 0
        for (token in queryTokens) {
            if (token in candidateSet) matched++
        }
        return matched.toFloat() / queryTokens.size.toFloat()
    }

    fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            val swap = prev
            prev = curr
            curr = swap
        }
        return prev[b.length]
    }
}
