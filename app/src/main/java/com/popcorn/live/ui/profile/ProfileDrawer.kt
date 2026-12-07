package com.popcorn.live.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.R
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.ProfileId

@Composable
fun ProfileDrawer(activeProfile: ProfileId, onSelect: (ProfileId) -> Unit, onDismiss: () -> Unit) {
    val title = stringResource(R.string.profile_switch_title)
    val closeFocus = remember { FocusRequester() }
    val chloeFocus = remember { FocusRequester() }
    val florianFocus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(activeProfile) {
            withFrameNanos { }
            when (activeProfile) {
                ProfileId.Chloe -> chloeFocus.requestFocus()
                ProfileId.Florian -> florianFocus.requestFocus()
            }
        }

        BoxWithConstraints(
            contentAlignment = Alignment.TopEnd,
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = .39f)),
        ) {
            val shape = RoundedCornerShape(15.dp)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .padding(top = maxHeight * .067f, end = maxWidth * .053f, bottom = maxHeight * .058f)
                    .width((maxWidth * .34f).coerceIn(313.dp, 460.dp))
                    .background(ProfilePanel, shape)
                    .border(1.dp, ProfileOutline, shape)
                    .semantics { paneTitle = title }
                    .verticalScroll(rememberScrollState())
                    .padding(15.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    TvActionButton(
                        label = "×",
                        description = stringResource(R.string.profile_close),
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus).focusProperties {
                            up = FocusRequester.Cancel
                            down = chloeFocus
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(1.dp).background(ProfileOutline),
                )
                ProfileDrawerRow(
                    profileId = ProfileId.Chloe,
                    active = activeProfile == ProfileId.Chloe,
                    onClick = { if (activeProfile == ProfileId.Chloe) onDismiss() else onSelect(ProfileId.Chloe) },
                    modifier = Modifier.focusRequester(chloeFocus).focusProperties {
                        up = closeFocus
                        down = florianFocus
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
                )
                ProfileDrawerRow(
                    profileId = ProfileId.Florian,
                    active = activeProfile == ProfileId.Florian,
                    onClick = { if (activeProfile == ProfileId.Florian) onDismiss() else onSelect(ProfileId.Florian) },
                    modifier = Modifier.focusRequester(florianFocus).focusProperties {
                        up = chloeFocus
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
private fun ProfileDrawerRow(
    profileId: ProfileId,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeLabel = stringResource(R.string.profile_active)
    ProfileSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics {
            if (active) stateDescription = activeLabel
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(10.dp),
        ) {
            ProfileArtwork(profileId, Modifier.size(50.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(profileLabel(profileId), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                if (active) {
                    Text(
                        activeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
            }
            Text(
                if (active) "✓" else "›",
                style = MaterialTheme.typography.headlineMedium,
                color = TextSecondary,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}
