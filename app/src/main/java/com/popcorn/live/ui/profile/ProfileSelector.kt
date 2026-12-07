package com.popcorn.live.ui.profile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.R
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.ProfileId

private val ProfileBackground = Color(0xFF0F1012)
internal val ProfilePanel = Color(0xFF181E26)
internal val ProfileRaised = Color(0xFF29343F)
internal val ProfileOutline = Color(0xFF394550)
private val ProfileScreenBackground = Brush.horizontalGradient(
    0f to ProfileBackground,
    .4f to ProfileBackground,
    1f to Color(0xFF17212B),
)

@Composable
fun profileLabel(profileId: ProfileId): String = stringResource(
    when (profileId) {
        ProfileId.Chloe -> R.string.profile_chloe
        ProfileId.Florian -> R.string.profile_florian
    },
)

@DrawableRes
fun profileAvatar(profileId: ProfileId): Int = when (profileId) {
    ProfileId.Chloe -> R.drawable.profile_chloe_camera
    ProfileId.Florian -> R.drawable.profile_florian_popcorn
}

@Composable
fun ProfileSelector(onSelect: (ProfileId) -> Unit, modifier: Modifier = Modifier) {
    ProfileChoiceScreen(
        title = stringResource(R.string.profile_choose),
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
internal fun ProfileChoiceScreen(
    title: String,
    onSelect: (ProfileId) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    initialFocus: ProfileId = ProfileId.Chloe,
    onSplitHistory: ((ProfileId) -> Unit)? = null,
    focusSplitHistory: Boolean = false,
) {
    val chloeFocus = remember { FocusRequester() }
    val florianFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val splitFocus = remember { FocusRequester() }
    var lastCard by remember(initialFocus) { mutableStateOf(initialFocus) }
    val splitDestination = if (onSplitHistory == null) FocusRequester.Cancel else splitFocus

    LaunchedEffect(initialFocus, focusSplitHistory) {
        withFrameNanos { }
        val initialDestination = when {
            focusSplitHistory && onSplitHistory != null -> splitFocus
            initialFocus == ProfileId.Chloe -> chloeFocus
            else -> florianFocus
        }
        initialDestination.requestFocus()
    }

    ProfileScreen(
        modifier = modifier,
        onBack = onBack,
        backModifier = Modifier.focusRequester(backFocus).focusProperties {
            down = if (lastCard == ProfileId.Chloe) chloeFocus else florianFocus
            up = FocusRequester.Cancel
        },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 1160.dp).fillMaxWidth(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(.82f),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (subtitle == null) 51.sp else 37.sp,
                            lineHeight = if (subtitle == null) 51.sp else 41.sp,
                            letterSpacing = (-1.6f).sp,
                        ),
                        color = TextPrimary,
                        modifier = Modifier.widthIn(max = 300.dp).semantics { heading() },
                    )
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    }
                }
                ProfileCard(
                    ProfileId.Chloe,
                    onClick = { onSelect(ProfileId.Chloe) },
                    modifier = Modifier.weight(.61f).focusRequester(chloeFocus).focusProperties {
                        left = FocusRequester.Cancel
                        right = florianFocus
                        up = if (onBack == null) FocusRequester.Cancel else backFocus
                        down = splitDestination
                    }.onFocusChanged { if (it.isFocused) lastCard = ProfileId.Chloe },
                )
                ProfileCard(
                    ProfileId.Florian,
                    onClick = { onSelect(ProfileId.Florian) },
                    modifier = Modifier.weight(.61f).focusRequester(florianFocus).focusProperties {
                        left = chloeFocus
                        right = FocusRequester.Cancel
                        up = if (onBack == null) FocusRequester.Cancel else backFocus
                        down = splitDestination
                    }.onFocusChanged { if (it.isFocused) lastCard = ProfileId.Florian },
                )
            }
            if (onSplitHistory != null) {
                TvActionButton(
                    label = stringResource(R.string.profile_split_history),
                    onClick = { onSplitHistory(lastCard) },
                    modifier = Modifier.focusRequester(splitFocus).focusProperties {
                        up = if (lastCard == ProfileId.Chloe) chloeFocus else florianFocus
                        down = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
                )
            }
        }
    }
}

@Composable
internal fun ProfileScreen(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(ProfileScreenBackground)) {
        Column(Modifier.fillMaxSize().padding(horizontal = maxWidth * .053f, vertical = maxHeight * .058f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
            ) {
                PopcornBrand(Modifier.width(120.dp))
                if (onBack != null) {
                    TvActionButton(stringResource(R.string.profile_back), onBack, modifier = backModifier)
                }
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ProfileCard(profileId: ProfileId, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ProfileSurface(onClick = onClick, modifier = modifier) {
        Column {
            ProfileArtwork(profileId, Modifier.fillMaxWidth().aspectRatio(1.17f), cornerRadius = 0)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().heightIn(min = 51.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(profileLabel(profileId), style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text(
                    "›",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextSecondary,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
        }
    }
}

@Composable
internal fun ProfileArtwork(profileId: ProfileId, modifier: Modifier, cornerRadius: Int = 8) {
    Image(
        painter = painterResource(profileAvatar(profileId)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(cornerRadius.dp)),
    )
}

@Composable
internal fun ProfileSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) ProfileRaised else ProfilePanel)
            .border(if (focused) 3.dp else 1.dp, if (focused) FocusSurface else ProfileOutline, shape)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
    ) {
        content()
    }
}
