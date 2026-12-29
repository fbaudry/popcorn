package com.popcorn.live.ui.navigation

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.ui.live.LiveUiState

// Keep the launch order even if playing a channel reorders favorites or changes the last channel.
internal fun LiveUiState.playbackQueue(channel: LiveChannel, global: Boolean): List<LiveChannel> {
    val candidates = if ((global || visibleChannels.size < 2) && allChannels.isNotEmpty()) {
        allChannels
    } else visibleChannels
    if (candidates.any { it.streamId == channel.streamId }) return candidates
    val group = sourcesByStreamId[channel.streamId].orEmpty()
    val representative = candidates.firstOrNull { candidate ->
        group.any { it.channel.streamId == candidate.streamId }
    }
    return if (representative != null) candidates.withLiveSource(representative.streamId, channel)
    else listOf(channel) + candidates
}

internal fun List<LiveChannel>.withLiveSource(currentId: Int, source: LiveChannel): List<LiveChannel> =
    map { channel ->
        if (channel.streamId == currentId) source.copy(name = channel.name) else channel
    }.distinctBy { it.streamId }
