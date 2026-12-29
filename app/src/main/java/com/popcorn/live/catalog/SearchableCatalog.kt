package com.popcorn.live.catalog

data class SearchCatalogResult<T>(
    val items: List<T>,
    val isApproximate: Boolean = false,
    val navigation: PageNavigation? = null,
    val readFailed: Boolean = false,
)

class SearchableCatalog<T>(items: List<T>, titleOf: (T) -> String) {
    val items: List<T> = items.toList()
    private val normalizedTitles by lazy { this.items.map { CatalogSearchQuery.normalize(titleOf(it)) } }
    private val approximateIndex = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { prepareApproximateIndex() }

    internal val isApproximateSearchPrepared: Boolean get() = approximateIndex.isInitialized()

    fun matching(query: CatalogSearchQuery): List<T> = search(query).items

    fun search(query: CatalogSearchQuery, include: ((T) -> Boolean)? = null): SearchCatalogResult<T> {
        if (query.isBlank) return SearchCatalogResult(if (include == null) items else items.filter(include))
        val exact = items.filterIndexed { index, item ->
            query.matchesNormalized(normalizedTitles[index]) && include?.invoke(item) != false
        }
        if (exact.isNotEmpty()) return SearchCatalogResult(exact)
        val approximateTerms = query.terms.filter { CatalogSearchQuery.canApproximate(it) }
        if (approximateTerms.isEmpty()) return SearchCatalogResult(emptyList())

        val matchingItems = BooleanArray(items.size)
        for (term in approximateTerms) {
            val candidates = candidateWords(term) ?: continue
            for (candidate in candidates) {
                if (!CatalogSearchQuery.differsByOneEdit(term, candidate.word)) continue
                for (index in candidate.itemIndices) {
                    if (query.matchesOtherTerms(normalizedTitles[index], term)) matchingItems[index] = true
                }
            }
        }
        val approximate = items.filterIndexed { index, item -> matchingItems[index] && include?.invoke(item) != false }
        return SearchCatalogResult(approximate, isApproximate = approximate.isNotEmpty())
    }

    private fun candidateWords(term: String): Set<IndexedWord>? {
        val candidates = LinkedHashSet<IndexedWord>()
        for (length in term.length - 1..term.length + 1) {
            for (key in prefixKeys(term, length)) {
                for (word in approximateIndex.value[key].orEmpty()) {
                    candidates += word
                    // A broad prefix must not turn a missing title into a full-vocabulary scan.
                    if (candidates.size > MAX_APPROXIMATE_CANDIDATES) return null
                }
            }
        }
        return candidates
    }

    private fun prepareApproximateIndex(): Map<Long, List<IndexedWord>> {
        val words = mutableMapOf<String, PostingBuilder>()
        normalizedTitles.forEachIndexed { index, title ->
            title.split(' ').distinct().forEach { word ->
                if (isIndexedWord(word)) {
                    words.getOrPut(word, ::PostingBuilder).add(index)
                }
            }
        }
        val buckets = mutableMapOf<Long, MutableList<IndexedWord>>()
        words.forEach { (word, postings) ->
            val indexed = IndexedWord(word, postings.toArray())
            for (key in prefixKeys(word, word.length)) buckets.getOrPut(key, ::mutableListOf).add(indexed)
        }
        return buckets
    }

    private class IndexedWord(val word: String, val itemIndices: IntArray)

    private class PostingBuilder {
        private var indices = IntArray(1)
        private var size = 0

        fun add(index: Int) {
            if (size == indices.size) indices = indices.copyOf(indices.size * 2)
            indices[size++] = index
        }

        fun toArray(): IntArray = indices.copyOf(size)
    }
}

internal const val MAX_APPROXIMATE_CANDIDATES = 2_048

internal fun isIndexedWord(word: String): Boolean =
    word.length in (CatalogSearchQuery.MIN_APPROXIMATE_LENGTH - 1)..CatalogSearchQuery.MAX_APPROXIMATE_LENGTH &&
        word.all(Char::isLetter)

internal fun prefixKeys(word: String, length: Int): List<Long> {
    // Two letters survive in the first three after any one edit, including transposition.
    fun key(first: Char, second: Char): Long =
        (length.toLong() shl 32) or (first.code.toLong() shl 16) or second.code.toLong()
    return listOf(key(word[0], word[1]), key(word[0], word[2]), key(word[1], word[2])).distinct()
}
