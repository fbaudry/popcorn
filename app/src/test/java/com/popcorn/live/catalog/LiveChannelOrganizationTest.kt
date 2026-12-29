package com.popcorn.live.catalog

import com.popcorn.live.catalog.LiveChannelOrganization.Section
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveChannelOrganizationTest {
    @Test
    fun recognizesCountryLabelsAcrossLayoutsWithoutUsingAChannelNameOrLanguage() {
        val categories = listOf("France", "[BE] TV", "TV · Suisse", "Québec", "Luxembourg | HD", "CH / FR", "Ça tourne", "001")
            .mapIndexed { i, name -> LiveCategory(i.toString(), name, i) }
        val channels = categories.map { channel(it.sortOrder + 1, "France", it.id).copy(popcornLanguage = "fra") }
        val organization = LiveChannelOrganization(categories, channels)

        assertEquals(
            listOf(LiveCountry.FR, LiveCountry.BE, LiveCountry.CH, LiveCountry.CA, LiveCountry.LU, null, null, null),
            categories.map { organization.country(it.id) },
        )
        assertEquals(channels, organization.allChannels)
        assertEquals(listOf(4), organization.channelsByCountry[LiveCountry.CA]?.map { it.streamId })
    }

    @Test
    fun keepsFirstAppearanceOrderButUsesHdAsDefaultAndPreservesEveryVariant() {
        val organization = LiveChannelOrganization(
            categories = listOf(
                LiveCategory("sd", "FR TV SD (France)", 0),
                LiveCategory("hd", "FR TV HD (France)", 1),
                LiveCategory("uhd", "FR TV FULL HD | 4K (France)", 2),
            ),
            channels = listOf(
                channel(1, "Réseau A", "sd"),
                channel(2, "Média 2", "sd"),
                channel(3, "RÉSEAU A", "hd"),
                channel(4, "Média 2 HD BKP", "hd"),
                channel(5, "Réseau A 4K HDR (EXCLUS)", "uhd"),
                channel(6, "Média 2 FHD", "uhd"),
                channel(7, "Média+", "hd"),
                channel(8, "Média", "hd"),
            ),
        )

        val france = organization.groups(Section.France)
        assertEquals(listOf("Réseau A", "Média 2", "Média+", "Média"), france.map { it.channel.name })
        assertEquals(listOf(3, 6, 7, 8), france.map { it.channel.streamId })
        assertEquals(listOf(3, 5, 1), france[0].variants.map { it.channel.streamId })
        assertEquals(listOf("HD", "4K HDR", "SD"), france[0].variants.map { it.qualityLabel })
        assertEquals(listOf(6, 2, 4), france[1].variants.map { it.channel.streamId })
        assertEquals(listOf("Full HD", "SD", "HD · Secours"), france[1].variants.map { it.qualityLabel })
    }

    @Test
    fun numbersOnlyDuplicateLabelsAndPreservesTheOrderOfSources() {
        val sources = listOf(
            LiveChannelVariant(channel(1, "A", "1"), "Full HD"),
            LiveChannelVariant(channel(8, "A", "2"), "HDR"),
            LiveChannelVariant(channel(3, "A", "3"), "Full HD"),
        )
        assertEquals(listOf("Full HD · Flux 1", "HDR", "Full HD · Flux 2"), sources.sourceLabels())
    }

    @Test
    fun separatesEventStreamsFromPermanentSportsAndSortsEventNumbersNaturally() {
        val organization = LiveChannelOrganization(
            categories = listOf(
                LiveCategory("sports", "FR SPORTS (France)", 0),
                LiveCategory("events", "Ligue 1+ France", 1),
                LiveCategory("cinema", "FR TV CINEMA FHD", 2),
                LiveCategory("pluto", "PLUTO TV (FRANCE)", 3),
                LiveCategory("canada", "Canada", 4),
            ),
            channels = listOf(
                channel(1, "Sport A 2 SD", "sports"),
                channel(2, "Sport A 2 HD", "sports"),
                channel(3, "Match A 10 HD (Live Match Only)", "sports"),
                channel(4, "Match A 2 (Live uniquement)", "sports"),
                channel(5, "Match A 1 FHD", "events"),
                channel(6, "Match B 12 HD", "events"),
                channel(7, "Match B 3 HD", "events"),
                channel(8, "Cinéma A", "cinema"),
            ),
        )

        assertEquals(listOf(2), organization.groups(Section.Sport).map { it.channel.streamId })
        assertEquals(listOf(5, 4, 3, 7, 6), organization.groups(Section.Events).map { it.channel.streamId })
        assertEquals(listOf(8), organization.groups(Section.Cinema).map { it.channel.streamId })
        assertEquals(listOf("canada"), organization.providerCategories.map { it.id })
        assertEquals(listOf("pluto"), organization.platformCategories.map { it.id })
    }

    @Test
    fun recognizesDedicatedSportsChannelsAndTheirVariantsForHistoryAssignment() {
        val channels = listOf(
            Triple("Match A 1 FHD", "Ligue 1+ France", true),
            Triple("Sport A 2 SD", "FR SPORTS (France)", true),
            Triple("Premier Realm", "UK | SPORTS", true),
            Triple("BÉIN SPORT 1 HD", "FR TV HD", true),
            Triple("BEIN SPORT 1 SD BKP", "FR TV SD", true),
            Triple("CANAL+ SPORT360", "FR TV HD", true),
            Triple("CANAL+ FOOT", "FR TV HD", true),
            Triple("TF1", "FR TV HD", false),
            Triple("TF1 (Live Only)", "France", false),
            Triple("TFX", "UK | SPORTS & NEWS", false),
            Triple("CANAL+ CINÉMA", "FR TV CINEMA", false),
            Triple("TMC", null, false),
        )
        for ((name, category, expected) in channels) {
            assertEquals(name, expected, isSportsChannel(channel(42, name, "category"), category))
        }
    }

    private fun channel(id: Int, name: String, category: String) =
        LiveChannel(id, name, category, null, "live", null, id)
}
