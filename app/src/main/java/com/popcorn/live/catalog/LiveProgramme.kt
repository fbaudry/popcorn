package com.popcorn.live.catalog

data class LiveProgramme(
    val id: String,
    val title: String,
    val description: String?,
    val startAtMillis: Long,
    val endAtMillis: Long,
) {
    fun progressAt(atMillis: Long): Float =
        if (endAtMillis <= startAtMillis) 0f
        else ((atMillis - startAtMillis).toDouble() / (endAtMillis - startAtMillis))
            .toFloat()
            .coerceIn(0f, 1f)
}

data class LiveProgrammeGuide(
    val streamId: Int,
    val programmes: List<LiveProgramme> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val refreshedAtMillis: Long? = null,
) {
    // The exact end belongs to the following programme, never to the previous one.
    fun now(atMillis: Long): LiveProgramme? =
        programmes.lastOrNull { it.startAtMillis <= atMillis && atMillis < it.endAtMillis }

    fun next(atMillis: Long): LiveProgramme? =
        programmes.firstOrNull { it.startAtMillis > atMillis }

    fun upcoming(atMillis: Long, limit: Int = 8): List<LiveProgramme> =
        programmes.asSequence()
            .filter { it.endAtMillis > atMillis }
            .take(limit.coerceAtLeast(0))
            .toList()
}
