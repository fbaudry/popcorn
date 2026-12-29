package com.popcorn.live.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileKeyboardTest {
    @Test
    fun capitalsFollowEveryPartOfAnAccentedFirstName() {
        assertEquals("Éva-Lou D’Ève", "éVA-lOU d'ÈVE".fold("", ::appendToName))
        assertEquals("Chloé", "CHLOÉ".fold("", ::appendToName))
    }

    @Test
    fun separatorsCannotStartANameOrFollowOneAnother() {
        assertEquals("", " -’'1".fold("", ::appendToName))
        assertEquals("Anne-Marie", " ---anne- ’-marie".fold("", ::appendToName))
    }

    @Test
    fun typingStopsAtTwentyFourCharacters() {
        assertEquals("Abcdefghijklmnopqrstuvwx", "ABCDEFGHIJKLMNOPQRSTUVWXYZ".fold("", ::appendToName))
    }
}
