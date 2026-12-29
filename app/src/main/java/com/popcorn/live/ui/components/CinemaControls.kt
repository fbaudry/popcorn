package com.popcorn.live.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

@Composable
internal fun CinemaDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    // A platform dialog creates a new Compose root with the device's unscaled density.
    val tvDensity = LocalDensity.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides tvDensity, content = content)
    }
}

internal fun Modifier.cinemaFocusRing(focused: Boolean): Modifier =
    border(2.dp, if (focused) CinemaFocus else Color.Transparent, CinemaStyle.FocusShape)
        .padding(CinemaStyle.FocusPadding)

@Composable
internal fun CinemaMenuTicket(
    label: String,
    description: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingStub: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) FocusText else TextPrimary
    val split = if (trailingStub) .84f else .145f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .padding(CinemaStyle.FocusPadding)
            .heightIn(min = CinemaStyle.MenuRowHeight)
            .cinemaTicket(
                separator = split, notch = 7.dp,
                outline = if (focused) CinemaFocus else CinemaStyle.Outline,
                perforation = ink.copy(alpha = .4f), focused = focused,
            )
            .background(if (focused) CinemaFocus else CinemaStyle.Glass)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth(.145f), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(28.dp), tint = ink)
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, color = ink, style = MaterialTheme.typography.headlineMedium)
            Text(
                description, color = if (focused) FocusText.copy(alpha = .76f) else TextSecondary,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.padding(end = 22.dp).size(22.dp), tint = ink)
    }
}

@Composable
internal fun CinemaButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes actionIcon: Int? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) FocusText else TextPrimary
    val shape = CinemaStyle.Shape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .cinemaFocusRing(focused)
            .heightIn(min = CinemaStyle.ActionHeight)
            .background(if (focused) CinemaFocus else CinemaStyle.Glass, shape)
            .border(1.dp, if (focused) CinemaFocus else CinemaStyle.Outline, shape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (actionIcon == null) 22.dp else 12.dp, vertical = 10.dp),
    ) {
        if (actionIcon != null) {
            Icon(painterResource(actionIcon), null, Modifier.size(20.dp), tint = ink)
        }
        Text(label, color = ink, style = CinemaStyle.ActionLabel, textAlign = TextAlign.Center)
    }
}
