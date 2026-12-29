package com.popcorn.live.ui.navigation

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.ContextualSearchScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvNavigationTest {
    private val movie = MediaItem(1, MediaKind.Movies, "A", "1", null, null, null, null, null, null, 0)
    private val series = movie.copy(kind = MediaKind.Series, name = "B")

    @Test
    fun nestedSearchReturnsToEachItemWithTheOriginalScopeAndSelection() {
        val session = TvNavigation()
        session.openSearch(null)
        session.search.apply {
            query = "a"
            scope = ContextualSearchScope.Filtered
            keys = setOf(MediaKind.Movies to 1)
            focus.resultKey = "a-1"
            inDetails = true
        }
        session.openSearch(movie)
        session.search.query = "b"
        session.openSearch(series)
        assertEquals("", session.search.query)
        assertEquals(series, session.closeSearch())
        assertEquals("b", session.search.query)
        assertEquals(movie, session.closeSearch())
        assertEquals("a", session.search.query)
        assertEquals(ContextualSearchScope.Filtered, session.search.scope)
        assertEquals("a-1", session.search.focus.resultKey)
        assertEquals(setOf(MediaKind.Movies to 1), session.search.keys)
        assertNull(session.closeSearch())
        assertEquals("", session.search.query)
    }

    @Test
    fun changingProfileAndOpeningTheGuideCannotRestoreAnOldResult() {
        val session = TvNavigation()
        session.openSearch(movie)
        session.filteredKeys = setOf(MediaKind.Series to 1)
        session.search.query = "a"
        val other = TvNavigation()
        assertNull(other.filteredKeys)
        assertEquals("", other.search.query)
        session.clearSearch()
        assertNull(session.closeSearch())
    }
}
