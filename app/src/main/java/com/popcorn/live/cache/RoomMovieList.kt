package com.popcorn.live.cache

import androidx.sqlite.db.SimpleSQLiteQuery
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MAX_APPROXIMATE_CANDIDATES
import com.popcorn.live.catalog.MOVIE_PAGE_SIZE
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieAnchor
import com.popcorn.live.catalog.MovieList
import com.popcorn.live.catalog.MoviePage
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.movieArticles
import com.popcorn.live.catalog.movieSortKey
import com.popcorn.live.catalog.prefixKeys
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val KEY_COLUMNS = "m.id, m.position, m.groupId"
private const val SQL_BATCH = 700
private const val MAX_TITLE_CANDIDATES = 4096

internal class RoomMovieList(
    private val database: PopcornMediaDatabase,
    private val scope: MovieScope,
) : MovieList {
    private val index = database.movieIndexDao()
    private val search = CatalogSearchQuery(scope.query)
    private var selectedKeys: List<MovieKey>? = null
    override var total = 0
        private set
    override var approximate = false
        private set

    private fun predicate(alias: String, terms: List<String>, bindings: MutableList<Any>): String = buildString {
        append("1")
        scope.category?.let {
            append(" AND $alias.categoryId = ?")
            bindings.add(it)
        }
        scope.language?.let {
            append(" AND EXISTS (SELECT 1 FROM movie_languages l WHERE l.id = $alias.id AND l.code = ?)")
            bindings.add(it)
        }
        for (term in terms) {
            append(" AND instr($alias.normalizedTitle, ?) > 0")
            bindings.add(term)
        }
    }

    private fun query(
        columns: String,
        group: Boolean = scope.groupEditions,
        terms: List<String> = search.terms,
        ids: List<Int>? = null,
        condition: String = "",
        suffix: String = "",
    ): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val filter = predicate("m", terms, args)
        val personal = if (ids == null) "" else {
            args.addAll(ids)
            "AND m.id IN (${ids.joinToString(",") { "?" }})"
        }
        val firstEdition = if (group) {
            """AND (m.groupId IS NULL OR NOT EXISTS (
                SELECT 1 FROM movie_index e
                WHERE e.groupId = m.groupId AND e.position < m.position AND ${predicate("e", terms, args)}
            ))"""
        } else ""
        return SimpleSQLiteQuery(
            "SELECT $columns FROM movie_index m WHERE $filter $personal $firstEdition $condition $suffix",
            args.toTypedArray(),
        )
    }

    // Personal lists and spelling corrections can exceed the SQLite bind limit. Merge only
    // lightweight keys, before grouping or taking the page. Never load the full card list.
    private suspend fun matchingKeys(ids: Set<Int>?, terms: List<String>): List<MovieKey> {
        var candidates = ids
        var found = emptyList<MovieKey>()
        // Also cap the depth of the expression for very long queries on older TVs.
        for (part in terms.chunked(64).ifEmpty { listOf(emptyList()) }) {
            if (candidates?.isEmpty() == true) return emptyList()
            found = if (candidates == null) {
                index.keys(query(KEY_COLUMNS, group = false, terms = part))
            } else candidates.chunked(SQL_BATCH).flatMap { batch ->
                index.keys(query(KEY_COLUMNS, group = false, terms = part, ids = batch))
            }
            if (terms.size > 64) candidates = found.mapTo(mutableSetOf()) { it.id }
        }
        return found
    }

    private fun selectKeys(found: Collection<MovieKey>) {
        val ordered = found.sortedBy { it.position }
        val visible = if (scope.groupEditions) ordered.distinctBy { it.groupId ?: it.id } else ordered
        selectedKeys = visible
        total = visible.size
    }

    suspend fun prepare(): RoomMovieList {
        if (scope.ids == null && search.terms.size <= 64) {
            // The navigation count must describe the same cards as the page, including version menus.
            // In the full catalogue each group already has a single rank-zero edition.
            total = if (scope.groupEditions && scope.category == null && scope.language == null && search.isBlank) {
                index.count(query("count(*)", group = false, condition = "AND (m.groupId IS NULL OR m.editionRank = 0)"))
            } else index.count(query("count(*)"))
        } else {
            selectKeys(matchingKeys(scope.ids, search.terms))
        }
        if (total > 0 || search.isBlank || scope.ids?.isEmpty() == true) return this

        val corrected = mutableSetOf<MovieKey>()
        for (term in search.terms) {
            if (!CatalogSearchQuery.canApproximate(term)) continue
            val keys = (term.length - 1..term.length + 1).flatMap { prefixKeys(term, it) }
            val words = index.candidateWords(keys, MAX_APPROXIMATE_CANDIDATES + 1)
            if (words.size > MAX_APPROXIMATE_CANDIDATES) continue
            val matches = words.filter { CatalogSearchQuery.differsByOneEdit(term, it) }
            for (batch in matches.chunked(SQL_BATCH)) {
                val candidates = index.wordMatches(batch).filterTo(mutableSetOf()) { scope.ids?.contains(it) != false }
                corrected += matchingKeys(candidates, search.terms - term)
            }
        }
        selectKeys(corrected)
        approximate = total > 0
        return this
    }

    override suspend fun page(anchor: MovieAnchor?, direction: Int): MoviePage? {
        val selected = selectedKeys
        if (selected != null) {
            val start = when {
                anchor == null -> 0
                direction < 0 -> maxOf(0, anchor.index - MOVIE_PAGE_SIZE)
                direction > 0 -> anchor.index + 1
                else -> {
                    val group = if (scope.groupEditions) index.key(anchor.id)?.groupId else null
                    val rank = selected.indexOfFirst { it.id == anchor.id || (group != null && it.groupId == group) }
                    val fallback = if (scope.query.isNotBlank()) 0 else minOf(anchor.index, selected.lastIndex)
                    maxOf(0, (if (rank < 0) fallback else rank) - MOVIE_PAGE_SIZE / 2)
                }
            }
            val end = if (direction < 0 && anchor != null) anchor.index else minOf(selected.size, start + MOVIE_PAGE_SIZE)
            return cards(start, selected.subList(start, end), start > 0, end < selected.size)
        }
        val bound = anchor?.let { index.key(it.id) }
        val backwards = direction < 0
        var start = 0
        val condition = when {
            direction != 0 -> {
                if (anchor == null || bound == null) return null
                start = if (backwards) maxOf(0, anchor.index - MOVIE_PAGE_SIZE) else anchor.index + 1
                if (backwards) "AND m.position < ${bound.position}" else "AND m.position > ${bound.position}"
            }
            anchor != null && total > 0 -> {
                // Restore inside the new revision, including a different representative of this edition.
                val key = if (scope.groupEditions && bound?.groupId != null) "m.groupId = ${bound.groupId}"
                    else "m.id = ${anchor.id}"
                val target = index.keys(query(KEY_COLUMNS, condition = "AND $key", suffix = "LIMIT 1")).firstOrNull()
                if (target == null && !scope.groupEditions && scope.query.isNotBlank()) {
                    ""
                } else {
                    val rank = if (target != null) {
                        index.count(query("count(*)", condition = "AND m.position < ${target.position}"))
                    } else minOf(anchor.index, (index.count(query("count(*)")) - 1).coerceAtLeast(0))
                    start = maxOf(0, rank - MOVIE_PAGE_SIZE / 2)
                    if (start == 0) "" else {
                        val first = if (target == null) {
                            // Only a deleted film needs a positional fallback.
                            index.keys(query(KEY_COLUMNS, suffix = "ORDER BY m.position LIMIT 1 OFFSET $start")).firstOrNull()
                        } else {
                            index.keys(query(
                                KEY_COLUMNS, condition = "AND m.position <= ${target.position}",
                                suffix = "ORDER BY m.position DESC LIMIT ${MOVIE_PAGE_SIZE / 2 + 1}",
                            )).lastOrNull()
                        } ?: return null
                        "AND m.position >= ${first.position}"
                    }
                }
            }
            else -> ""
        }
        val order = if (backwards) "DESC" else "ASC"
        val found = index.keys(query(
            KEY_COLUMNS, condition = condition, suffix = "ORDER BY m.position $order LIMIT ${MOVIE_PAGE_SIZE + 1}",
        ))
        val keys = found.take(MOVIE_PAGE_SIZE).let { if (backwards) it.reversed() else it }
        return cards(
            start, keys,
            previous = if (backwards) found.size > MOVIE_PAGE_SIZE else start > 0,
            next = backwards || found.size > MOVIE_PAGE_SIZE,
        )
    }

    // Only for the full, unfiltered movie catalogue. A lexical LIMIT would put 10 before 2
    // and omit films prefixed by articles. Complete an entire range or leave it to the full sort.
    suspend fun initialAlphabeticalPage(): MoviePage? {
        val sql = database.openHelper.readableDatabase
        val context = currentCoroutineContext()
        val candidates = ArrayList<Pair<MovieKey, String>>()
        val query = """
            SELECT $KEY_COLUMNS, p.title FROM programme_titles p
            CROSS JOIN movie_index m ON m.id = p.id
            WHERE p.kind = 'movies' AND p.title >= ? AND p.title < ? LIMIT ?
        """
        // Normalized keys contain only letters, numbers and inner spaces. Non-ASCII
        // characters sort after these ranges and blank titles sort last.
        for ((lower, upper) in listOf("0" to ":", ":" to "b")) {
            for (prefix in listOf("") + movieArticles) {
                val remaining = MAX_TITLE_CANDIDATES - candidates.size
                sql.query(query, arrayOf<Any>(prefix + lower, prefix + upper, remaining + 1)).use { rows ->
                    while (rows.moveToNext()) {
                        context.ensureActive()
                        if (candidates.size == MAX_TITLE_CANDIDATES) return null
                        val group = if (rows.isNull(2)) null else rows.getInt(2)
                        candidates += MovieKey(rows.getInt(0), rows.getInt(1), group) to movieSortKey(rows.getString(3))
                    }
                }
            }
            if (candidates.size < MOVIE_PAGE_SIZE) continue
            candidates.sortWith(compareBy<Pair<MovieKey, String>> { it.second }.thenBy { it.first.position })
            val first = candidates.asSequence().map { it.first }.distinctBy { it.groupId ?: it.id }.take(MOVIE_PAGE_SIZE).toList()
            if (first.size == MOVIE_PAGE_SIZE) return cards(0, first, previous = false, next = true)
        }
        return null
    }

    private suspend fun cards(start: Int, keys: List<MovieKey>, previous: Boolean, next: Boolean): MoviePage? {
        val groups = keys.mapNotNull { it.groupId }.distinct()
        val editions = if (groups.isEmpty() || !scope.groupEditions) emptyList() else index.editions(groups)
        val cardIds = (keys + editions).map { it.id }.distinct()
        val cards = database.movieCards(cardIds)
        // SQL reads can overlap a WAL publication. Never expose a mixture of two revisions.
        val metadata = database.mediaCatalogDao().currentMetadata(MediaKind.Movies.storageKey) ?: return null
        if (!metadata.hasMovieIndex || metadata.revision != scope.revision) return null
        val versions = buildMap<Int, List<MediaItem>> {
            for (entries in editions.groupBy { it.groupId }.values) {
                val options = entries.map { cards.getValue(it.id) }
                for (entry in entries) put(entry.id, options)
            }
        }
        return MoviePage(start, keys.map { cards.getValue(it.id) }, versions, previous, next)
    }
}

internal suspend fun PopcornMediaDatabase.movieCards(ids: List<Int>): Map<Int, MediaItem> =
    ids.chunked(SQL_BATCH).flatMap { mediaBrowseDao().cards(MediaKind.Movies.storageKey, it) }
        .associate { it.id to it.toDomain(MediaKind.Movies) }
