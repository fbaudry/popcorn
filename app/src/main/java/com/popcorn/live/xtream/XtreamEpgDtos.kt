package com.popcorn.live.xtream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class XtreamEpgResponseDto(
    // Providers return a list, an object keyed by entry id, null, or an empty object.
    @SerialName("epg_listings") val listings: JsonElement? = null,
)

@Serializable
data class XtreamEpgProgrammeDto(
    val id: JsonElement? = null,
    val title: JsonElement? = null,
    val description: JsonElement? = null,
    val start: JsonElement? = null,
    val end: JsonElement? = null,
    @SerialName("start_timestamp") val startTimestamp: JsonElement? = null,
    @SerialName("stop_timestamp") val stopTimestamp: JsonElement? = null,
    @SerialName("end_timestamp") val endTimestamp: JsonElement? = null,
    @SerialName("backdrop_path") val backdropPath: JsonElement? = null,
)
