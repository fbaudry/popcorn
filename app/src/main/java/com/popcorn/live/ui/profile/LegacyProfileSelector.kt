package com.popcorn.live.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.popcorn.live.R
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.LegacyHistorySplitPreview
import com.popcorn.live.user.ProfileId
import kotlinx.coroutines.CancellationException

@Composable
internal fun LegacyProfileSelector(
    onAssign: (ProfileId) -> Unit,
    onPreviewSplit: suspend () -> LegacyHistorySplitPreview,
    onSplit: (LegacyHistorySplitPreview) -> Unit,
    onDismiss: () -> Unit,
    isAssigning: Boolean = false,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
) {
    var target by rememberSaveable { mutableStateOf<ProfileId?>(null) }
    var showSplit by rememberSaveable { mutableStateOf(false) }
    var lastChoice by rememberSaveable { mutableStateOf(ProfileId.Chloe) }
    var restoreSplitFocus by rememberSaveable { mutableStateOf(false) }
    var attemptedAssignment by rememberSaveable { mutableStateOf(false) }
    val goBack: () -> Unit = {
        if (!isAssigning) {
            if (target == null && !showSplit) {
                onDismiss()
            } else {
                attemptedAssignment = false
                target = null
                showSplit = false
            }
        }
    }
    BackHandler(onBack = goBack)

    val selectedProfile = target
    val currentError = errorMessage.takeIf { attemptedAssignment }
    when {
        showSplit -> LegacySplitConfirmation(
            onPreviewSplit = onPreviewSplit,
            onSplit = {
                attemptedAssignment = true
                onSplit(it)
            },
            onRetry = { attemptedAssignment = false },
            isAssigning = isAssigning,
            errorMessage = currentError,
            onCancel = goBack,
            modifier = modifier,
        )

        selectedProfile != null -> LegacyHistoryConfirmation(
            title = stringResource(R.string.profile_import_confirm_title, profileLabel(selectedProfile)),
            profile = selectedProfile,
            isAssigning = isAssigning,
            statusMessage = if (isAssigning) stringResource(R.string.profile_import_in_progress) else null,
            errorMessage = currentError,
            actionLabel = stringResource(R.string.profile_import_confirm),
            onConfirm = {
                attemptedAssignment = true
                onAssign(selectedProfile)
            },
            onCancel = goBack,
            modifier = modifier,
        ) {
            Text(
                stringResource(R.string.profile_import_confirm_summary),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 410.dp),
            )
        }

        else -> ProfileChoiceScreen(
            title = stringResource(R.string.profile_import_title),
            subtitle = stringResource(R.string.profile_import_summary),
            onSelect = { profile ->
                lastChoice = profile
                restoreSplitFocus = false
                target = profile
            },
            onBack = goBack,
            initialFocus = lastChoice,
            onSplitHistory = { lastCard ->
                lastChoice = lastCard
                restoreSplitFocus = true
                showSplit = true
            },
            focusSplitHistory = restoreSplitFocus,
            modifier = modifier,
        )
    }
}

@Composable
private fun LegacySplitConfirmation(
    onPreviewSplit: suspend () -> LegacyHistorySplitPreview,
    onSplit: (LegacyHistorySplitPreview) -> Unit,
    onRetry: () -> Unit,
    isAssigning: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    modifier: Modifier,
) {
    var preview by remember { mutableStateOf<LegacyHistorySplitPreview?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    var previewAttempt by remember { mutableIntStateOf(0) }
    val loadPreview by rememberUpdatedState(onPreviewSplit)
    LaunchedEffect(previewAttempt) {
        try {
            preview = loadPreview()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            previewFailed = true
        }
    }

    val result = preview
    val previewError = if (previewFailed) stringResource(R.string.profile_split_preview_error) else null
    val needsRetry = previewFailed || errorMessage != null
    val confirm: (() -> Unit)? = if (needsRetry) {
        {
            onRetry()
            preview = null
            previewFailed = false
            previewAttempt++
        }
    } else {
        result?.let { available -> { onSplit(available) } }
    }
    LegacyHistoryConfirmation(
        title = stringResource(R.string.profile_split_confirm_title),
        isAssigning = isAssigning,
        statusMessage = when {
            isAssigning -> stringResource(R.string.profile_split_in_progress)
            result == null && !previewFailed -> stringResource(R.string.profile_split_preview_loading)
            else -> null
        },
        errorMessage = errorMessage ?: previewError,
        actionLabel = stringResource(if (needsRetry) R.string.profile_split_retry else R.string.profile_split_history),
        onConfirm = confirm,
        onCancel = onCancel,
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
        ) {
            LegacySplitProfile(
                profile = ProfileId.Chloe,
                summary = stringResource(R.string.profile_split_chloe_summary),
                entries = result?.chloeEntries,
            )
            LegacySplitProfile(
                profile = ProfileId.Florian,
                summary = stringResource(R.string.profile_split_florian_summary),
                entries = result?.florianEntries,
            )
            if (result != null && result.unknownChannelCount > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.profile_split_unknown_channels,
                        result.unknownChannelCount,
                        result.unknownChannelCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun LegacySplitProfile(profile: ProfileId, summary: String, entries: Int?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ProfileArtwork(profile, Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            Text(profileLabel(profile), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        if (entries != null) {
            Text(
                text = pluralStringResource(R.plurals.profile_split_entry_count, entries, entries),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun LegacyHistoryConfirmation(
    title: String,
    isAssigning: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    actionLabel: String,
    onConfirm: (() -> Unit)?,
    onCancel: () -> Unit,
    modifier: Modifier,
    profile: ProfileId? = null,
    content: @Composable () -> Unit,
) {
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val confirmEnabled = !isAssigning && onConfirm != null
    var initialFocusPlaced by remember { mutableStateOf(false) }

    LaunchedEffect(isAssigning, confirmEnabled) {
        if (isAssigning) {
            initialFocusPlaced = false
        } else if (!initialFocusPlaced || !confirmEnabled) {
            withFrameNanos { }
            initialFocusPlaced = cancelFocus.requestFocus()
        }
    }

    ProfileScreen(
        modifier = modifier,
        onBack = onCancel.takeUnless { isAssigning },
        backModifier = Modifier.focusRequester(backFocus).focusProperties {
            down = cancelFocus
            up = FocusRequester.Cancel
        },
    ) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 650.dp).fillMaxWidth()
                .background(ProfilePanel, shape)
                .border(1.dp, ProfileOutline, shape)
                .padding(horizontal = 28.dp, vertical = 22.dp),
        ) {
            if (profile != null) {
                ProfileArtwork(profile, Modifier.size(74.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            content()
            val message = errorMessage ?: statusMessage
            if (message != null) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (errorMessage == null) TextSecondary else LiveRed,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TvActionButton(
                    label = stringResource(R.string.profile_import_cancel),
                    onClick = onCancel,
                    enabled = !isAssigning,
                    modifier = Modifier.focusRequester(cancelFocus).focusProperties {
                        up = backFocus
                        down = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = if (confirmEnabled) confirmFocus else FocusRequester.Cancel
                    },
                )
                TvActionButton(
                    label = actionLabel,
                    onClick = { onConfirm?.invoke() },
                    primary = true,
                    enabled = confirmEnabled,
                    modifier = Modifier.focusRequester(confirmFocus).focusProperties {
                        up = backFocus
                        down = FocusRequester.Cancel
                        left = cancelFocus
                        right = FocusRequester.Cancel
                    },
                )
            }
        }
    }
}
