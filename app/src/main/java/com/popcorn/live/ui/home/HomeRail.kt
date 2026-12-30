package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.sports.SportsPhase
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.live.isSectionLabel
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.media.episodeResumeLabel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress

internal sealed interface HomeCard {
    val key: String
    val title: String
    val caption: String
    val image: String?

    data class Title(val item: MediaItem, val durationMillis: Long? = null) : HomeCard {
        val section = if (item.kind == MediaKind.Movies) AppSection.Movies else AppSection.Series
        override val key = "${item.kind}/${item.id}"
        override val title = mediaTitlePresentation(item.name, item.releaseDate).title
        override val image = item.posterUrl
        override val caption = listOfNotNull(
            if (item.kind == MediaKind.Movies) "Film" else "Série",
            catalogReleaseYear(item.releaseDate),
        ).joinToString(" · ")
    }

    data object Pairing : HomeCard {
        override val key = "pair"
        override val title = "Choisir ensemble"
        override val caption = "Une envie par personne"
        override val image = null
    }

    data class More(val section: AppSection) : HomeCard {
        override val key = "more/$section"
        override val title = "Tout voir"
        override val caption = section.title
        override val image = null
    }

    data class Channel(
        val channel: LiveChannel,
        val sport: SportsPoster? = null,
        val stationId: Int = channel.streamId,
    ) : HomeCard {
        override val key = if (sport == null) "channel/$stationId" else "sport/${sport.event.id}"
        val station = catalogDisplayTitle(channel.name)
        override val title = sport?.event?.title ?: station
        override val caption = when (sport?.phase) {
            SportsPhase.Upcoming -> "À venir"
            SportsPhase.Scheduled -> programmeClockLabel(sport.event.startsAt)
            SportsPhase.Live, null -> "En direct"
        }
        override val image = sport?.event?.imageUrl ?: channel.streamIcon
        val live = sport == null || sport.phase == SportsPhase.Live
    }

    data class Resume(val progress: PlaybackProgress) : HomeCard {
        // A series keeps its place when playback advances to the next episode.
        private val series = progress.kind == LibraryItemKind.Series
        override val key = if (series) "series/${progress.parentId ?: progress.itemId}" else "movies/${progress.itemId}"
        override val image = progress.imageUrl

        private val parts = progress.episodeResumeLabel()
        override val title = parts?.series ?: progress.title
        override val caption = parts?.code ?: "Reprendre"
        val metadata = when {
            parts != null -> "Série  ·  ${parts.description}"
            series -> "Série"
            else -> "Film"
        }
        val episode = parts?.title
    }

    data object Browse : HomeCard {
        override val key = "direct"
        override val title = "TV"
        override val caption = "Voir les chaînes"
        override val image = null
    }
}

internal fun homeCards(
    lastChannel: LiveChannel?,
    channels: List<LiveChannel>,
    resumes: List<PlaybackProgress>,
    featured: SportsPoster?,
    sourcesByStreamId: Map<Int, List<LiveChannelVariant>> = emptyMap(),
): List<HomeCard> = buildList {
    // Keep focus on the station after switching quality, but reopen the source actually watched.
    fun channelCard(channel: LiveChannel): HomeCard.Channel {
        val stationId = sourcesByStreamId[channel.streamId]?.firstOrNull()?.channel?.streamId ?: channel.streamId
        return HomeCard.Channel(channel, stationId = stationId)
    }
    val first = lastChannel?.takeUnless { it.isSectionLabel } ?: channels.firstOrNull { !it.isSectionLabel }
    add(if (first != null) channelCard(first) else HomeCard.Browse)
    resumes.forEach { add(HomeCard.Resume(it)) }
    featured?.channel?.takeUnless { it.isSectionLabel }?.let { add(HomeCard.Channel(it, featured)) }
    channels.filterNot { it.isSectionLabel || it.streamId == first?.streamId }
        .take(3)
        .forEach { add(channelCard(it)) }
}

internal fun homeFocusIndex(cards: List<HomeCard>, key: String?, previousIndex: Int): Int {
    val current = cards.indexOfFirst { it.key == key }
    return if (current >= 0) current else previousIndex.coerceIn(cards.indices)
}
