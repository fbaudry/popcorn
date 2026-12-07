package com.popcorn.live.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.cache.LegacyClaimResult
import com.popcorn.live.config.ProfilePreferences
import com.popcorn.live.di.XtreamServices
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.CatalogSessionViewModel
import com.popcorn.live.ui.navigation.CatalogViewModels
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class CatalogProfileAction(
    val profile: ProfileId?,
    val focus: FocusRequester,
    val open: () -> Unit,
)

internal val LocalCatalogProfile = staticCompositionLocalOf<CatalogProfileAction?> { null }

@Composable
internal fun ProfileHost(
    services: XtreamServices,
    preferences: ProfilePreferences,
    session: CatalogSessionViewModel,
    content: @Composable (CatalogViewModels, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val catalog by session.catalog.collectAsStateWithLifecycle()
    var pendingLegacy by remember { mutableStateOf<Boolean?>(null) }
    var lookupFailed by remember { mutableStateOf(false) }
    var lookupAttempt by remember { mutableStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(preferences.lastProfile(services.accountKey)) }
    var legacyDeferred by rememberSaveable { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    var assigning by remember { mutableStateOf(false) }
    var assignmentError by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(services, lookupAttempt) {
        lookupFailed = false
        try {
            pendingLegacy = services.hasPendingLegacy()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            lookupFailed = true
        }
    }

    val owner = when (pendingLegacy) {
        true -> LibraryOwner.Legacy.takeIf { legacyDeferred }
        false -> selected?.let { LibraryOwner.Named(it) }
        null -> null
    }
    LaunchedEffect(services, owner) {
        session.activate(services, owner)
    }
    LaunchedEffect(drawerOpen, catalog) {
        if (!drawerOpen && restoreFocus && catalog?.services === services && catalog?.owner == owner) {
            withFrameNanos { }
            focus.requestFocus()
            restoreFocus = false
        }
    }

    fun select(profile: ProfileId) {
        preferences.saveLastProfile(services.accountKey, profile)
        selected = profile
        drawerOpen = false
    }
    val dismiss: () -> Unit = {
        if (!assigning) {
            if (drawerOpen) {
                restoreFocus = true
                drawerOpen = false
            }
            legacyDeferred = true
        }
    }
    fun assignLegacy(profile: ProfileId?, claim: suspend () -> LegacyClaimResult) {
        if (assigning) return
        assigning = true
        assignmentError = null
        scope.launch {
            try {
                session.activate(services, null)
                when (claim()) {
                    LegacyClaimResult.Claimed, LegacyClaimResult.NoPendingHistory -> {
                        if (profile == null) drawerOpen = false else select(profile)
                        pendingLegacy = false
                    }
                    LegacyClaimResult.TargetNotEmpty -> {
                        assignmentError = if (profile == null) {
                            "Un profil contient déjà une bibliothèque. L’historique reste disponible."
                        } else {
                            "Ce profil contient déjà une bibliothèque. Choisis l’autre profil ou annule."
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LegacySplitPreviewChanged) {
                assignmentError = "L’historique a changé. Vérifie la répartition à nouveau."
            } catch (_: Exception) {
                assignmentError = "Impossible d’attribuer l’historique. Réessaie."
            } finally {
                assigning = false
            }
            if (assignmentError != null && legacyDeferred) session.activate(services, LibraryOwner.Legacy)
        }
    }

    val legacySelector: @Composable () -> Unit = {
        LegacyProfileSelector(
            onAssign = { profile -> assignLegacy(profile) { services.claimLegacy(profile) } },
            onPreviewSplit = services::previewLegacySplit,
            onSplit = { preview ->
                assignLegacy(profile = null) {
                    if (services.previewLegacySplit() != preview) throw LegacySplitPreviewChanged()
                    services.splitLegacy(preview)
                }
            },
            onDismiss = dismiss,
            isAssigning = assigning,
            errorMessage = assignmentError,
        )
    }

    val activeCatalog = catalog?.takeIf { it.services === services && it.owner == owner }
    when {
        lookupFailed -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val retryFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { retryFocus.requestFocus() }
            Text("Impossible d’ouvrir la bibliothèque.")
            TvActionButton("Réessayer", { lookupAttempt++ }, modifier = Modifier.focusRequester(retryFocus))
        }
        pendingLegacy == true && !legacyDeferred -> legacySelector()
        pendingLegacy == false && selected == null -> ProfileSelector(onSelect = ::select)
        activeCatalog != null -> {
            val currentProfile = (owner as? LibraryOwner.Named)?.profileId
            val profileAction = CatalogProfileAction(currentProfile, focus) {
                assignmentError = null
                drawerOpen = true
            }
            key(activeCatalog) {
                CompositionLocalProvider(LocalCatalogProfile provides profileAction) { content(activeCatalog, drawerOpen) }
            }
            if (drawerOpen && currentProfile != null) {
                ProfileDrawer(
                    activeProfile = currentProfile,
                    onSelect = { profile -> if (profile == currentProfile) dismiss() else select(profile) },
                    onDismiss = dismiss,
                )
            }
        }
        else -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { CircularProgressIndicator() }
    }
    if (pendingLegacy == true && legacyDeferred && drawerOpen) {
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
            content = legacySelector,
        )
    }
}

private class LegacySplitPreviewChanged : IllegalStateException()
