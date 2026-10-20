package com.popcorn.live.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun rememberProgrammeClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    return now
}

internal fun programmeTimeRange(programme: LiveProgramme): String {
    val format = SimpleDateFormat("HH:mm", Locale.FRANCE)
    return "${format.format(Date(programme.startAtMillis))} – ${format.format(Date(programme.endAtMillis))}"
}

@Composable
internal fun ProgrammeProgress(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)).background(SurfaceHigh)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(ElectricCyan))
    }
}

@Composable
internal fun LiveProgrammePreview(channel: LiveChannel?, guide: LiveProgrammeGuide?, nowMillis: Long) {
    val current = guide?.now(nowMillis)
    val next = guide?.next(nowMillis)
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceLow).padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("EN CE MOMENT", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
            Text(
                text = channel?.let { catalogDisplayTitle(it.name) }.orEmpty(),
                color = TextSecondary, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = current?.title ?: when {
                    guide?.isLoading == true -> "Chargement du programme…"
                    else -> "Programme non communiqué"
                },
                color = TextPrimary, style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            current?.let { Text(programmeTimeRange(it), color = TextSecondary, style = MaterialTheme.typography.labelLarge) }
        }
        if (current != null) ProgrammeProgress(current.progressAt(nowMillis))
        if (next != null) {
            Text("À suivre · ${next.title}", color = TextSecondary, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
