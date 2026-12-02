package com.glyph.launcher.data.scraper

import com.glyph.launcher.util.HashUtil

/**
 * Fuzzy matching between a ROM's file name and a title returned by a metadata provider.
 *
 * Both sides are normalized first, so "Legend of Zelda, The - A Link to the Past (USA)"
 * and "The Legend of Zelda: A Link to the Past" compare as equal.
 */
object TitleMatcher {

    private val STOP_WORDS = setOf("the", "a", "an", "of", "and", "for", "in", "to")
    private val TRAILING_ARTICLE = Regex("^(.*?),\\s*(the|a|an)\\b(.*)$", RegexOption.IGNORE_CASE)
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val ROMAN = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")

    /** Lowercase, move trailing articles to the front, drop punctuation, unify roman numerals. */
    fun normalize(title: String): String {
        val noTags = HashUtil.stripTags(title)
        val reordered = TRAILING_ARTICLE.matchEntire(noTags)
            ?.let { m -> "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}" }
            ?: noTags
        return reordered.lowercase()
            .replace("&", " and ")
            .replace(NON_ALNUM, " ")
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { ROMAN[it] ?: it }
    }

    /** 0f = no match, 1f = identical after normalization. */
    fun score(romName: String, candidate: String): Float {
        val a = normalize(romName)
        val b = normalize(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f

        // Very short names (e.g. "kof98") only count as exact matches.
        if (a.length <= 4 || b.length <= 4) return if (a.replace(" ", "") == b.replace(" ", "")) 1f else 0f

        val aWords = a.split(' ').toSet()
        val bWords = b.split(' ').toSet()
        val jaccard = (aWords intersect bWords).size.toFloat() / (aWords union bWords).size

        // 40% exact word overlap + 60% overall string similarity
        return jaccard * 0.4f + levenshteinSimilarity(a, b) * 0.6f
    }

    /** Tie-breaker: how many leading significant words the two titles share. */
    fun leadingWords(romName: String, candidate: String): Int {
        val want = normalize(romName).split(' ').filter { it !in STOP_WORDS }
        val have = normalize(candidate).split(' ').filter { it !in STOP_WORDS }
        var i = 0
        while (i < want.size && i < have.size && want[i] == have[i]) i++
        return i
    }

    /** Pick the candidate whose title best matches [romName], if any scores at least [threshold]. */
    fun <T> best(romName: String, candidates: List<T>, threshold: Float, title: (T) -> String?): T? =
        candidates
            .mapNotNull { c -> title(c)?.let { t -> Triple(c, score(romName, t), leadingWords(romName, t)) } }
            .filter { it.second >= threshold }
            .maxWithOrNull(compareBy<Triple<T, Float, Int>> { it.second }.thenBy { it.third })
            ?.first

    private fun levenshteinSimilarity(s1: String, s2: String): Float {
        val maxLen = maxOf(s1.length, s2.length)
        if (maxLen == 0) return 1f
        return 1f - levenshtein(s1, s2).toFloat() / maxLen
    }

    private fun levenshtein(s1: String, s2: String): Int {
        var prev = IntArray(s1.length + 1) { it }
        var curr = IntArray(s1.length + 1)
        for (i in 1..s2.length) {
            curr[0] = i
            for (j in 1..s1.length) {
                val cost = if (s1[j - 1] == s2[i - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[s1.length]
    }
}
