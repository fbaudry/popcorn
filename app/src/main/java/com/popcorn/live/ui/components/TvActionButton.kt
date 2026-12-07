package com.popcorn.live.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.AccentDeep
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    selected: Boolean = false,
    description: String = label,
    textStyle: TextStyle = MaterialTheme.typography.titleLarge,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val background = when {
        !enabled -> SurfaceHigh.copy(alpha = 0.55f)
        primary -> Accent
        selected -> AccentDeep
        focused -> SurfaceHighest
        else -> SurfaceHigh
    }
    val border = when {
        !enabled -> Color.Transparent
        focused -> FocusSurface
        selected -> Accent.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val contentColor = when {
        !enabled -> TextSecondary.copy(alpha = 0.58f)
        primary -> FocusText
        else -> TextPrimary
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .onFocusChanged { focused = it.hasFocus }
            .heightIn(min = 40.dp)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusable(enabled = enabled, interactionSource = interaction)
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .padding(vertical = 1.dp)
            .border(1.5.dp, border, RoundedCornerShape(10.dp))
            .padding(2.dp)
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = contentColor,
            style = textStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
