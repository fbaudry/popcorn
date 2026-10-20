package com.popcorn.live.catalog

import java.text.Normalizer
import java.util.Locale

class CatalogSearchQuery(query: String) {
    internal val terms = normalize(query).split(' ').filter(String::isNotBlank).distinct()

    val isBlank: Boolean get() = terms.isEmpty()

    fun matches(title: String): Boolean {
        if (isBlank) return true
        return matchesNormalized(normalize(title))
    }

    internal fun matchesNormalized(normalizedTitle: String): Boolean {
        return terms.all(normalizedTitle::contains)
    }

    internal fun matchesOtherTerms(normalizedTitle: String, approximateTerm: String): Boolean =
        terms.all { term -> term == approximateTerm || normalizedTitle.contains(term) }

    companion object {
        private val combiningMarks = Regex("\\p{M}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        internal fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .lowercase(Locale.ROOT)
            .replace(separators, " ")
            .trim()

        internal fun canApproximate(term: String): Boolean =
            term.length in MIN_APPROXIMATE_LENGTH..MAX_APPROXIMATE_LENGTH && term.all(Char::isLetter)

        /** One insertion, deletion, substitution, or adjacent transposition; no edit matrix. */
        internal fun differsByOneEdit(query: String, word: String): Boolean {
            if (kotlin.math.abs(query.length - word.length) > 1) return false
            val commonLength = minOf(query.length, word.length)
            var mismatch = 0
            while (mismatch < commonLength && query[mismatch] == word[mismatch]) mismatch++
            if (mismatch == commonLength) return query.length != word.length
            return when {
                query.length < word.length -> sameSuffix(query, mismatch, word, mismatch + 1)
                query.length > word.length -> sameSuffix(query, mismatch + 1, word, mismatch)
                sameSuffix(query, mismatch + 1, word, mismatch + 1) -> true
                mismatch + 1 < commonLength &&
                    query[mismatch] == word[mismatch + 1] && query[mismatch + 1] == word[mismatch] ->
                    sameSuffix(query, mismatch + 2, word, mismatch + 2)
                else -> false
            }
        }

        private fun sameSuffix(first: String, firstStart: Int, second: String, secondStart: Int): Boolean =
            first.length - firstStart == second.length - secondStart &&
                first.regionMatches(firstStart, second, secondStart, first.length - firstStart)

        internal const val MIN_APPROXIMATE_LENGTH = 5
        internal const val MAX_APPROXIMATE_LENGTH = 64
    }
}
