package com.popcorn.live.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.ProfileInitial
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.TextPrimary

@Composable
internal fun CatalogSearchHeader(label: String = "", action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopcornBrand(Modifier.width(136.dp).height(42.dp))
        Text(
            label, Modifier.weight(1f), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge, color = Accent,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        action()
        Text(programmeClockLabel(rememberProgrammeClock()), style = MaterialTheme.typography.titleLarge,
            color = TextPrimary, maxLines = 1)
        LocalCatalogProfile.current?.profile?.let {
            ProfileInitial(it.name.first(), it.theme, Modifier.size(34.dp))
        }
    }
}
