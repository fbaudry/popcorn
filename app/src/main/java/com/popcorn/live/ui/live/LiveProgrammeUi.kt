package com.popcorn.live.ui.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun rememberProgrammeClock(guide: LiveProgrammeGuide? = null): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(guide) {
        while (true) {
            val currentTime = System.currentTimeMillis()
            now = currentTime
            val nextBoundary = guide?.now(currentTime)?.endAtMillis ?: guide?.next(currentTime)?.startAtMillis
            delay(if (nextBoundary == null) 15_000L else minOf(15_000L, nextBoundary - currentTime))
        }
    }
    return now
}

internal fun programmeTimeRange(programme: LiveProgramme): String {
    val format = SimpleDateFormat("HH:mm", Locale.FRANCE)
    return "${format.format(Date(programme.startAtMillis))} – ${format.format(Date(programme.endAtMillis))}"
}

internal fun programmeClockLabel(atMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(atMillis))
