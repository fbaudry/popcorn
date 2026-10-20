package com.popcorn.live.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun MediaMetadataLine(
    metadata: String,
    versionLabels: List<String>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        maxLines = if (compact) 1 else 2,
        modifier = modifier,
    ) {
        if (metadata.isNotEmpty()) {
            Text(
                metadata,
                color = if (compact) TextSecondary else ElectricCyan,
                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        versionLabels.forEach { label ->
            Text(
                label,
                color = TextPrimary,
                fontSize = if (compact) 9.sp else 10.sp,
                lineHeight = if (compact) 12.sp else 14.sp,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(SurfaceHighest)
                    .padding(horizontal = if (compact) 4.dp else 5.dp, vertical = if (compact) 1.dp else 2.dp),
            )
        }
    }
}
