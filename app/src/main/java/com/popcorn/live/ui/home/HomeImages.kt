package com.popcorn.live.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.live.channelLogoUrls
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// Validate the local metadata first. Only the image loader knows whether a URL
// actually returns an image. Never issue an extra request to check a poster.
internal fun homeImageUrl(raw: String?): String? {
    val url = raw?.trim() ?: return null
    if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return null
    return url.takeIf { it.toHttpUrlOrNull() != null }
}

internal data class HomeStation(val channel: LiveChannel, val logo: String)

internal class HomeImages(val placeholder: Painter? = null) {
    // Don't persist temporary CDN failures or share them between profiles.
    var failed by mutableStateOf(emptySet<String>())
        private set

    fun reject(url: String) {
        if (url !in failed) failed = failed + url
    }

    fun available(url: String?) = homeImageUrl(url)?.takeUnless { it in failed }

    fun stations(
        channels: List<LiveChannel>,
        sources: Map<Int, List<LiveChannelVariant>>,
    ): List<HomeStation> = channels.mapNotNull { channel ->
        val icon = channelLogoUrls(channel.streamIcon, sources[channel.streamId].orEmpty())
            .firstNotNullOfOrNull(::available) ?: return@mapNotNull null
        HomeStation(channel, icon)
    }

    fun preview(shelf: HomeShelf, left: Int): List<HomeCard> = shelf.cards.asSequence()
        .drop(left).filter { available(it.image) != null }.take(5).toList()
}

internal fun List<HomeCard.Title>.illustrated() = filter { homeImageUrl(it.image) != null }

// Keep rotating through the full sample, but bound retries if a host is offline.
internal fun List<HomeCard.Title>.rotatePosters(
    visit: Int,
    count: Int,
    failed: Set<String>,
): List<HomeCard.Title> {
    if (isEmpty()) return emptyList()
    val start = (visit.toLong() * 3 % size).toInt()
    return (0 until minOf(size, count + 8)).asSequence().map { this[(start + it) % size] }
        .filterNot { it.image?.trim() in failed }.take(count).toList()
}
