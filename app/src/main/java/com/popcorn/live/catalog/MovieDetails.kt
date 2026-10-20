package com.popcorn.live.catalog

/** Enrichment loaded on demand; the cached movie remains playable if it is unavailable. */
data class MovieDetails(
    val movie: MediaItem,
    val durationMillis: Long? = null,
    val director: String? = null,
    val cast: String? = null,
    val backdropUrl: String? = null,
)
