package com.popcorn.live.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlin.math.abs

private val Glass = Brush.linearGradient(listOf(Color(0xDB363A46), Color(0xCA181A23), Color(0xD22A2C38)))
private val Rim = Brush.verticalGradient(listOf(Color(0x60FFFFFF), Color(0x18FFFFFF), Color(0x34FFFFFF)))

@Composable
fun SectionSelector(
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
    selectedSectionFocus: FocusRequester? = null,
) {
    val pill = LocalCatalogPage.current.pill
    val gap = 3.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        modifier = modifier.background(Glass, CircleShape).border(1.dp, Rim, CircleShape)
            .padding(4.dp).width(IntrinsicSize.Max).drawBehind {
                val step = (size.width + gap.toPx()) / AppSection.entries.size
                val position = pill?.value ?: selectedSection.ordinal.toFloat()
                val inset = 4.dp.toPx()
                drawRoundRect(
                    CinemaFocus,
                    topLeft = Offset(position * step + inset, inset),
                    size = Size(step - gap.toPx() - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            },
    ) {
        AppSection.entries.forEach { section ->
            val selected = section == selectedSection
            TvTab(
                label = section.title,
                selected = selected,
                onClick = { onSectionSelected(section) },
                underPill = { abs((pill?.value ?: selectedSection.ordinal.toFloat()) - section.ordinal) < .5f },
                modifier = Modifier.weight(1f).then(
                    if (selected && selectedSectionFocus != null) Modifier.focusRequester(selectedSectionFocus)
                    else Modifier,
                ),
            )
        }
    }
}

@Composable
internal fun TvTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    underPill: (() -> Boolean)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 42.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color(0x28FFFFFF) else Color.Transparent, CircleShape)
            .border(2.5.dp, if (focused) FocusSurface else Color.Transparent, CircleShape)
            .clickable(interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 17.dp, vertical = 5.dp),
    ) {
        BasicText(
            text = label,
            color = {
                when {
                    underPill?.invoke() == true -> FocusText
                    focused || selected -> TextPrimary
                    else -> TextSecondary
                }
            },
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = if (selected || underPill != null) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 5.dp),
        )
        if (selected && underPill == null) {
            Box(Modifier.align(Alignment.BottomCenter).size(21.dp, 2.dp).background(TextPrimary, CircleShape))
        }
    }
}
