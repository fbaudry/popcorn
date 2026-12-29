package com.popcorn.live.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.popcorn.live.cache.CatalogArtworkPreloader
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.user.LibraryItemKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val FIRST_SCREEN_ARTWORK_COUNT = 24
private const val MEDIA_ARTWORK_BACKFILL_COUNT = 144

@Composable
internal fun WarmCatalogOnStartup(catalog: CatalogViewModels) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(catalog, lifecycle, context) {
        val services = catalog.services
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            catalog.live.uiState.first { state ->
                state.visibleChannels.isNotEmpty() ||
                    state.metadata.lastSuccessfulRefreshAt != null ||
                    state.metadata.lastRefreshError != null
            }
            withFrameNanos { }
            catalog.prepareMediaPreviews()
            val artwork = CatalogArtworkPreloader(context)
            val playback = catalog.playback.selectedPlayback
            val repository = services.mediaCatalogRepository
            // Only postpone a refresh that hasn't started and has a usable local copy.
            val refresh = launch(Dispatchers.IO) {
                val deferred = mutableListOf<MediaKind>()
                for (kind in MediaKind.entries) {
                    if (playback.value != null && repository.metadata(kind).first().lastSuccessfulRefreshAt != null &&
                        repository.cachedPreview(kind, 1).isNotEmpty()
                    ) {
                        deferred.add(kind)
                    } else {
                        repository.refresh(kind, force = false)
                    }
                }
                for (kind in deferred) {
                    playback.first { it == null }
                    repository.refresh(kind, force = false)
                }
            }
            playback.map { it == null }.distinctUntilChanged().collectLatest { browsing ->
                if (!browsing) return@collectLatest

                coroutineScope {
                    val live = catalog.live.uiState.value
                    artwork.preload(
                        listOf(live.lastLiveChannel?.streamIcon) +
                            live.visibleChannels.take(FIRST_SCREEN_ARTWORK_COUNT).map { it.streamIcon },
                        prioritize = true,
                    )

                    val library = catalog.library
                    artwork.preload(
                        library.progress(LibraryItemKind.Movies).first().take(3).map { it.imageUrl } +
                            library.progress(LibraryItemKind.Series).first().take(3).map { it.imageUrl },
                        prioritize = true,
                    )

                    for (kind in MediaKind.entries) {
                        artwork.preload(services.mediaArtworkUrls(kind, FIRST_SCREEN_ARTWORK_COUNT), prioritize = true)
                    }

                    refresh.join()
                    for (kind in MediaKind.entries) {
                        artwork.preload(services.mediaArtworkUrls(kind, FIRST_SCREEN_ARTWORK_COUNT), prioritize = true)
                    }
                    if (artwork.canBackfill()) artwork.preload(services.liveArtworkUrls(-1))
                    for (kind in MediaKind.entries) {
                        if (!artwork.canBackfill()) break
                        artwork.preload(services.mediaArtworkUrls(kind, MEDIA_ARTWORK_BACKFILL_COUNT))
                    }
                }
            }
        }
    }
}
