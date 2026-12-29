package com.popcorn.live.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.di.XtreamServices
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.CatalogSessionViewModel
import com.popcorn.live.ui.navigation.CatalogViewModels
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.user.AccountProfiles
import com.popcorn.live.user.ViewerProfile
import kotlinx.coroutines.CancellationException

internal data class CatalogProfileAction(
    val profile: ViewerProfile?,
    val focus: FocusRequester,
    val open: () -> Unit,
)

internal val LocalCatalogProfile = staticCompositionLocalOf<CatalogProfileAction?> { null }

@Composable
internal fun ProfileHost(
    services: XtreamServices,
    session: CatalogSessionViewModel,
    settingsOpen: Boolean,
    content: @Composable (CatalogViewModels, Boolean) -> Unit,
) {
    val catalog by session.catalog.collectAsStateWithLifecycle()
    var lookupFailed by remember { mutableStateOf(false) }
    var lookupAttempt by remember { mutableStateOf(0) }
    var account by remember(services) { mutableStateOf<AccountProfiles?>(null) }
    var credits by remember { mutableStateOf<ViewerProfile?>(null) }
    var switchingProfile by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(services, lookupAttempt) {
        lookupFailed = false
        try {
            account = services.loadProfiles()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            lookupFailed = true
        }
    }

    val profiles = account
    val owner = profiles?.owner
    LaunchedEffect(services, owner) {
        session.activate(services, owner)
    }
    LaunchedEffect(drawerOpen, credits, catalog) {
        if (!drawerOpen && credits == null && restoreFocus && catalog?.services === services && catalog?.owner == owner) {
            withFrameNanos { }
            focus.requestFocus()
            restoreFocus = false
        }
    }

    fun select(next: AccountProfiles) {
        val current = checkNotNull(profiles)
        services.profilePreferences.save(services.accountKey, next)
        restoreFocus = drawerOpen && !settingsOpen && next.owner == current.owner
        // The opening credits introduce a new viewer only, never a switch or a rename.
        credits = next.selected?.takeIf { viewer -> current.profiles.none { it.id == viewer.id } }
        switchingProfile = drawerOpen && credits == null && current.owner != next.owner
        account = next
        drawerOpen = false
    }

    val dismiss: () -> Unit = {
        restoreFocus = !settingsOpen
        drawerOpen = false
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
        profiles != null && owner == null -> ProfileSelector(profiles, onSelect = ::select)
        profiles != null && activeCatalog != null -> {
            val profileAction = CatalogProfileAction(profiles.selected, focus) { drawerOpen = true }
            key(activeCatalog) {
                CompositionLocalProvider(LocalCatalogProfile provides profileAction) {
                    content(activeCatalog, drawerOpen || credits != null)
                    if (switchingProfile) {
                        val light = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            light.animateTo(0f, keyframes {
                                durationMillis = PopcornMotion.PROFILE_MILLIS
                                .65f at 150
                            })
                            switchingProfile = false
                        }
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(
                                Brush.radialGradient(
                                    listOf(Color(0xFFFFDE9F), Color.Transparent),
                                    center = Offset(size.width / 2f, 0f), radius = size.height * .85f,
                                ),
                                alpha = light.value,
                            )
                        }
                    }
                }
            }
            if (drawerOpen) {
                Dialog(
                    onDismissRequest = dismiss,
                    properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
                ) {
                    ProfileSelector(profiles, onSelect = ::select, onDismiss = dismiss)
                }
            }
        }
        else -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { CircularProgressIndicator() }
    }
    credits?.let { profile ->
        val finish = { credits = null }
        Dialog(
            onDismissRequest = finish,
            properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        ) {
            val skipFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { skipFocus.requestFocus() }
            Box(
                Modifier.fillMaxSize().focusRequester(skipFocus)
                    .clickable(interactionSource = null, indication = null, onClickLabel = "Passer le générique", onClick = finish),
            ) {
                ProfileCredits(profile, onFinished = finish)
            }
        }
    }
}
