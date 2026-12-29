package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveChannelClassifierTest {
    @Test
    fun manualOverridesStayWithinEditionTypeAndNameEvenWhenTheGuideIsShared() {
        val streams = listOf(
            XtreamLiveStreamDto(streamId = 1, name = "FR| Canal+ HD", epgChannelId = "CanalPlus.fr"),
            XtreamLiveStreamDto(streamId = 2, name = "Canal+", epgChannelId = "CanalPlus.fr"),
            XtreamLiveStreamDto(streamId = 3, name = "FR| Canal+", streamType = "created_live", epgChannelId = "CanalPlus.fr"),
            XtreamLiveStreamDto(streamId = 4, name = "FR| Canal+ (DE) FHD"),
            XtreamLiveStreamDto(streamId = 5, name = "Inconnue", epgChannelId = "CanalPlus.fr"),
            XtreamLiveStreamDto(streamId = 6, name = "FR| PLUS BELLE LA VIE FHD ▶️"),
            XtreamLiveStreamDto(streamId = 7, name = "FR| PLUS BELLE LA VIE FHD"),
            XtreamLiveStreamDto(streamId = 8, name = "BE| TFX"),
            XtreamLiveStreamDto(streamId = 9, name = "FR| TFX"),
        )
        val channels = XtreamNormalizer.channels(streams)
        val result = LiveChannelClassifier.classify(emptyList(), channels, streams)
        assertEquals(
            listOf(
                channels[0].copy(popcornCategory = "Généralistes", popcornLanguage = "fra"),
                channels[1].copy(popcornCategory = "Divertissement", popcornLanguage = "fra"),
                channels[2],
                channels[3].copy(popcornCategory = "Généralistes", popcornLanguage = "deu"),
                channels[4],
                channels[5].copy(popcornCategory = "Collections"),
                channels[6],
                channels[7],
                channels[8].copy(popcornCategory = "Divertissement"),
            ),
            result,
        )
    }

    @Test
    fun offlineClassificationRespectsSectionsExactBouquetsAndConflictingSignals() {
        val categories = listOf(
            LiveCategory("fr", "FR| France", 0),
            LiveCategory("sport", "FR| Sport", 1),
            LiveCategory("kids", "FR| Jeunesse", 2),
            LiveCategory("winter", "FR| Noël - DIGIMAX", 3),
        )
        val channels = listOf(
            LiveChannel(1, "★ Musique ★", "fr", null, "live", null, 0),
            LiveChannel(2, "Essai", "fr", null, "live", null, 1),
            LiveChannel(3, "★ Cinéma ★", "fr", null, "live", null, 2),
            LiveChannel(4, "Fin", "fr", null, "live", null, 3),
            LiveChannel(5, "France 3 Bretagne", "fr", null, "live", null, 4),
            LiveChannel(6, "France 2", "sport", null, "live", null, 5),
            LiveChannel(7, "Doublon HD", "sport", null, "live", null, 6),
            LiveChannel(8, "Doublon SD", "kids", null, "live", null, 7),
            LiveChannel(9, "Radio test", "fr", null, "radio_streams", null, 8),
            LiveChannel(10, "NOEL| 100% Noël - Rakuten TV♥️▶️", "winter", null, "live", null, 9),
            LiveChannel(11, "NOEL| 100% Noël - Rakuten TV♥️▶️", "fr", null, "live", null, 10),
        )
        val result = LiveChannelClassifier.classify(categories, channels)
        assertEquals(listOf(1, 3), result.filter { it.sectionHeader }.map { it.streamId })
        assertEquals(
            listOf(null, "Musique", null, null, "Régionales", "Généralistes", null, null, "Radios", "Collections", null),
            result.map { it.popcornCategory },
        )
    }
}
