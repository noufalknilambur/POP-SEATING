package com.example.excelsearch

import kotlin.math.max
import kotlin.math.min

data class SearchResult(
    val row: Map<String, String>,
    val score: Double
)

object FuzzyMatcher {

    fun search(
        rows: List<Map<String, String>>,
        nameColumn: String,
        query: String,
        minScore: Double = 0.55
    ): List<SearchResult> {
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty()) return emptyList()

        return rows.mapNotNull { row ->
            val target = row[nameColumn]?.trim()?.lowercase().orEmpty()
            if (target.isEmpty()) return@mapNotNull null

            val score = calculateScore(cleanQuery, target)
            if (score >= minScore) SearchResult(row, score) else null
        }.sortedByDescending { it.score }
    }

    private fun calculateScore(query: String, target: String): Double {
        if (query == target) return 1.0

        if (target.contains(query)) {
            return 0.85 + 0.15 * (query.length.toDouble() / target.length)
        }

        val fullScore = levenshteinSimilarity(query, target)
        val bestWordScore = target.split(Regex("\\s+"))
            .maxOfOrNull { word -> levenshteinSimilarity(query, word) } ?: 0.0

        return max(fullScore, bestWordScore)
    }

    private fun levenshteinSimilarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return 1.0 - (dist.toDouble() / maxLen)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
