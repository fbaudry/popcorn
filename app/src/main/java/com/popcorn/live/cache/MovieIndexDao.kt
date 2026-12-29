package com.popcorn.live.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieIndexBuilder
import com.popcorn.live.catalog.isIndexedWord
import com.popcorn.live.catalog.prefixKeys
import com.popcorn.live.catalog.programmeTitleKey
import com.popcorn.live.ui.media.mediaTitlePresentation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

@Dao
internal interface MovieIndexDao {
    @Insert
    suspend fun insertRows(rows: List<MovieIndexEntity>)

    @Insert
    suspend fun insertLanguages(rows: List<MovieLanguageEntity>)

    @Insert
    suspend fun insertWords(rows: List<MovieWordItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKeys(rows: List<MovieWordKeyEntity>)

    @Query("SELECT DISTINCT code FROM movie_languages")
    suspend fun languages(): List<String>

    @Query("SELECT id FROM movie_languages WHERE code = :code AND id IN (:ids)")
    suspend fun inLanguage(code: String, ids: List<Int>): List<Int>

    @Query("SELECT DISTINCT word FROM movie_word_keys WHERE prefixKey IN (:keys) LIMIT :limit")
    suspend fun candidateWords(keys: List<Long>, limit: Int): List<String>

    @Query("SELECT DISTINCT id FROM movie_word_items WHERE word IN (:words)")
    suspend fun wordMatches(words: List<String>): List<Int>

    @Query("SELECT id, position, groupId FROM movie_index WHERE groupId IN (:groups) ORDER BY groupId, editionRank")
    suspend fun editions(groups: List<Int>): List<MovieKey>

    @Query("SELECT id, position, groupId FROM movie_index WHERE id = :id")
    suspend fun key(id: Int): MovieKey?

    @RawQuery
    suspend fun keys(query: SupportSQLiteQuery): List<MovieKey>

    @RawQuery
    suspend fun count(query: SupportSQLiteQuery): Int
}

internal data class MovieKey(val id: Int, val position: Int, val groupId: Int?)

// Called in the same transaction as the original rows, after duplicate IDs have been resolved.
internal suspend fun PopcornMediaDatabase.rebuildMovieIndex(includeProgrammeTitles: Boolean) {
    val sql = openHelper.writableDatabase
    val index = movieIndexDao()
    val browse = mediaBrowseDao()
    if (includeProgrammeTitles) browse.deleteProgrammeTitles(MediaKind.Movies.storageKey)
    val builder = MovieIndexBuilder(mediaCatalogDao().movieCategories().map { it.toDomain() })
    sql.execSQL("DELETE FROM movie_index")
    sql.execSQL("DELETE FROM movie_languages")
    sql.execSQL("DELETE FROM movie_word_keys")
    sql.execSQL("DELETE FROM movie_word_items")

    // Materialize the strict catalogue order once. A position is a valid cursor only in this revision.
    val query = """
        SELECT * FROM (SELECT $TITLE_COLUMNS FROM media_items WHERE kind = 'movies')
        ORDER BY sortOrder, name COLLATE NOCASE, id
    """
    sql.query(query).use { cursor ->
        var position = 0
        while (cursor.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val rows = ArrayList<MovieIndexEntity>(256)
            val programmes = if (includeProgrammeTitles) ArrayList<ProgrammeTitleEntity>(256) else null
            val languages = mutableListOf<MovieLanguageEntity>()
            val words = mutableListOf<MovieWordItemEntity>()
            val vocabulary = mutableSetOf<String>()
            do {
                val movie = MediaTitleRow(
                    cursor.getInt(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getString(4), cursor.getInt(5),
                ).toDomain(MediaKind.Movies)
                val title = CatalogSearchQuery.normalize(movie.name)
                rows += MovieIndexEntity(movie.id, position++, movie.categoryId, title, null, null)
                val presentation = mediaTitlePresentation(movie.name, movie.releaseDate)
                programmes?.add(ProgrammeTitleEntity(movie.kind.storageKey, programmeTitleKey(presentation.title), movie.id))
                for (code in builder.add(movie, presentation)) languages += MovieLanguageEntity(movie.id, code)
                for (word in title.split(' ').distinct()) {
                    if (!isIndexedWord(word)) continue
                    vocabulary += word
                    words += MovieWordItemEntity(word, movie.id)
                }
            } while (rows.size < 256 && cursor.moveToNext())
            index.insertRows(rows)
            if (programmes != null) browse.insertProgrammeTitles(programmes)
            index.insertLanguages(languages)
            index.insertWords(words)
            index.insertKeys(vocabulary.flatMap { word ->
                prefixKeys(word, word.length).map { key -> MovieWordKeyEntity(key, word) }
            })
        }
    }
    sql.compileStatement("UPDATE movie_index SET groupId = ?, editionRank = ? WHERE id = ?").use { statement ->
        for (group in builder.groups()) {
            currentCoroutineContext().ensureActive()
            statement.bindLong(1, group.first().toLong())
            group.forEachIndexed { rank, id ->
                statement.bindLong(2, rank.toLong())
                statement.bindLong(3, id.toLong())
                statement.executeUpdateDelete()
            }
        }
    }
}
