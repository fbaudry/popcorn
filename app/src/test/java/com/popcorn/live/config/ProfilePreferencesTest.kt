package com.popcorn.live.config

import com.popcorn.live.ui.onboarding.PremiereSession
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProfilePreferencesTest {
    @Test
    fun discoveryChoiceSurvivesReopeningAndIsScopedToTheAccountAndLibraryOwner() {
        val context = RuntimeEnvironment.getApplication()
        val viewer = ViewerProfile("lou", "Lou", ProfileTheme.PREMIERE)
        val otherViewer = viewer.copy(id = "sacha", name = "Sacha")
        val owner = LibraryOwner.Named(viewer.id)
        val otherOwner = LibraryOwner.Named(otherViewer.id)
        val original = """{"name":"Invité","completed":true,"history":["Series:1"]}"""
        ProfilePreferences(context).savePremiere("a", LibraryOwner.Legacy, original)

        fun openSession(account: String, library: LibraryOwner): PremiereSession {
            val preferences = ProfilePreferences(context)
            return PremiereSession(preferences.premiere(account, library)) { choice ->
                preferences.savePremiere(account, library, choice)
            }
        }

        val first = openSession("a", owner)
        first.open(viewer)
        val setup = checkNotNull(first.flow)
        assertFalse(setup.draft.mysteryEnabled)
        setup.action("direct", emptyList(), first::save)
        assertEquals(false, openSession("a", owner).selection?.mysteryEnabled)
        assertNull(openSession("a", otherOwner).selection)
        assertNull(openSession("b", owner).selection)

        val second = openSession("a", otherOwner)
        second.open(otherViewer)
        checkNotNull(second.flow).action("direct", emptyList(), second::save)
        val third = openSession("b", owner)
        third.open(viewer)
        checkNotNull(third.flow).action("direct", emptyList(), third::save)

        val review = openSession("a", owner)
        review.open(viewer, review = true)
        val editor = checkNotNull(review.flow)
        for (command in listOf("edit:display", "mystery", "next", "direct")) {
            editor.action(command, emptyList(), review::save)
        }
        assertEquals(true, openSession("a", owner).selection?.mysteryEnabled)
        assertEquals(false, openSession("a", otherOwner).selection?.mysteryEnabled)
        assertEquals(false, openSession("b", owner).selection?.mysteryEnabled)
        val legacy = checkNotNull(openSession("a", LibraryOwner.Legacy).selection)
        assertEquals(true, legacy.mysteryEnabled)
        assertEquals(listOf("Series:1"), legacy.history)
        assertEquals(original, ProfilePreferences(context).premiere("a", LibraryOwner.Legacy))
    }
}
