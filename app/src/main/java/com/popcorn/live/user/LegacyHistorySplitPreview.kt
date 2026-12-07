package com.popcorn.live.user

internal data class LegacyHistorySplitPreview(
    val sportsChannelIds: List<String>,
    val chloeEntries: Int,
    val florianEntries: Int,
    val unknownChannelCount: Int,
)
