package com.popcorn.live.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.ProfileInitial
import com.popcorn.live.ui.theme.TextPrimary

@Composable
internal fun CatalogSearchHeader(label: String = "") {
    Box(Modifier.fillMaxWidth().padding(horizontal = 54.dp).padding(top = 34.dp).height(52.dp)) {
        PopcornBrand(Modifier.align(Alignment.CenterStart).width(168.dp).height(52.dp))
        if (label.isNotBlank()) {
            Text(label, Modifier.align(Alignment.Center).width(720.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 20.sp, color = CinemaGold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(19.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(programmeClockLabel(rememberProgrammeClock()), fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold, color = TextPrimary)
            LocalCatalogProfile.current?.profile?.let {
                ProfileInitial(it.name.first(), it.theme, Modifier.size(42.dp))
            }
        }
    }
}
